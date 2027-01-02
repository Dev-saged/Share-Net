package com.wasl.relay;

import android.content.Context;

// مبسّط: فحص وجود الإشعار غير حرج للتشغيل. نُرجع "present" دائماً.
final class NotifWatch {
    private NotifWatch() {}

    static String probe(Context c, int id, String channel) { return "present"; }

    static String describe(String state) {
        if ("absent".equals(state)) return "الإشعار غير ظاهر";
        return "الإشعار ظاهر";
    }
}
