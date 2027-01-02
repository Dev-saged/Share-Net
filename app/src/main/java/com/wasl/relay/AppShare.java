package com.wasl.relay;

import android.content.Context;

import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// يبثّ تطبيق المستقبِل (recv.apk) على المنفذ 8088 ليحمّله الجهاز الثاني من المتصفح.
public final class AppShare {
    public static final int PORT = 8088;
    private static volatile ServerSocket server;

    private AppShare() {}

    public static boolean on() { return server != null; }

    public static synchronized boolean start(String apkPath, final String bindIp, final String prefix) {
        if (server != null) return true;
        try {
            final ServerSocket ss = new ServerSocket();
            ss.setReuseAddress(true);
            ss.bind(new InetSocketAddress(InetAddress.getByName(bindIp), PORT), 8);
            server = ss;
            final String path = apkPath;
            Thread t = new Thread(() -> {
                while (server == ss) {
                    try {
                        Socket s = ss.accept();
                        if (s.getInetAddress().getHostAddress().startsWith(prefix)) {
                            Thread h = new Thread(() -> serve(s, path), "share-h");
                            h.setDaemon(true);
                            h.start();
                        } else {
                            s.close();
                        }
                    } catch (Exception e) {
                        if (server != ss) return;
                    }
                }
            }, "share-accept");
            t.setDaemon(true);
            t.start();
            return true;
        } catch (Exception e) {
            server = null;
            return false;
        }
    }

    public static boolean startFromAssets(Context ctx, String bindIp, String prefix) {
        if (server != null) return true;
        try {
            File f = new File(ctx.getCacheDir(), "r.apk");
            InputStream in = ctx.getAssets().open("recv.bin");
            FileOutputStream out = new FileOutputStream(f);
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.close();
            in.close();
            return start(f.getPath(), bindIp, prefix);
        } catch (Exception e) {
            return false;
        }
    }

    private static void serve(Socket s, String apkPath) {
        try {
            s.setSoTimeout(15000);
            BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), "ISO-8859-1"));
            String first = r.readLine();
            String line;
            while ((line = r.readLine()) != null && line.length() > 0) {
                if (line.regionMatches(true, 0, "User-Agent:", 0, 11)) {
                    Matcher m = Pattern.compile("Android [0-9.]+; ([^;)]+?)(?: Build|;|\\))").matcher(line);
                    if (m.find()) Ctl.setModel(s.getInetAddress().getHostAddress(), m.group(1).trim());
                }
            }
            BufferedOutputStream out = new BufferedOutputStream(s.getOutputStream());
            if (first == null || !first.startsWith("GET /wasl.apk")) {
                byte[] html = ("<!doctype html><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'>"
                        + "<body style='font-family:sans-serif;text-align:center;padding:40px' dir=rtl><h2>كرت نت</h2>"
                        + "<p><a href=/wasl.apk style='display:inline-block;padding:16px 36px;background:#10a37f;color:#fff;border-radius:12px;text-decoration:none;font-size:20px'>تنزيل التطبيق</a></p></body>")
                        .getBytes("UTF-8");
                out.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: "
                        + html.length + "\r\nConnection: close\r\n\r\n").getBytes());
                out.write(html);
            } else {
                File apk = new File(apkPath);
                out.write(("HTTP/1.1 200 OK\r\nContent-Type: application/vnd.android.package-archive\r\n"
                        + "Content-Disposition: attachment; filename=\"wasl.apk\"\r\nContent-Length: "
                        + apk.length() + "\r\nConnection: close\r\n\r\n").getBytes());
                FileInputStream in = new FileInputStream(apk);
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                in.close();
            }
            out.flush();
            s.close();
        } catch (Exception e) {
            try { s.close(); } catch (Exception ignored) {}
        }
    }

    public static synchronized void stop() {
        ServerSocket s = server;
        server = null;
        if (s != null) try { s.close(); } catch (Exception ignored) {}
    }
}
