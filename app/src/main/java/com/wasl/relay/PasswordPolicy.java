package com.wasl.relay;

public final class PasswordPolicy {
    public static final String SSID_PREFIX = "DIRECT-wl-";

    private PasswordPolicy() {}

    public static String check(String p) {
        if (p == null) return "كلمة السر فاضية";
        if (p.length() < 8) return "كلمة السر لازم تكون 8 أحرف على الأقل";
        if (p.length() > 63) return "كلمة السر لازم تكون 63 حرف أو أقل";
        for (int i = 0; i < p.length(); i++) {
            char c = p.charAt(i);
            if (c < 32 || c > 126) return "استخدم حروف إنجليزية وأرقام ورموز عادية فقط";
        }
        return null;
    }

    public static String checkName(String p) {
        if (p == null || p.isEmpty()) return "اسم الشبكة فاضي";
        int max = 32 - SSID_PREFIX.length();
        if (p.length() > max) return "اسم الشبكة طويل: الحد الأقصى " + max + " حرف";
        if (!p.matches("[A-Za-z0-9._-]+"))
            return "اسم الشبكة: حروف إنجليزية وأرقام و . _ - فقط، بدون مسافات";
        return null;
    }
}
