package com.wasl.relay;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

public class MainActivity extends Activity {
    static final String PAGE = "file:///android_asset/index.html";
    static final int REQ_PERMS = 1, REQ_NOTIF = 2, REQ_VPN = 77;
    WebView web;

    static String res(boolean ok, String msg) {
        try { return new JSONObject().put("ok", ok).put("msg", msg).toString(); }
        catch (Exception e) { return "{\"ok\":false}"; }
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        CrashLog.install(this);
        if (!"running".equals(RelayService.state) && !"starting".equals(RelayService.state)) RunLog.reconcile(this);
        getWindow().setStatusBarColor(Color.parseColor("#0B2540"));
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#F3F5FA"));
        android.webkit.WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setAllowContentAccess(false);
        ws.setSupportZoom(false);
        ws.setJavaScriptCanOpenWindowsAutomatically(false);
        web.addJavascriptInterface(new Bridge(), "WaslBridge");
        web.addJavascriptInterface(new NetsBridge(this), "WaslNets");
        web.addJavascriptInterface(new WifiBridge(this), "WaslWifi");
        setContentView(web);
        web.loadUrl(PAGE);
    }

    @Override protected void onDestroy() {
        if (web != null) { web.removeJavascriptInterface("WaslBridge"); web.destroy(); }
        super.onDestroy();
    }

    @Override protected void onResume() {
        super.onResume();
        try {
            if ("running".equals(RelayService.state))
                startService(new Intent(this, RelayService.class).setAction("refresh"));
            else if (ReceiverCtl.active(this))
                startService(new Intent(this, hev.sockstun.TProxyService.class).setAction(hev.sockstun.TProxyService.ACTION_REFRESH));
        } catch (Exception e) {}
    }

    void add(ArrayList<String> list, String perm) {
        if (checkSelfPermission(perm) != 0) list.add(perm);
    }

    void launchReceiver() {
        ReceiverCtl.rlog(this, "EVT: user pressed connect");
        ReceiverCtl.writeState(this, "starting", "");
        try { startForegroundService(new Intent(this, hev.sockstun.TProxyService.class)); }
        catch (Throwable e) { ReceiverCtl.writeState(this, "error", "تعذر تشغيل الخدمة: " + e.getClass().getSimpleName()); }
    }

    @Override protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (req == REQ_VPN) {
            if (result != -1) {
                ReceiverCtl.rlog(this, "END:vpnperm  (VPN permission not granted)");
                ReceiverCtl.writeState(this, "error", "ما تم منح الإذن، فما بدأ الاتصال.");
            } else launchReceiver();
        }
    }

    final class Bridge {
        @JavascriptInterface public String state() {
            Context c = MainActivity.this;
            try {
                JSONObject o = new JSONObject();
                o.put("state", RelayService.state);
                o.put("mode", Settings.mode(c));
                o.put("name", Settings.name(c));
                o.put("pwSaved", SecretStore.has(c));
                o.put("band", Settings.band(c));
                o.put("batteryOk", true);
                boolean run = "running".equals(RelayService.state);
                if (run) {
                    o.put("ssid", RelayService.ssid).put("pass", RelayService.pass).put("ip", RelayService.ip)
                            .put("port", RelayService.PROXY_PORT).put("reqBand", RelayService.requestedBand)
                            .put("effBand", RelayService.effectiveBand).put("nameIgnored", RelayService.nameIgnored)
                            .put("reqName", RelayService.requestedName).put("customIgnored", RelayService.customIgnored)
                            .put("socksPort", RelayService.SOCKS_PORT).put("socksPass", RelayService.socksPass)
                            .put("socksNote", RelayService.socksNote).put("share", AppShare.on());
                    HttpProxy hp = RelayService.proxy;
                    if (hp != null) {
                        o.put("conns", hp.connections.get()).put("up", hp.bytesUp.get())
                                .put("down", hp.bytesDown.get()).put("errors", hp.errors.get());
                        JSONArray seen = new JSONArray();
                        for (String s : hp.recentClients(300000)) seen.put(s);
                        o.put("seen", seen);
                    }
                    SocksProxy sp = RelayService.socks;
                    if (sp != null) o.put("sConns", sp.connections.get()).put("sRefused", sp.refused.get()).put("sErrors", sp.errors.get());
                    JSONArray devs = new JSONArray();
                    JSONArray p2pNames = new JSONArray();
                    for (String[] d : RelayService.p2pClients) {
                        devs.put(new JSONObject().put("name", d[0]).put("mac", d[1]).put("status", d[2]));
                        if (d[0] != null && !d[0].isEmpty()) p2pNames.put(d[0]);
                    }
                    o.put("devices", devs).put("p2pNames", p2pNames);
                    JSONArray ctl = new JSONArray();
                    for (Ctl.Dev d : Ctl.list(60000)) {
                        String nm = Ctl.nameKnown(d.ip);
                        ctl.put(new JSONObject().put("ip", d.ip).put("name", nm == null ? "" : nm)
                                .put("up", d.up).put("down", d.down).put("limit", d.limit).put("blocked", d.blocked));
                    }
                    o.put("ctl", ctl);
                } else {
                    if (AppShare.on()) AppShare.stop();
                    Ctl.reset();
                }
                long[] sp = Ctl.speed();
                o.put("spDown", sp[0]).put("spUp", sp[1]);
                if (!RunLog.why(c).isEmpty()) o.put("lastStop", RunLog.why(c)).put("lastStopAt", RunLog.at(c));
                if (!RelayService.existingName.isEmpty())
                    o.put("eg", new JSONObject().put("name", RelayService.existingName).put("owner", RelayService.existingOwner)
                            .put("clients", RelayService.existingClients).put("ours", RelayService.existingName.startsWith("DIRECT-wl-")));
                if (!RelayService.endMsg.isEmpty()) o.put("endMsg", RelayService.endMsg);
                String crash = CrashLog.last(c);
                if (!crash.isEmpty()) o.put("crash", crash);
                o.put("test", RelayService.testResult);
                o.put("log", RelayService.getLog());
                // receiver
                String[] rs = ReceiverCtl.readState(c);
                o.put("rState", rs[0]).put("rInfo", rs[1]);
                o.put("rLog", ReceiverCtl.readLog(c));
                o.put("rIpSaved", Settings.recvIp(c));
                o.put("rPwSaved", SecretStore.hasNamed(c, "recv"));
                try {
                    ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
                    o.put("rGuess", ReceiverCtl.guessSender(cm));
                    o.put("rVpnOther", RelayService.vpnActive(cm) && !ReceiverCtl.active(c));
                } catch (Exception e) {}
                return o.toString();
            } catch (Exception e) { return "{}"; }
        }

        @JavascriptInterface public String check() {
            Context c = MainActivity.this;
            StringBuilder b = new StringBuilder();
            b.append("Wi-Fi Direct: ").append(getPackageManager().hasSystemFeature("android.hardware.wifi.direct") ? "مدعوم" : "غير مدعوم").append("\n");
            android.net.wifi.WifiManager wm = (android.net.wifi.WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
            b.append("دعم 5GHz: ").append(wm.is5GHzBandSupported() ? "نعم (حسب النظام)" : "لا").append("\n");
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            b.append("اتصال Wi-Fi بدون اتصال ثاني: ").append(RelayService.wifiNetwork(cm) != null ? "موجود" : "غير موجود").append("\n");
            b.append("اتصال ثاني: ").append(RelayService.vpnActive(cm) ? "شغّال (اطفيه قبل التشغيل)" : "مطفّي").append("\n");
            b.append("Android ").append(Build.VERSION.RELEASE).append("  ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append("\n");
            b.append("الاختبار الحقيقي: اتصل بالواي فاي ثم اضغط ابدأ المشاركة.");
            return res(true, b.toString());
        }

        @JavascriptInterface public String save(String name, String pass, int band) {
            Context c = MainActivity.this;
            if (name == null) name = ""; if (pass == null) pass = "";
            if (!name.isEmpty()) { String e = PasswordPolicy.checkName(name); if (e != null) return res(false, e); }
            if (!pass.isEmpty()) {
                String e = PasswordPolicy.check(pass);
                if (e != null) return res(false, e);
                if (!SecretStore.save(c, pass)) return res(false, "تعذر حفظ كلمة السر على هالجهاز");
            }
            if (!name.isEmpty()) Settings.setName(c, name);
            Settings.setBand(c, band == 2 ? 2 : (band == 1 ? 1 : 0));
            return res(true, "تم الحفظ. بينطبق عند بدء المشاركة الجاية.");
        }

        @JavascriptInterface public String setSocks(String pw) {
            Context c = MainActivity.this;
            if (pw != null && ReceiverCtl.validNewSocksPassword(pw)) {
                if (SecretStore.save(c, "socks", pw)) {
                    boolean run = "running".equals(RelayService.state) || "starting".equals(RelayService.state);
                    return res(true, run ? "تم الحفظ. بتنطبق عند بدء المشاركة الجاية (أوقف وابدأ من جديد)." : "تم الحفظ. بتنطبق عند بدء المشاركة الجاية.");
                }
                return res(false, "تعذر حفظ كلمة السر على هالجهاز");
            }
            return res(false, "كلمة سر الاتصال لازم تكون من 1 إلى 255 بايت.");
        }

        @JavascriptInterface public String setMode(String m) {
            Context c = MainActivity.this;
            if (!RelayService.state.equals("running") && !RelayService.state.equals("starting") && !ReceiverCtl.active(c)) {
                Settings.setMode(c, m);
                return res(true, "");
            }
            return res(false, "أوقف التشغيل الحالي أولاً قبل تغيير الوضع.");
        }

        @JavascriptInterface public String start() {
            if (!"sender".equals(Settings.mode(MainActivity.this)))
                return res(false, "الوضع الحالي مستقبل. غيّره إلى مرسل أولاً.");
            final ArrayList<String> need = new ArrayList<>();
            if (Build.VERSION.SDK_INT < 33) add(need, "android.permission.ACCESS_FINE_LOCATION");
            else { add(need, "android.permission.NEARBY_WIFI_DEVICES"); add(need, "android.permission.POST_NOTIFICATIONS"); }
            if (need.isEmpty()) {
                runOnUiThread(() -> {
                    Intent i = new Intent(MainActivity.this, RelayService.class);
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
                });
                return res(true, "");
            }
            runOnUiThread(() -> requestPermissions(need.toArray(new String[0]), REQ_PERMS));
            return res(false, "اسمح بالصلاحيات ثم اضغط ابدأ مرة ثانية");
        }

        @JavascriptInterface public String stop() {
            runOnUiThread(() -> startService(new Intent(MainActivity.this, RelayService.class).setAction("stop")));
            return res(true, "");
        }

        @JavascriptInterface public String share(boolean on) {
            Context c = MainActivity.this;
            if (!on) { AppShare.stop(); return res(true, ""); }
            String ip = RelayService.ip;
            if ("running".equals(RelayService.state) && ip != null && !ip.isEmpty()) {
                boolean ok = AppShare.startFromAssets(c, ip, ip.substring(0, ip.lastIndexOf('.') + 1));
                return res(ok, ok ? "http://" + ip + ":8088" : "ما زبطت");
            }
            return res(false, "شغّل المشاركة أول");
        }

        @JavascriptInterface public String copy(String key) {
            if (!"running".equals(RelayService.state)) return res(false, "المشاركة مش شغالة");
            String v = "ip".equals(key) ? RelayService.ip : "socks".equals(key) ? RelayService.socksPass
                    : "ssid".equals(key) ? RelayService.ssid : "wifipass".equals(key) ? RelayService.pass : null;
            if (v == null || v.isEmpty()) return res(false, "ما في قيمة للنسخ");
            final String val = v;
            runOnUiThread(() -> {
                try { ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Wasl Relay", val)); } catch (Throwable e) {}
            });
            return res(true, "");
        }

        @JavascriptInterface public String copyRlog() {
            final String log = ReceiverCtl.readLog(MainActivity.this);
            runOnUiThread(() -> {
                try { ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Wasl Relay log", log)); } catch (Throwable e) {}
            });
            return res(true, "");
        }

        @JavascriptInterface public String clearRlog() { ReceiverCtl.clearLog(MainActivity.this); return res(true, ""); }
        @JavascriptInterface public String clearCrash() { CrashLog.clear(MainActivity.this); return res(true, ""); }
        @JavascriptInterface public String clearStop() { RunLog.clear(MainActivity.this); return res(true, ""); }

        @JavascriptInterface public String batteryRequest() {
            runOnUiThread(() -> {
                try { startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()))); }
                catch (Throwable e) { try { startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); } catch (Throwable ignored) {} }
            });
            return res(true, "");
        }

        @JavascriptInterface public String kick(String ip, boolean block) {
            if (ip == null) return res(false, "");
            if (block) Ctl.kick(ip); else Ctl.allow(ip);
            return res(true, "");
        }

        @JavascriptInterface public String limit(String ip, double kbps) {
            if (ip == null) return res(false, "");
            Ctl.setLimit(ip, (long) (kbps * 1024));
            return res(true, "");
        }

        @JavascriptInterface public String endGroup(final String name) {
            if (name == null || name.isEmpty()) return res(false, "");
            RelayService.endMsg = "جاري إنهاء المجموعة...";
            runOnUiThread(() -> {
                try {
                    android.net.wifi.p2p.WifiP2pManager m = (android.net.wifi.p2p.WifiP2pManager) getSystemService(WIFI_P2P_SERVICE);
                    final android.net.wifi.p2p.WifiP2pManager.Channel chn = m.initialize(MainActivity.this, getMainLooper(), null);
                    m.requestGroupInfo(chn, g -> {
                        if (g != null && name.equals(g.getNetworkName())) {
                            m.removeGroup(chn, new android.net.wifi.p2p.WifiP2pManager.ActionListener() {
                                public void onSuccess() { RelayService.endMsg = "تم إنهاء المجموعة."; RelayService.existingName = ""; }
                                public void onFailure(int r) { RelayService.endMsg = "تعذر إنهاء المجموعة."; }
                            });
                        } else { RelayService.endMsg = "ما في مجموعة حالياً. اضغط ابدأ المشاركة."; RelayService.existingName = ""; }
                    });
                } catch (Exception e) { RelayService.endMsg = "تعذر إنهاء المجموعة: " + e.getClass().getSimpleName(); }
            });
            return res(true, "");
        }

        @JavascriptInterface public String recvSavedPw() {
            String v = SecretStore.loadNamed(MainActivity.this, "recv");
            return res(true, v == null ? "" : v);
        }

        @JavascriptInterface public String recvForget() {
            Context c = MainActivity.this;
            if (ReceiverCtl.active(c)) return res(false, "أوقف الاتصال أولاً.");
            SecretStore.clearNamed(c, "recv");
            Settings.setRecvIp(c, "");
            return res(true, "تم مسح العنوان وكلمة السر المحفوظين.");
        }

        @JavascriptInterface public String recvStop() {
            runOnUiThread(() -> {
                if (ReceiverCtl.active(MainActivity.this))
                    startService(new Intent(MainActivity.this, hev.sockstun.TProxyService.class).setAction(hev.sockstun.TProxyService.ACTION_STOP));
            });
            return res(true, "");
        }

        @JavascriptInterface public String recvStart(String ip, String pw) {
            Context c = MainActivity.this;
            if (!"receiver".equals(Settings.mode(c))) return res(false, "غيّر الوضع إلى مستقبل أولاً.");
            if ("running".equals(RelayService.state) || "starting".equals(RelayService.state)) return res(false, "هالجهاز شغّال كمرسل. أوقفه أولاً.");
            if (ReceiverCtl.active(c)) return res(false, "وضع المستقبل شغّال أصلاً.");
            if (ip == null) ip = "";
            ip = ip.trim();
            if (!ReceiverCtl.validSenderAddress(ip)) return res(false, "عنوان الجهاز المرسل لازم يكون عنوان محلي مثل 192.168.49.1");
            if (pw == null) pw = "";
            if (pw.isEmpty() && SecretStore.hasNamed(c, "recv")) pw = SecretStore.loadNamed(c, "recv");
            if (pw == null || !ReceiverCtl.validPassword(pw)) return res(false, "اكتب كلمة سر الاتصال كما تظهر على الجهاز الأول (من 1 إلى 255 بايت).");
            if (!SecretStore.save(c, "recv", pw)) return res(false, "تعذر حفظ كلمة السر على هالجهاز");
            Settings.setRecvIp(c, ip);
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0) {
                runOnUiThread(() -> requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF));
                return res(false, "اسمح بالإشعارات ثم اضغط ابدأ مرة ثانية");
            }
            runOnUiThread(() -> {
                Intent prep = VpnService.prepare(MainActivity.this);
                if (prep != null) {
                    try { startActivityForResult(prep, REQ_VPN); }
                    catch (Exception e) { ReceiverCtl.writeState(MainActivity.this, "error", "تعذر فتح شاشة الإذن"); }
                } else launchReceiver();
            });
            return res(true, "");
        }
    }
}
