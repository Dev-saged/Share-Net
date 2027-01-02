package com.wasl.relay;

import android.app.Activity;
import android.content.Intent;
import android.provider.Settings;
import android.webkit.JavascriptInterface;

// WaslWifi: فتح إعدادات الواي فاي ليتصل المستخدم بشبكة المرسل
public final class WifiBridge {
    private final Activity a;

    public WifiBridge(Activity act) { this.a = act; }

    @JavascriptInterface
    public void open() {
        a.runOnUiThread(() -> {
            try { a.startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)); }
            catch (Throwable e) {
                try { a.startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Throwable ignored) {}
            }
        });
    }
}
