package com.wasl.relay;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

public class SocksProxy {
    public interface Connector { Socket connect(String host, int port, int timeoutMs) throws IOException; }
    public static class Denied extends IOException { public Denied(String m) { super(m); } }

    public static final int MAX_CONNECTIONS = 128, HANDSHAKE_TIMEOUT_MS = 15000, IDLE_TIMEOUT_MS = 600000;
    private static final int AUTH_FAIL_LIMIT = 8;
    private static final long AUTH_FAIL_WINDOW_MS = 60000;

    private final int port;
    private final InetAddress bindAddr;
    private final HttpProxy.ClientFilter clientFilter;
    private final SocksProxy.Connector connector;
    private final HttpProxy.Logger logger;
    private final byte[] user, pass;
    private final Semaphore slots = new Semaphore(MAX_CONNECTIONS);
    private final java.util.Set<Socket> live = ConcurrentHashMap.newKeySet();
    private final ExecutorService pool = new ThreadPoolExecutor(0, 264, 30, TimeUnit.SECONDS, new SynchronousQueue<Runnable>());
    private final ConcurrentHashMap<String, long[]> authFails = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> seenClients = new ConcurrentHashMap<>();
    public final AtomicLong connections = new AtomicLong(), refused = new AtomicLong(),
            errors = new AtomicLong(), bytesUp = new AtomicLong(), bytesDown = new AtomicLong();
    private volatile boolean running;
    private ServerSocket server;

    public SocksProxy(int port, InetAddress bindAddr, HttpProxy.ClientFilter cf, String user, String pass,
                      SocksProxy.Connector conn, HttpProxy.Logger log) {
        this.port = port; this.bindAddr = bindAddr; this.clientFilter = cf; this.connector = conn; this.logger = log;
        this.user = user != null ? user.getBytes(StandardCharsets.UTF_8) : null;
        this.pass = pass != null ? pass.getBytes(StandardCharsets.UTF_8) : null;
    }

    private void close(Socket s) {
        live.remove(s);
        try { s.close(); } catch (IOException e) {}
    }

    public void start() throws IOException {
        server = new ServerSocket();
        server.setReuseAddress(true);
        server.bind(new InetSocketAddress(bindAddr, port), 32);
        running = true;
        Thread t = new Thread(this::acceptLoop, "socks-accept");
        t.setDaemon(true);
        t.start();
    }

    public void stop() {
        running = false;
        try { if (server != null) server.close(); } catch (IOException e) {}
        for (Socket s : new ArrayList<>(live)) close(s);
        pool.shutdownNow();
    }

    private void acceptLoop() {
        while (running) {
            Socket c = null;
            try {
                c = server.accept();
                String ip = c.getInetAddress().getHostAddress();
                if (clientFilter != null && !clientFilter.allow(c.getInetAddress())) { c.close(); refused.incrementAndGet(); continue; }
                if (lockedOut(ip)) { c.close(); refused.incrementAndGet(); continue; }
                if (!Ctl.admit(c)) { c.close(); refused.incrementAndGet(); continue; }
                if (seenClients.size() < 64) seenClients.put(ip, System.currentTimeMillis());
                if (slots.tryAcquire()) {
                    live.add(c);
                    final Socket fc = c;
                    try {
                        pool.execute(() -> {
                            try { handle(fc); }
                            finally { close(fc); Ctl.done(fc); slots.release(); }
                        });
                    } catch (Exception e) { close(c); slots.release(); }
                } else { c.close(); refused.incrementAndGet(); }
            } catch (Exception e) {
                if (c != null) close(c);
                if (running) logger.log("socks accept: " + e.getMessage());
            }
        }
    }

    private static int readU8(InputStream in) throws IOException {
        int v = in.read();
        if (v < 0) throw new EOFException();
        return v;
    }

    private static void readFully(InputStream in, byte[] b, int n) throws IOException {
        int off = 0;
        while (off < n) {
            int r = in.read(b, off, n - off);
            if (r < 0) throw new EOFException();
            off += r;
        }
    }

    private static void reply(OutputStream o, int code) throws IOException {
        o.write(new byte[]{5, (byte) code, 0, 1, 0, 0, 0, 0, 0, 0});
        o.flush();
    }

    public static boolean portAllowed(int p) { return p >= 1 && p <= 65535 && p != 25; }

    static boolean validName(String h) {
        if (h.isEmpty() || h.length() > 253) return false;
        for (int i = 0; i < h.length(); i++) {
            char c = h.charAt(i);
            if (!((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '.' || c == '-' || c == '_'))
                return false;
        }
        return true;
    }

    public static boolean literalBlocked(InetAddress a) {
        if (HttpProxy.blocked(a)) return true;
        byte[] b = a.getAddress();
        if (b.length == 4) {
            int f = b[0] & 255;
            if (f == 0 || f >= 240) return true;
            if (f == 198 && ((b[1] & 255) & 254) == 18) return true; // 198.18/15 benchmark
        }
        return false;
    }

    private boolean lockedOut(String ip) {
        long[] f = authFails.get(ip);
        return f != null && (System.currentTimeMillis() - f[1]) <= AUTH_FAIL_WINDOW_MS && f[0] >= AUTH_FAIL_LIMIT;
    }

    private void noteAuthFail(String ip) {
        final long now = System.currentTimeMillis();
        if (authFails.size() > 256) authFails.clear();
        authFails.compute(ip, (k, v) -> {
            if (v == null) return new long[]{1, now};
            if (now - v[1] <= AUTH_FAIL_WINDOW_MS) return new long[]{v[0] + 1, v[1]};
            return new long[]{1, now};
        });
    }

    private void handle(Socket client) {
        String ip = client.getInetAddress().getHostAddress();
        Socket up = null;
        try {
            client.setSoTimeout(HANDSHAKE_TIMEOUT_MS);
            client.setTcpNoDelay(true);
            BufferedInputStream in = new BufferedInputStream(client.getInputStream(), 4096);
            OutputStream out = client.getOutputStream();
            if (readU8(in) != 5) { refused.incrementAndGet(); return; }
            int nm = readU8(in);
            if (nm == 0) { refused.incrementAndGet(); return; }
            boolean offerNone = false, offerUserPass = false;
            for (int i = 0; i < nm; i++) {
                int m = readU8(in);
                if (m == 0) offerNone = true;
                if (m == 2) offerUserPass = true;
            }
            if (user == null) {
                if (!offerNone) { out.write(new byte[]{5, (byte) 0xFF}); out.flush(); refused.incrementAndGet(); return; }
                out.write(new byte[]{5, 0}); out.flush();
            } else {
                if (!offerUserPass) { out.write(new byte[]{5, (byte) 0xFF}); out.flush(); refused.incrementAndGet(); return; }
                out.write(new byte[]{5, 2}); out.flush();
                if (readU8(in) != 1) { refused.incrementAndGet(); return; }
                int ul = readU8(in); byte[] u = new byte[ul]; readFully(in, u, ul);
                int pl = readU8(in); byte[] p = new byte[pl]; readFully(in, p, pl);
                if (MessageDigest.isEqual(u, user) & MessageDigest.isEqual(p, pass)) {
                    out.write(new byte[]{1, 0}); out.flush();
                } else {
                    out.write(new byte[]{1, 1}); out.flush(); noteAuthFail(ip); refused.incrementAndGet(); return;
                }
            }
            if (readU8(in) != 5) { refused.incrementAndGet(); return; }
            int cmd = readU8(in);
            readU8(in); // rsv
            int atyp = readU8(in);
            String host; InetAddress litAddr = null;
            if (atyp == 1) {
                byte[] a = new byte[4]; readFully(in, a, 4); litAddr = InetAddress.getByAddress(a); host = litAddr.getHostAddress();
            } else if (atyp == 4) {
                byte[] a = new byte[16]; readFully(in, a, 16); litAddr = InetAddress.getByAddress(a); host = litAddr.getHostAddress();
            } else if (atyp == 3) {
                int hl = readU8(in); byte[] a = new byte[hl]; readFully(in, a, hl);
                host = new String(a, StandardCharsets.ISO_8859_1);
                if (!validName(host)) { byte[] skip = new byte[2]; readFully(in, skip, 2); reply(out, 1); refused.incrementAndGet(); return; }
            } else { reply(out, 8); refused.incrementAndGet(); return; }
            byte[] pb = new byte[2]; readFully(in, pb, 2);
            int pt = ((pb[0] & 255) << 8) | (pb[1] & 255);
            connections.incrementAndGet();
            if (cmd != 1) { reply(out, 7); refused.incrementAndGet(); return; }
            if (!portAllowed(pt) || (litAddr != null && literalBlocked(litAddr))) { reply(out, 2); refused.incrementAndGet(); return; }
            try {
                up = connector.connect(host, pt, 10000);
                live.add(up);
                reply(out, 0);
                up.setSoTimeout(IDLE_TIMEOUT_MS);
                client.setSoTimeout(IDLE_TIMEOUT_MS);
                tunnel(client, in, up);
            } catch (IOException e) { try { reply(out, 1); } catch (Exception ignored) {} errors.incrementAndGet(); }
        } catch (Exception e) {
            errors.incrementAndGet();
        } finally {
            if (up != null) close(up);
        }
    }

    private void tunnel(final Socket client, final InputStream clientIn, final Socket up) {
        Future<?> f = pool.submit(() -> {
            try {
                OutputStream uo = up.getOutputStream();
                byte[] b = new byte[8192];
                int n;
                while ((n = clientIn.read(b)) >= 0) { Ctl.pace(up, n, true); uo.write(b, 0, n); uo.flush(); bytesUp.addAndGet(n); }
                try { up.shutdownOutput(); } catch (IOException e) {}
            } catch (IOException e) { close(client); close(up); }
        });
        try {
            InputStream ui = up.getInputStream();
            OutputStream co = client.getOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = ui.read(b)) >= 0) { Ctl.pace(client, n, false); co.write(b, 0, n); co.flush(); bytesDown.addAndGet(n); }
        } catch (IOException e) {
            close(client); close(up);
            try { f.get(2, TimeUnit.SECONDS); } catch (Exception e2) { f.cancel(true); }
        }
    }

    public List<String> recentClients(long withinMs) {
        long now = System.currentTimeMillis();
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Long> e : seenClients.entrySet())
            if (now - e.getValue() <= withinMs) out.add(e.getKey());
        Collections.sort(out);
        return out;
    }

    public int liveSockets() { return live.size(); }
}
