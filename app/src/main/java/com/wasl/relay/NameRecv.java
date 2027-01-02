package com.wasl.relay;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;

public final class NameRecv {
    private static volatile ServerSocket server;

    private NameRecv() {}

    public static synchronized void start(String bindIp, final String prefix) {
        if (server != null) return;
        try {
            final ServerSocket ss = new ServerSocket();
            ss.setReuseAddress(true);
            ss.bind(new InetSocketAddress(InetAddress.getByName(bindIp), NameSend.PORT), 8);
            server = ss;
            Thread t = new Thread(() -> loop(ss, prefix), "name-recv");
            t.setDaemon(true);
            t.start();
        } catch (Exception e) {
            server = null;
        }
    }

    private static void loop(ServerSocket ss, String prefix) {
        while (server == ss) {
            Socket s;
            try {
                s = ss.accept();
            } catch (Exception e) {
                if (server == ss) continue; else return;
            }
            try {
                String ip = s.getInetAddress().getHostAddress();
                if (!ip.startsWith(prefix)) { s.close(); continue; }
                s.setSoTimeout(2000);
                String line = new BufferedReader(new InputStreamReader(s.getInputStream(), "ISO-8859-1")).readLine();
                if (line != null && line.startsWith("GET /hi?n=")) {
                    String q = line.substring(10);
                    int sp = q.indexOf(' ');
                    if (sp > 0) q = q.substring(0, sp);
                    String nm = URLDecoder.decode(q, "UTF-8").replaceAll("[\\p{Cntrl}<>]", "").trim();
                    if (nm.length() > 40) nm = nm.substring(0, 40);
                    if (!nm.isEmpty()) Ctl.setName(ip, nm);
                }
                s.getOutputStream().write("HTTP/1.0 200 OK\r\nContent-Length: 0\r\n\r\n".getBytes());
                s.close();
            } catch (Exception e) {
                try { s.close(); } catch (Exception ignored) {}
            }
        }
    }

    public static synchronized void stop() {
        ServerSocket s = server;
        server = null;
        if (s != null) try { s.close(); } catch (Exception ignored) {}
    }
}
