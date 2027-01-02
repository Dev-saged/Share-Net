package com.wasl.relay;

import android.content.Context;
import android.content.SharedPreferences;

final class RunLog {
    private RunLog() {}

    private static SharedPreferences p(Context c) {
        return c.getApplicationContext().getSharedPreferences("wasl_run", 0);
    }

    static void heartbeat(Context c) {
        p(c).edit().putBoolean("running", true).putLong("hb", System.currentTimeMillis()).apply();
    }

    static void stopped(Context c, String why) {
        p(c).edit().putBoolean("running", false).putString("why", why == null ? "" : why)
                .putLong("at", System.currentTimeMillis()).commit();
    }

    static void clear(Context c) { p(c).edit().remove("why").remove("at").commit(); }

    static boolean wasRunning(Context c) { return p(c).getBoolean("running", false); }

    static String why(Context c) { return p(c).getString("why", ""); }

    static long at(Context c) { return p(c).getLong("at", 0); }

    static void reconcile(Context c) {
        SharedPreferences sp = p(c);
        if (sp.getBoolean("running", false)) {
            sp.edit().putBoolean("running", false)
                    .putString("why", "killed: التطبيق انتهى بدون إيقاف منه (غالباً النظام أوقفه بالخلفية)")
                    .putLong("at", sp.getLong("hb", System.currentTimeMillis())).commit();
        }
    }
}
