package com.wasl.relay;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import java.io.PrintWriter;
import java.io.StringWriter;

final class CrashLog {
    private static boolean installed;

    private CrashLog() {}

    private static SharedPreferences p(Context c) {
        return c.getSharedPreferences("wasl_crash", 0);
    }

    static synchronized void install(Context ctx) {
        if (installed) return;
        installed = true;
        final Context app = ctx.getApplicationContext();
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                StringWriter sw = new StringWriter();
                e.printStackTrace(new PrintWriter(sw));
                String s = sw.toString();
                if (s.length() > 3000) s = s.substring(0, 3000);
                p(app).edit().putString("last", Build.VERSION.SDK_INT + " " + Build.MODEL + "\n" + s).commit();
            } catch (Throwable ignored) {
            }
            if (prev != null) prev.uncaughtException(t, e);
        });
    }

    static String last(Context c) { return p(c).getString("last", ""); }

    static void clear(Context c) { p(c).edit().remove("last").commit(); }
}
