package com.wasl.relay;

import android.net.TrafficStats;

import java.io.BufferedReader;
import java.io.FileReader;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class Ctl {
    static final class Dev {
        final String ip;
        volatile boolean blocked;
        volatile long up, down, limit, last;
        long nextFree;
        final Set<Socket> socks = Collections.newSetFromMap(new ConcurrentHashMap<Socket, Boolean>());

        Dev(String ip) { this.ip = ip; }
    }

    private static final ConcurrentHashMap<String, Dev> devs = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, String> names = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, String> models = new ConcurrentHashMap<>();
    private static long lrx, ltx, lt, srx, stx;

    private Ctl() {}

    static Dev dev(String ip) {
        Dev d = devs.get(ip);
        if (d == null) {
            d = new Dev(ip);
            Dev prev = devs.putIfAbsent(ip, d);
            if (prev != null) d = prev;
        }
        return d;
    }

    public static boolean admit(Socket s) {
        Dev d = dev(s.getInetAddress().getHostAddress());
        d.last = System.currentTimeMillis();
        if (d.blocked) return false;
        d.socks.add(s);
        return true;
    }

    public static void done(Socket s) {
        Dev d = devs.get(s.getInetAddress().getHostAddress());
        if (d != null) d.socks.remove(s);
    }

    public static void allow(String ip) { dev(ip).blocked = false; }

    public static void kick(String ip) {
        Dev d = dev(ip);
        d.blocked = true;
        for (Socket s : new ArrayList<>(d.socks)) {
            try { s.close(); } catch (Exception ignored) {}
        }
        d.socks.clear();
    }

    public static void setLimit(String ip, long kbps) { dev(ip).limit = Math.max(0, kbps); }

    public static void setName(String ip, String n) { names.put(ip, n); }

    public static void setModel(String ip, String m) {
        if (m != null && m.length() > 1 && m.length() <= 40)
            models.put(ip, m.replaceAll("[\\p{Cntrl}<>]", ""));
    }

    static String nameKnown(String ip) {
        String n = names.get(ip);
        if (n != null) return n;
        return models.get(ip);
    }

    public static void pace(Socket s, int n, boolean up) {
        Dev d = devs.get(s.getInetAddress().getHostAddress());
        if (d == null) return;
        if (up) d.up += n; else d.down += n;
        long lim = d.limit;
        if (lim <= 0) return;
        long now = System.currentTimeMillis();
        if (d.nextFree < now) d.nextFree = now;
        long wait = d.nextFree - now;
        d.nextFree += ((long) n * 1000) / lim;
        if (wait > 0) {
            try { Thread.sleep(Math.min(wait, 2000)); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
    }

    public static List<Dev> list(long withinMs) {
        long now = System.currentTimeMillis();
        List<Dev> out = new ArrayList<>();
        for (Dev d : devs.values())
            if (d.blocked || d.limit > 0 || (now - d.last) < withinMs) out.add(d);
        Collections.sort(out, new Comparator<Dev>() {
            public int compare(Dev a, Dev b) { return Long.compare(b.last, a.last); }
        });
        return out;
    }

    public static void reset() { devs.clear(); names.clear(); models.clear(); }

    public static synchronized long[] speed() {
        long now = System.currentTimeMillis();
        long rx = TrafficStats.getTotalRxBytes();
        long tx = TrafficStats.getTotalTxBytes();
        if (lt != 0 && (now - lt) >= 900) {
            long dt = now - lt;
            srx = ((rx - lrx) * 1000) / dt;
            stx = ((tx - ltx) * 1000) / dt;
            lrx = rx; ltx = tx; lt = now;
        } else if (lt == 0) {
            lrx = rx; ltx = tx; lt = now;
        }
        return new long[]{Math.max(0, srx), Math.max(0, stx)};
    }
}
