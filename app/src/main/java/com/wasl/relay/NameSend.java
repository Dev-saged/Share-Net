package com.wasl.relay;

import android.content.Context;
import android.os.Build;
import android.provider.Settings;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URLEncoder;

public final class NameSend {
    public static final int PORT = 8089;

    private NameSend() {}

    static String name(Context c) {
        String n = null;
        try { n = Settings.Global.getString(c.getContentResolver(), "device_name"); } catch (Exception e) {}
        if (n == null || n.trim().isEmpty()) {
            try { n = Settings.Secure.getString(c.getContentResolver(), "bluetooth_name"); } catch (Exception e) {}
        }
        if (n == null || n.trim().isEmpty()) n = Build.MANUFACTURER + " " + Build.MODEL;
        return n.trim();
    }

    public static void send(Context c, final String senderIp) {
        if (senderIp == null || senderIp.isEmpty()) return;
        final String nm = name(c);
        Thread t = new Thread(() -> {
            try {
                Socket s = new Socket();
                s.connect(new InetSocketAddress(InetAddress.getByName(senderIp), PORT), 2500);
                s.setSoTimeout(2500);
                s.getOutputStream().write(("GET /hi?n=" + URLEncoder.encode(nm, "UTF-8")
                        + " HTTP/1.0\r\n\r\n").getBytes("ISO-8859-1"));
                s.getOutputStream().flush();
                s.getInputStream().read();
                s.close();
            } catch (Exception ignored) {}
        }, "name-send");
        t.setDaemon(true);
        t.start();
    }
}
