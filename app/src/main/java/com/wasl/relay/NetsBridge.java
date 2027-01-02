package com.wasl.relay;

import android.content.Context;
import android.content.SharedPreferences;
import android.webkit.JavascriptInterface;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

// WaslNets: الشبكات المحفوظة (اسم + كلمة سر الواي فاي + كلمة سر الاتصال)
public final class NetsBridge {
    private final Context a;

    public NetsBridge(Context c) { this.a = c; }

    private SharedPreferences p() { return a.getSharedPreferences("wasl_nets", 0); }

    @JavascriptInterface
    public String put(String name, String wifiPass, String socksPass) {
        try {
            if (name == null || name.isEmpty() || name.length() > 40 || wifiPass == null || socksPass == null)
                return "{\"ok\":false}";
            if (SecretStore.save(a, "net_" + name, wifiPass + "\n" + socksPass)) {
                Set<String> s = new LinkedHashSet<>(p().getStringSet("names", new LinkedHashSet<String>()));
                s.remove(name); s.add(name);
                p().edit().putStringSet("names", s).commit();
                return "{\"ok\":true}";
            }
        } catch (Exception e) {}
        return "{\"ok\":false}";
    }

    @JavascriptInterface
    public String list() {
        JSONArray arr = new JSONArray();
        try {
            ArrayList<String> names = new ArrayList<>(p().getStringSet("names", new LinkedHashSet<String>()));
            Collections.sort(names);
            for (String n : names) {
                String v = SecretStore.loadNamed(a, "net_" + n);
                if (v == null) continue;
                int nl = v.indexOf('\n');
                if (nl < 0) continue;
                arr.put(new JSONObject().put("n", n).put("p", v.substring(0, nl)).put("s", v.substring(nl + 1)));
            }
        } catch (Exception e) {}
        return arr.toString();
    }

    @JavascriptInterface
    public String del(String name) {
        try {
            Set<String> s = new LinkedHashSet<>(p().getStringSet("names", new LinkedHashSet<String>()));
            s.remove(name);
            p().edit().putStringSet("names", s).commit();
            SecretStore.clearNamed(a, "net_" + name);
        } catch (Exception e) {}
        return "{}";
    }
}
