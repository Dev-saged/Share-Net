package com.wasl.relay;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.RouteInfo;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;

public final class ReceiverCtl {
    private static final String FILE = "recv_state.txt", LOGF = "recv_log.txt";
    public static final int SOCKS_PORT = 1080;
    public static final String SOCKS_USER = "wasl";

    private ReceiverCtl() {}

    public static boolean active(Context c) {
        String s = readState(c)[0];
        return "running".equals(s) || "starting".equals(s);
    }

    public static void writeState(Context c, String state, String info) {
        try {
            FileOutputStream o = new FileOutputStream(new File(c.getFilesDir(), FILE), false);
            o.write((state + "|" + System.currentTimeMillis() + "|" + info.replace('\n', ' ')).getBytes(StandardCharsets.UTF_8));
            o.close();
        } catch (Throwable e) {}
    }

    public static String[] readState(Context c) {
        try {
            File f = new File(c.getFilesDir(), FILE);
            if (!f.exists()) return new String[]{"stopped", ""};
            byte[] b = new byte[(int) Math.min(f.length(), 2000)];
            FileInputStream in = new FileInputStream(f);
            int n = in.read(b);
            in.close();
            if (n < 0) n = 0;
            String[] p = new String(Arrays.copyOf(b, n), StandardCharsets.UTF_8).split("\\|", 3);
            if (p.length >= 3) {
                long age = System.currentTimeMillis() - Long.parseLong(p[1]);
                if ((!"running".equals(p[0]) && !"starting".equals(p[0])) || age <= 12000)
                    return new String[]{p[0], p[2]};
                return new String[]{"stopped", "توقفت الخدمة بشكل غير متوقع"};
            }
            return new String[]{"stopped", ""};
        } catch (Throwable e) {
            return new String[]{"stopped", ""};
        }
    }

    public static String rawState(Context c) { return readState(c)[0]; }

    public static synchronized void rlog(Context c, String msg) {
        try {
            File f = new File(c.getFilesDir(), LOGF);
            if (f.length() > 20000) {
                byte[] all = new byte[(int) f.length()];
                FileInputStream in = new FileInputStream(f);
                int n = in.read(all);
                in.close();
                byte[] tail = Arrays.copyOfRange(all, Math.max(0, n - 12000), Math.max(0, n));
                int nl = 0; while (nl < tail.length && tail[nl] != 10) nl++;
                FileOutputStream o = new FileOutputStream(f, false);
                if (nl + 1 < tail.length) o.write(tail, nl + 1, tail.length - nl - 1);
                o.close();
            }
            String ts = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date());
            FileOutputStream o = new FileOutputStream(f, true);
            o.write((ts + "  " + msg.replace('\n', ' ') + "\n").getBytes(StandardCharsets.UTF_8));
            o.close();
        } catch (Throwable e) {}
    }

    public static String readLog(Context c) {
        try {
            File f = new File(c.getFilesDir(), LOGF);
            if (!f.exists()) return "";
            int cap = (int) Math.min(f.length(), 6000);
            byte[] b = new byte[cap];
            FileInputStream in = new FileInputStream(f);
            long skip = f.length() - cap;
            if (skip > 0) in.skip(skip);
            int n = Math.max(in.read(b), 0);
            in.close();
            String s = new String(Arrays.copyOf(b, n), StandardCharsets.UTF_8);
            int nl = s.indexOf(10);
            if (f.length() > 6000 && nl >= 0) s = s.substring(nl + 1);
            return s;
        } catch (Throwable e) { return ""; }
    }

    public static void clearLog(Context c) {
        try { new File(c.getFilesDir(), LOGF).delete(); } catch (Throwable e) {}
    }

    public static String guessSender(ConnectivityManager cm) {
        try {
            for (Network n : cm.getAllNetworks()) {
                NetworkCapabilities cap = cm.getNetworkCapabilities(n);
                if (cap == null || !cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue;
                LinkProperties lp = cm.getLinkProperties(n);
                if (lp == null) continue;
                for (RouteInfo r : lp.getRoutes()) {
                    InetAddress gw = r.getGateway();
                    if (gw instanceof Inet4Address && validSenderAddress(gw.getHostAddress())) return gw.getHostAddress();
                }
            }
        } catch (Exception e) {}
        return "";
    }

    public static Network wifiToSender(ConnectivityManager cm, String senderIp) {
        try {
            byte[] target = InetAddress.getByName(senderIp).getAddress();
            for (Network n : cm.getAllNetworks()) {
                NetworkCapabilities cap = cm.getNetworkCapabilities(n);
                if (cap == null || !cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue;
                LinkProperties lp = cm.getLinkProperties(n);
                if (lp == null) continue;
                for (LinkAddress la : lp.getLinkAddresses()) {
                    byte[] a = la.getAddress().getAddress();
                    if (a.length == 4 && a[0] == target[0] && a[1] == target[1] && a[2] == target[2]) return n;
                }
            }
        } catch (Exception e) {}
        return null;
    }

    // SOCKS5 handshake+auth probe; returns null ok, or "auth"/"proto"/"io:..."
    public static String probe(Socket s, String user, String pw) {
        try {
            s.setSoTimeout(5000);
            OutputStream o = s.getOutputStream();
            java.io.InputStream in = s.getInputStream();
            o.write(new byte[]{5, 1, 2}); o.flush();
            int a = in.read(), b = in.read();
            if (a != 5 || b != 2) return "proto";
            byte[] u = user.getBytes(StandardCharsets.UTF_8), p = pw.getBytes(StandardCharsets.UTF_8);
            ByteArrayOutputStream req = new ByteArrayOutputStream();
            req.write(1); req.write(u.length); req.write(u); req.write(p.length); req.write(p);
            o.write(req.toByteArray()); o.flush();
            int v = in.read(), st = in.read();
            if (v != 1) return "proto";
            return st != 0 ? "auth" : null;
        } catch (Exception e) {
            return "io:" + e.getClass().getSimpleName();
        }
    }

    public static boolean validSenderAddress(String p) {
        if (p == null || !p.matches("\\d{1,3}(\\.\\d{1,3}){3}")) return false;
        String[] parts = p.split("\\.");
        int[] v = new int[4];
        for (int i = 0; i < 4; i++) {
            if (parts[i].length() > 1 && parts[i].startsWith("0")) return false;
            int x = Integer.parseInt(parts[i]);
            if (x > 255) return false;
            v[i] = x;
        }
        if (v[0] == 10) return true;
        if (v[0] == 172 && v[1] >= 16 && v[1] <= 31) return true;
        return v[0] == 192 && v[1] == 168;
    }

    public static boolean validPassword(String p) {
        if (p == null || p.isEmpty()) return false;
        int i = 0;
        while (i < p.length()) {
            char c = p.charAt(i);
            if (c == 0) return false;
            if (Character.isHighSurrogate(c)) {
                i++;
                if (i >= p.length() || !Character.isLowSurrogate(p.charAt(i))) return false;
            } else if (Character.isLowSurrogate(c)) return false;
            i++;
        }
        return p.getBytes(StandardCharsets.UTF_8).length <= 255;
    }

    public static boolean validNewSocksPassword(String p) { return validPassword(p); }

    public static String tunnelConfig(String senderIp, int socksPort, String user, String pw) {
        return "misc:\n  task-stack-size: 81920\ntunnel:\n  mtu: 8500\n  icmp: 'reply'\nsocks5:\n  port: " + socksPort
                + "\n  address: " + yamlQuote(senderIp) + "\n  udp: 'udp'\n  username: " + yamlQuote(user)
                + "\n  password: " + yamlQuote(pw)
                + "\nmapdns:\n  address: 198.18.0.2\n  port: 53\n  network: 240.0.0.0\n  netmask: 240.0.0.0\n  cache-size: 10000\n";
    }

    public static String yamlQuote(String s) {
        StringBuilder b = new StringBuilder("\"");
        int i = 0;
        while (i < s.length()) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            if (cp == '"') b.append("\\\"");
            else if (cp == '\\') b.append("\\\\");
            else if (cp < 32 || cp > 126) b.append(cp > 0xFFFF ? String.format("\\U%08X", cp) : String.format("\\u%04X", cp));
            else b.append((char) cp);
        }
        return b.append('"').toString();
    }
}
