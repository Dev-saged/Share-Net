package com.wasl.relay;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

public class HttpProxy {
    public interface ClientFilter { boolean allow(InetAddress a); }
    public interface DestFilter { boolean allow(String host, int port, boolean connect); }
    public interface Connector { Socket connect(String host, int port, int timeoutMs) throws IOException; }
    public interface Logger { void log(String s); }

    public static final int MAX_CONNECTIONS = 48, MAX_HEAD = 16384, IDLE_TIMEOUT_MS = 120000;
    private static final Set<String> HOP = new HashSet<>(Arrays.asList("connection", "transfer-encoding",
            "keep-alive", "proxy-authenticate", "proxy-authorization", "te", "trailer", "upgrade", "expect"));

    private final int port;
    private final InetAddress bindAddr;
    private final ClientFilter clientFilter;
    private final DestFilter destFilter;
    private final Connector connector;
    private final Logger logger;
    private final Semaphore slots = new Semaphore(MAX_CONNECTIONS);
    private final Set<Socket> live = ConcurrentHashMap.newKeySet();
    private final ExecutorService pool = new ThreadPoolExecutor(0, 100, 30, TimeUnit.SECONDS, new SynchronousQueue<Runnable>());
    private final ConcurrentHashMap<String, Long> seenClients = new ConcurrentHashMap<>();
    public final AtomicLong connections = new AtomicLong(), bytesUp = new AtomicLong(),
            bytesDown = new AtomicLong(), errors = new AtomicLong();
    private volatile boolean running;
    private ServerSocket server;

    public HttpProxy(int port, InetAddress bindAddr, ClientFilter cf, DestFilter df, Connector conn, Logger log) {
        this.port = port; this.bindAddr = bindAddr; this.clientFilter = cf;
        this.destFilter = df; this.connector = conn; this.logger = log;
    }

    public static boolean blocked(InetAddress a) {
        if (a.isLoopbackAddress() || a.isAnyLocalAddress() || a.isLinkLocalAddress()
                || a.isSiteLocalAddress() || a.isMulticastAddress()) return true;
        byte[] b = a.getAddress();
        if (b.length == 4 && (b[0] & 255) == 100 && (b[1] & 192) == 64) return true; // 100.64/10 CGNAT
        if (b.length == 16 && (b[0] & 254) == 252) return true; // fc00::/7 ULA
        return false;
    }

    private void close(Socket s) {
        live.remove(s);
        try { s.close(); } catch (IOException e) {}
    }

    public void start() throws IOException {
        server = new ServerSocket();
        server.setReuseAddress(true);
        server.bind(new InetSocketAddress(bindAddr, port), 16);
        running = true;
        Thread t = new Thread(this::acceptLoop, "proxy-accept");
        t.setDaemon(true);
        t.start();
    }

    public void stop() {
        running = false;
        try { if (server != null) server.close(); } catch (IOException e) {}
        for (Socket s : live) close(s);
        pool.shutdownNow();
    }

    private void acceptLoop() {
        while (running) {
            Socket c = null;
            try {
                c = server.accept();
                if (clientFilter != null && !clientFilter.allow(c.getInetAddress())) { c.close(); errors.incrementAndGet(); continue; }
                if (!Ctl.admit(c)) { c.close(); errors.incrementAndGet(); continue; }
                if (seenClients.size() < 64)
                    seenClients.put(c.getInetAddress().getHostAddress(), System.currentTimeMillis());
                if (slots.tryAcquire()) {
                    live.add(c);
                    final Socket fc = c;
                    try {
                        pool.execute(() -> {
                            try { handle(fc); }
                            finally { close(fc); Ctl.done(fc); slots.release(); }
                        });
                    } catch (Exception e) { close(c); slots.release(); }
                } else {
                    try { c.getOutputStream().write("HTTP/1.1 503 Busy\r\nConnection: close\r\n\r\n".getBytes()); } catch (Exception e) {}
                    c.close();
                }
            } catch (Exception e) {
                if (c != null) close(c);
                if (running) logger.log("accept: " + e.getMessage());
            }
        }
    }

    private static int headEnd(byte[] b, int len) {
        for (int i = 3; i < len; i++)
            if (b[i - 3] == 13 && b[i - 2] == 10 && b[i - 1] == 13 && b[i] == 10) return i + 1;
        return -1;
    }

    private static void reply(OutputStream o, int code, String msg) throws IOException {
        o.write(("HTTP/1.1 " + code + " " + msg + "\r\nConnection: close\r\nContent-Length: 0\r\n\r\n").getBytes());
        o.flush();
    }

    private void handle(Socket client) {
        Socket up = null;
        try {
            client.setSoTimeout(30000);
            InputStream in = client.getInputStream();
            OutputStream out = client.getOutputStream();
            byte[] head = new byte[MAX_HEAD];
            int hl = 0, he;
            while ((he = headEnd(head, hl)) < 0) {
                if (hl == MAX_HEAD) { reply(out, 431, "Header Too Large"); return; }
                int r = in.read(head, hl, MAX_HEAD - hl);
                if (r < 0) return;
                hl += r;
            }
            String[] lines = new String(head, 0, he, StandardCharsets.ISO_8859_1).split("\r\n");
            String[] rl = lines[0].split(" ");
            if (rl.length != 3 || !rl[0].matches("[A-Z]{3,10}") || !rl[2].startsWith("HTTP/1.")) { reply(out, 400, "Bad Request"); return; }
            String method = rl[0], target = rl[1], ver = rl[2];
            connections.incrementAndGet();

            if (method.equals("CONNECT")) {
                int colon = target.lastIndexOf(58);
                if (colon <= 0) { reply(out, 400, "Bad Request"); return; }
                String host = target.substring(0, colon);
                int pt;
                try { pt = Integer.parseInt(target.substring(colon + 1)); } catch (Exception e) { reply(out, 400, "Bad Request"); return; }
                if (host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length() - 1);
                if (destFilter != null && !destFilter.allow(host, pt, true)) { errors.incrementAndGet(); reply(out, 403, "Forbidden"); return; }
                try {
                    up = connector.connect(host, pt, 10000);
                    live.add(up);
                    out.write("HTTP/1.1 200 Connection Established\r\n\r\n".getBytes());
                    out.flush();
                    if (hl > he) { up.getOutputStream().write(head, he, hl - he); bytesUp.addAndGet(hl - he); }
                    up.setSoTimeout(IDLE_TIMEOUT_MS);
                    client.setSoTimeout(IDLE_TIMEOUT_MS);
                    tunnel(client, up);
                } catch (IOException e) { errors.incrementAndGet(); try { reply(out, 502, "Bad Gateway"); } catch (Exception ignored) {} }
                return;
            }

            // absolute-URI forwarding (http only)
            URI u = new URI(target);
            if (u.getHost() == null || !"http".equalsIgnoreCase(u.getScheme()) || u.getUserInfo() != null) { reply(out, 400, "Bad Request"); return; }
            String host = u.getHost();
            if (host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length() - 1);
            int pt = u.getPort() <= 0 ? 80 : u.getPort();
            List<String> keep = new ArrayList<>();
            long contentLen = 0; boolean hasLen = false;
            for (int i = 1; i < lines.length; i++) {
                String h = lines[i];
                if (h.isEmpty()) continue;
                if (h.charAt(0) == 32 || h.charAt(0) == 9) { reply(out, 400, "Bad Request"); return; }
                int c2 = h.indexOf(58);
                if (c2 <= 0) { reply(out, 400, "Bad Request"); return; }
                String k = h.substring(0, c2).trim().toLowerCase(Locale.ROOT);
                String v = h.substring(c2 + 1).trim();
                if (k.equals("transfer-encoding")) { reply(out, 501, "Not Implemented"); return; }
                if (k.equals("content-length")) {
                    if (hasLen) { reply(out, 400, "Bad Request"); return; }
                    contentLen = Long.parseLong(v);
                    if (contentLen < 0) { reply(out, 400, "Bad Request"); return; }
                    hasLen = true;
                } else if (!HOP.contains(k)) keep.add(h);
            }
            if (destFilter != null && !destFilter.allow(host, pt, false)) { errors.incrementAndGet(); reply(out, 403, "Forbidden"); return; }
            try {
                up = connector.connect(host, pt, 10000);
                live.add(up);
                String path = u.getRawPath();
                if (path == null || path.isEmpty()) path = "/";
                if (u.getRawQuery() != null) path += "?" + u.getRawQuery();
                StringBuilder sb = new StringBuilder();
                sb.append(method).append(' ').append(path).append(' ').append(ver).append("\r\n");
                sb.append("Host: ").append(u.getRawAuthority()).append("\r\n");
                for (String h : keep) sb.append(h).append("\r\n");
                if (hasLen) sb.append("Content-Length: ").append(contentLen).append("\r\n");
                sb.append("Connection: close\r\n\r\n");
                byte[] req = sb.toString().getBytes(StandardCharsets.ISO_8859_1);
                OutputStream uo = up.getOutputStream();
                uo.write(req); bytesUp.addAndGet(req.length);
                // body bytes already read in head buffer
                int avail = hl - he;
                int fromBuf = (int) Math.max(0, Math.min(avail, contentLen));
                if (fromBuf > 0) { uo.write(head, he, fromBuf); contentLen -= fromBuf; bytesUp.addAndGet(fromBuf); }
                byte[] buf = new byte[8192];
                while (contentLen > 0) {
                    int r = in.read(buf, 0, (int) Math.min(8192, contentLen));
                    if (r < 0) { close(up); return; }
                    Ctl.pace(client, r, true);
                    uo.write(buf, 0, r); contentLen -= r; bytesUp.addAndGet(r);
                }
                uo.flush();
                up.setSoTimeout(IDLE_TIMEOUT_MS);
                InputStream ui = up.getInputStream();
                int r;
                while ((r = ui.read(buf)) >= 0) { Ctl.pace(client, r, false); out.write(buf, 0, r); bytesDown.addAndGet(r); }
                out.flush();
                close(up);
            } catch (IOException e) { errors.incrementAndGet(); try { reply(out, 502, "Bad Gateway"); } catch (Exception ignored) {} }
        } catch (Exception e) {
            errors.incrementAndGet();
        } finally {
            if (up != null) close(up);
        }
    }

    private void tunnel(final Socket client, final Socket up) {
        Future<?> f = pool.submit(() -> {
            try {
                InputStream i = client.getInputStream();
                OutputStream o = up.getOutputStream();
                byte[] b = new byte[8192];
                int n;
                while ((n = i.read(b)) >= 0) { Ctl.pace(client, n, true); o.write(b, 0, n); o.flush(); bytesUp.addAndGet(n); }
                try { up.shutdownOutput(); } catch (IOException e) {}
            } catch (IOException e) { close(client); close(up); }
        });
        try {
            InputStream i = up.getInputStream();
            OutputStream o = client.getOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = i.read(b)) >= 0) { Ctl.pace(client, n, false); o.write(b, 0, n); o.flush(); bytesDown.addAndGet(n); }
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
