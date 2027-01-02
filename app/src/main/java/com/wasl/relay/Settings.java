package com.wasl.relay;

import android.content.Context;
import android.content.SharedPreferences;

public final class Settings {
    static final int BAND_AUTO = 0, BAND_2G = 1, BAND_5G = 2;
    static final String SENDER = "sender", RECEIVER = "receiver";

    private Settings() {}

    private static SharedPreferences p(Context c) {
        return c.getSharedPreferences("wasl_settings", 0);
    }

    static int band(Context c) {
        int v = p(c).getInt("band", 0);
        return (v >= 0 && v <= 2) ? v : 0;
    }

    static void setBand(Context c, int b) {
        p(c).edit().putInt("band", b).commit();
    }

    static String mode(Context c) {
        return "receiver".equals(p(c).getString("mode", "sender")) ? "receiver" : "sender";
    }

    static void setMode(Context c, String m) {
        p(c).edit().putString("mode", "receiver".equals(m) ? "receiver" : "sender").commit();
    }

    static String name(Context c) {
        String v = p(c).getString("name", "");
        return PasswordPolicy.checkName(v) == null ? v : "";
    }

    static void setName(Context c, String n) {
        p(c).edit().putString("name", n).commit();
    }

    public static String recvIp(Context c) {
        return p(c).getString("recv_ip", "");
    }

    static void setRecvIp(Context c, String ip) {
        p(c).edit().putString("recv_ip", ip).commit();
    }
}
