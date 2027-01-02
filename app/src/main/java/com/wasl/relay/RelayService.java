package com.wasl.relay;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.net.wifi.WifiManager;
import android.net.wifi.p2p.WifiP2pConfig;
import android.net.wifi.p2p.WifiP2pDevice;
import android.net.wifi.p2p.WifiP2pGroup;
import android.net.wifi.p2p.WifiP2pManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class RelayService extends Service {
    public static final int PROXY_PORT = 8080, SOCKS_PORT = 1080;
    private static final Random RNG = new Random();
    private static final StringBuffer logBuf = new StringBuffer();

    public static volatile String state = "stopped";
    public static volatile String ssid = "", pass = "", ip = "", socksPass = "", socksNote = "";
    public static volatile String effectiveBand = "", requestedName = "", existingName = "", endMsg = "", testResult = "";
    public static volatile int requestedBand;
    public static volatile boolean nameIgnored, customIgnored, customRequested, existingOwner;
    public static volatile int existingClients;
    public static volatile String[][] p2pClients = new String[0][];
    public static volatile HttpProxy proxy;
    public static volatile SocksProxy socks;
    static volatile int gen;

    private final Handler h = new Handler(Looper.getMainLooper());
    private WifiP2pManager mgr;
    private WifiP2pManager.Channel ch;
    private BroadcastReceiver p2pRx;
    private PowerManager.WakeLock wl;
    private WifiManager.WifiLock wifiLock;
    private String pendingPw;
    private boolean ownedGroup, resuming, restartPending, wifiBefore;
    private int restartToken, restartCount, beat, nullStreak, probeFails, nullGroupChecks;
    private long restartWindow;
    private String lastFgText = "", lastNotif = "";
    private boolean lastUplink;

    static void log(String s) {
        logBuf.append(new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date())).append("  ").append(s).append("\n");
        if (logBuf.length() > 6000) logBuf.delete(0, logBuf.length() - 5000);
    }

    static String logTail() {
        String s = logBuf.toString().trim();
        int i = s.lastIndexOf(10);
        return i >= 0 ? s.substring(i + 1) : s;
    }

    static String getLog() { return logBuf.toString(); }

    private static String rand(int n) {
        String a = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) b.append(a.charAt(RNG.nextInt(a.length())));
        return b.toString();
    }

    static boolean vpnActive(ConnectivityManager cm) {
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities c = cm.getNetworkCapabilities(n);
            if (c != null && c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return true;
        }
        return false;
    }

    static Network wifiNetwork(ConnectivityManager cm) {
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities c = cm.getNetworkCapabilities(n);
            if (c != null && c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    && !c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                    && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return n;
        }
        return null;
    }

    private boolean wifiUplink() {
        return wifiNetwork((ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE)) != null;
    }

    // upstream dial bound to the Wi-Fi network (never cellular), refusing if VPN or blocked
    static Socket dial(ConnectivityManager cm, String host, int port, int timeout) throws java.io.IOException {
        if (vpnActive(cm)) throw new SocksProxy.Denied("VPN active, refusing");
        Network w = wifiNetwork(cm);
        if (w == null) throw new java.net.NoRouteToHostException("no Wi-Fi uplink (cellular fallback disabled)");
        InetAddress[] addrs = w.getAllByName(host);
        java.io.IOException last = null;
        boolean anyAllowed = false;
        for (InetAddress a : addrs) {
            if (SocksProxy.literalBlocked(a)) continue;
            anyAllowed = true;
            Socket s = null;
            try {
                s = w.getSocketFactory().createSocket();
                s.connect(new InetSocketAddress(a, port), timeout);
                if (SocksProxy.literalBlocked(s.getInetAddress())) throw new SocksProxy.Denied("blocked connected address");
                return s;
            } catch (java.io.IOException e) {
                if (s != null) try { s.close(); } catch (Exception ignored) {}
                last = e;
            }
        }
        if (!anyAllowed) throw new SocksProxy.Denied("blocked destination");
        if (last == null) last = new java.io.IOException("no address");
        throw last;
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() { super.onCreate(); CrashLog.install(this); }

    @Override public void onDestroy() {
        if ("running".equals(state) || "starting".equals(state)) { cleanup("destroyed"); state = "stopped"; }
        super.onDestroy();
    }

    @Override public void onTaskRemoved(Intent i) {
        log("app swiped from recents; the sharing service keeps running");
        super.onTaskRemoved(i);
    }

    @Override public int onStartCommand(Intent in, int flags, int startId) {
        String action = in == null ? null : in.getAction();
        if ("stop".equals(action)) { stopAll("stopped by user"); stopSelf(); return START_NOT_STICKY; }
        if (in == null && !"running".equals(state) && !"starting".equals(state)) {
            if (RunLog.wasRunning(this)) {
                log("process was killed by the system; resuming sharing with the same network name and password");
                resuming = true;
            } else { stopSelf(); return START_STICKY; }
        } else if (in != null && restartPending) {
            restartPending = false; restartToken++; resuming = false; state = "stopped";
        } else if (in != null && !"running".equals(state) && !"starting".equals(state)) {
            resuming = false;
        }
        if ("refresh".equals(action)) {
            if ("running".equals(state)) foreground(lastFgText);
            else if (!"starting".equals(state)) stopSelf();
            return START_STICKY;
        }
        try {
            if ("running".equals(state) || "starting".equals(state)) foreground(state);
            else startAll();
        } catch (Throwable e) {
            log("start error: " + e);
            try { cleanup("error"); } catch (Throwable ignored) {}
            state = "error";
            testResult = "تعذر التشغيل: " + e.getClass().getSimpleName();
            stopSelf();
        }
        return START_STICKY;
    }

    private boolean foreground(String text) {
        try {
            if (Build.VERSION.SDK_INT >= 26)
                ((NotificationManager) getSystemService(NOTIFICATION_SERVICE))
                        .createNotificationChannel(new NotificationChannel("relay", "كرت نت", NotificationManager.IMPORTANCE_LOW));
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "relay") : new Notification.Builder(this);
            b.setContentTitle("كرت نت").setContentText(text).setSmallIcon(android.R.drawable.stat_sys_upload).setOngoing(true).setCategory("service");
            if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
            lastFgText = text;
            b.addAction(new Notification.Action.Builder(0, "إيقاف",
                    PendingIntent.getService(this, 1, new Intent(this, RelayService.class).setAction("stop"),
                            PendingIntent.FLAG_IMMUTABLE)).build());
            b.setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));
            if (Build.VERSION.SDK_INT >= 29)
                startForeground(1, b.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
            else startForeground(1, b.build());
            return true;
        } catch (Throwable e) {
            log("startForeground failed: " + e.getClass().getSimpleName() + ": " + e.getMessage());
            return false;
        }
    }

    private void startAll() {
        final int g = ++gen;
        state = "starting"; ssid = ""; pass = ""; ip = ""; testResult = "";
        ownedGroup = false; customIgnored = false; nameIgnored = false;
        requestedName = ""; existingName = ""; existingClients = 0; endMsg = "";
        if (!foreground("starting")) {
            cleanup("error"); state = "error";
            testResult = "تعذر التشغيل: النظام رفض تشغيل خدمة المشاركة بالمقدمة. " + logTail();
            stopSelf(); return;
        }
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        if (ReceiverCtl.active(this)) { fail(g, "وضع المستقبل شغّال على هالجهاز. أوقفه أولاً؛ الجهاز الواحد ما بيكون مرسل ومستقبل بنفس الوقت."); return; }
        if (vpnActive(cm)) { fail(g, "اتصال ثاني شغّال. اطفيه أولاً، التطبيق ما بيتجاوزه."); return; }
        if (SecretStore.has(this) && SecretStore.load(this) == null) {
            fail(g, "كلمة السر المحفوظة تعطلت ولا يمكن قراءتها. اضغط \"رجوع للاسم وكلمة السر العشوائية\" أو اكتب كلمة سر جديدة واحفظها."); return;
        }
        wifiBefore = wifiNetwork(cm) != null;
        log("Wi-Fi uplink before group: " + (wifiBefore ? "yes" : "NO"));
        if (!wifiBefore) { fail(g, "مش متصل بواي فاي فيه إنترنت. اتصل بشبكة الواي فاي أولاً؛ التطبيق ما بيستخدم بيانات الموبايل."); return; }
        wl = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "wasl:relay");
        wl.acquire(14400000L);
        mgr = (WifiP2pManager) getSystemService(WIFI_P2P_SERVICE);
        if (mgr == null) { fail(g, "Wi-Fi Direct not supported on this phone"); return; }
        ch = mgr.initialize(this, getMainLooper(), null);
        if (ch == null) { fail(g, "Wi-Fi Direct channel unavailable"); return; }
        try {
            mgr.requestGroupInfo(ch, group -> onExistingGroup(g, group));
        } catch (SecurityException e) {
            fail(g, "permission missing: allow the requested permissions");
        }
    }

    private void onExistingGroup(int g, WifiP2pGroup group) {
        if (g != gen) return;
        String name = group != null ? group.getNetworkName() : null;
        boolean ourResume = group != null && name != null && !name.isEmpty() && resuming
                && group.isGroupOwner() && name.equals(SecretStore.loadNamed(this, "resume_nm"));
        if (ourResume) {
            log("removing our own leftover group before resuming");
            try { mgr.removeGroup(ch, null); } catch (Exception e) {}
            h.postDelayed(() -> { if (g == gen) create(g); }, 2000);
            return;
        }
        if (group == null || name == null || name.isEmpty()) {
            if (group != null) log("ignoring an existing group object with no name (treated as no group)");
            create(g);
            return;
        }
        existingName = name;
        existingOwner = group.isGroupOwner();
        existingClients = group.getClientList() != null ? group.getClientList().size() : 0;
        fail(g, "في مجموعة Wi-Fi Direct شغالة مسبقاً (" + name + "). التطبيق ما بينهيها لحاله. تقدر تنهيها من الكرت اللي تحت بعد تأكيدك.");
    }

    private void create(int g) {
        String nm = Settings.name(this);
        if (nm.isEmpty()) nm = "Relay" + rand(4);
        String wantSsid = "DIRECT-wl-" + nm;
        int band = Settings.band(this);
        requestedBand = band;
        if (band == 2 && !((WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE)).is5GHzBandSupported()) {
            fail(g, "هالموبايل ما بيدعم 5GHz حسب النظام. اختر تلقائي أو 2.4GHz."); return;
        }
        String resumeNm = resuming ? SecretStore.loadNamed(this, "resume_nm") : null;
        String resumePw = resuming ? SecretStore.loadNamed(this, "resume_pw") : null;
        if (resumeNm != null && resumePw != null) wantSsid = resumeNm;
        requestedName = wantSsid;
        String saved = SecretStore.load(this);
        customRequested = saved != null;
        String pw;
        if (resumeNm != null && resumePw != null) pw = resumePw;
        else pw = customRequested ? saved : rand(16);
        pendingPw = pw;
        ownedGroup = true;
        int opBand = band == 2 ? 2 : (band == 1 ? 1 : 0);
        try {
            WifiP2pConfig cfg = new WifiP2pConfig.Builder()
                    .setNetworkName(wantSsid)
                    .setPassphrase(pw)
                    .setGroupOperatingBand(opBand)
                    .build();
            log("createGroup " + wantSsid);
            mgr.createGroup(ch, cfg, new WifiP2pManager.ActionListener() {
                @Override public void onSuccess() {
                    if (g == gen) { log("createGroup accepted"); poll(g, 0); }
                    else { try { mgr.removeGroup(ch, null); } catch (Exception e) {} }
                }
                @Override public void onFailure(int r) {
                    if (g == gen) fail(g, "createGroup failed (" + reason(r) + ")");
                }
            });
        } catch (SecurityException e) {
            fail(g, "permission missing: allow the requested permissions");
        } catch (Exception e) {
            fail(g, "createGroup error: " + e.getClass().getSimpleName());
        }
    }

    static String reason(int r) {
        if (r == 1) return "P2P unsupported";
        if (r == 2) return "busy, try again";
        return "error " + r;
    }

    private void poll(final int g, final int tries) {
        if (g != gen) return;
        try {
            mgr.requestGroupInfo(ch, group -> {
                if (g != gen) return;
                String ipAddr = null;
                if (group != null && group.isGroupOwner() && group.getInterface() != null)
                    ipAddr = ifaceIp(group.getInterface());
                if (group == null || !group.isGroupOwner() || group.getPassphrase() == null || ipAddr == null) {
                    if (tries < 12) h.postDelayed(() -> poll(g, tries + 1), 1000);
                    else fail(g, "group never got a usable address");
                } else {
                    try { ready(g, group, ipAddr); }
                    catch (Exception e) { fail(g, "internal error: " + e.getClass().getSimpleName() + " " + e.getMessage()); }
                }
            });
        } catch (SecurityException e) { fail(g, "permission missing"); }
    }

    private String ifaceIp(String iface) {
        try {
            NetworkInterface ni = NetworkInterface.getByName(iface);
            if (ni == null) return null;
            for (java.net.InterfaceAddress ia : ni.getInterfaceAddresses())
                if (ia.getAddress() instanceof Inet4Address) return ia.getAddress().getHostAddress();
        } catch (Exception e) {}
        return null;
    }

    private void ready(final int g, WifiP2pGroup group, String ipAddr) {
        ssid = group.getNetworkName();
        pass = group.getPassphrase();
        ip = ipAddr;
        customIgnored = customRequested && !pass.equals(pendingPw);
        effectiveBand = describeBand(group);
        nameIgnored = !requestedName.isEmpty() && !requestedName.equals(ssid);
        log("group up: " + ssid + " ip " + ip + " band " + effectiveBand
                + (nameIgnored ? "  (name differs from requested " + requestedName + ")" : "")
                + (customRequested ? (customIgnored ? "  (custom password NOT applied by the system)" : "  (custom password applied)") : ""));
        final ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        final String prefix = ip.substring(0, ip.lastIndexOf('.') + 1);
        try {
            InetAddress bind = InetAddress.getByName(ip);
            HttpProxy.Connector conn = (host, port, to) -> dial(cm, host, port, to);
            HttpProxy.Logger lg = RelayService::log;
            HttpProxy.ClientFilter cf = a -> a instanceof Inet4Address && a.getHostAddress().startsWith(prefix);
            HttpProxy.DestFilter httpDf = (host, port, connect) -> !connect ? (port == 80 || port == 8080) : (port == 443 || port == 8443);
            HttpProxy hp = new HttpProxy(PROXY_PORT, bind, cf, httpDf, conn, lg);
            try { hp.start(); proxy = hp; socksNote = ""; }
            catch (Exception e) { fail(g, "proxy could not start: " + e.getClass().getSimpleName()); return; }

            String saved = SecretStore.loadNamed(this, "socks");
            String socksPw;
            if (saved != null && saved.length() >= 8) socksPw = saved;
            else {
                socksPw = rand(10);
                if (!SecretStore.save(this, "socks", socksPw))
                    socksNote = "تعذر حفظ كلمة سر الاتصال، هالكلمة لهالجلسة فقط";
            }
            socksPass = socksPw;
            SocksProxy.Connector sConn = (host, port, to) -> conn.connect(host, port, to);
            SocksProxy sp = new SocksProxy(SOCKS_PORT, bind, cf, "wasl", socksPw, sConn, lg);
            try {
                sp.start(); socks = sp;
                NameRecv.start(ip, prefix);
                AppShare.startFromAssets(this, ip, prefix);
            } catch (Exception e) {
                hp.stop(); proxy = null;
                fail(g, "تعذر تشغيل الاستقبال: " + e.getClass().getSimpleName()); return;
            }

            p2pRx = new BroadcastReceiver() {
                @Override public void onReceive(Context c, Intent i) {
                    if (g != gen || !"running".equals(state)) return;
                    NetworkInfo ni = i.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO);
                    if (ni == null || !ni.isConnected()) {
                        try { mgr.requestGroupInfo(ch, grp -> onConnCheck(g, grp)); } catch (Exception e) {}
                    }
                }
            };
            registerReceiver(p2pRx, new IntentFilter(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION));

            try {
                int lockMode = Build.VERSION.SDK_INT >= 29 ? 4 /*HIGH_PERF*/ : 3;
                wifiLock = ((WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE)).createWifiLock(lockMode, "wasl:relay");
                wifiLock.acquire();
            } catch (Exception e) { log("wifi lock failed: " + e.getClass().getSimpleName()); }

            state = "running";
            SecretStore.save(this, "resume_nm", ssid);
            SecretStore.save(this, "resume_pw", pass);
            RunLog.heartbeat(this);
            foreground(ssid + "  " + ip + "  HTTP:" + PROXY_PORT + " استقبال:" + SOCKS_PORT);
            log("proxy listening on " + ip + ":" + PROXY_PORT);
            h.postDelayed(() -> watchdog(g), 3000);
            h.postDelayed(() -> concurrencyTest(g), 5000);
            h.postDelayed(() -> concurrencyTest(g), 20000);
        } catch (Exception e) {
            fail(g, "bad group address");
        }
    }

    private void onConnCheck(int g, WifiP2pGroup group) {
        if (g != gen || !"running".equals(state)) return;
        if (group != null) { nullGroupChecks = 0; return; }
        if (++nullGroupChecks < 3) {
            log("group info empty once, rechecking");
            h.postDelayed(() -> { try { mgr.requestGroupInfo(ch, grp -> onConnCheck(g, grp)); } catch (Exception e) {} }, 2000);
        } else {
            log("Wi-Fi Direct group ended");
            if (!tryRestart("Wi-Fi Direct group ended")) { stopAll("group ended and could not be restarted"); stopSelf(); }
        }
    }

    static String describeBand(WifiP2pGroup g) {
        if (Build.VERSION.SDK_INT < 34) return "غير معروف على هالنسخة من أندرويد";
        int f;
        try { f = g.getFrequency(); } catch (Throwable t) { return "غير معروف"; }
        if (f >= 2400 && f < 2500) return "2.4GHz (" + f + " MHz)";
        if (f >= 4900 && f < 5900) return "5GHz (" + f + " MHz)";
        if (f >= 5925) return "6GHz (" + f + " MHz)";
        return "غير معروف";
    }

    private void watchdog(int g) {
        if (g != gen || !"running".equals(state)) return;
        if (vpnActive((ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE))) {
            log("VPN detected, stopping the relay");
            stopAll("توقفت المشاركة: اتصال ثاني شغّال"); stopSelf(); return;
        }
        if (wl != null && !wl.isHeld()) wl.acquire(14400000L);
        RunLog.heartbeat(this);
        refreshClients(g);
        boolean up = wifiUplink();
        if (up != lastUplink) { lastUplink = up; log(up ? "Wi-Fi uplink is back" : "Wi-Fi uplink LOST (relay stays up, waiting for Wi-Fi)"); }
        if ((++beat % 5) == 0) selfProbe(g);
        h.postDelayed(() -> watchdog(g), 3000);
    }

    private void concurrencyTest(int g) {
        if (g != gen || !"running".equals(state)) return;
        boolean up = wifiUplink();
        log("concurrency check: " + (up ? "Wi-Fi still connected" : "Wi-Fi disconnected"));
        if (!up) testResult = "لاحظنا إن الواي فاي ما عاد متصل بعد تشغيل المجموعة. ممكن بسبب إعدادات أو انقطاع مؤقت أو قيد بالموبايل؛ جرّب مرة ثانية أو أعد الاتصال بالواي فاي.";
    }

    private void refreshClients(final int g) {
        try {
            if (mgr == null || ch == null) return;
            mgr.requestGroupInfo(ch, group -> {
                if (g != gen || !"running".equals(state)) return;
                if (group == null) {
                    if (++nullStreak >= 5) {
                        nullStreak = 0;
                        if (!tryRestart("Wi-Fi Direct reports no group")) { stopAll("group gone and could not be restarted"); stopSelf(); }
                    }
                    return;
                }
                nullStreak = 0;
                if (group.getClientList() == null) return;
                List<String[]> list = new ArrayList<>();
                for (WifiP2pDevice d : group.getClientList())
                    list.add(new String[]{d.deviceName != null ? d.deviceName : "", d.deviceAddress != null ? d.deviceAddress : "", String.valueOf(d.status)});
                p2pClients = list.toArray(new String[0][]);
            });
        } catch (Throwable e) {}
    }

    private void selfProbe(final int g) {
        final String target = ip;
        new Thread(() -> {
            boolean ok = false;
            try {
                boolean found = false;
                java.util.Enumeration<NetworkInterface> e = NetworkInterface.getNetworkInterfaces();
                while (e != null && e.hasMoreElements())
                    for (java.net.InterfaceAddress ia : e.nextElement().getInterfaceAddresses())
                        if (target.equals(ia.getAddress().getHostAddress())) found = true;
                if (found) {
                    Socket s = new Socket();
                    s.connect(new InetSocketAddress(target, SOCKS_PORT), 1500);
                    s.close(); ok = true;
                }
            } catch (Exception ex) { ok = false; }
            final boolean r = ok;
            h.post(() -> onProbe(g, r));
        }).start();
    }

    private void onProbe(int g, boolean ok) {
        if (g != gen || !"running".equals(state)) return;
        if (ok) { probeFails = 0; return; }
        if (++probeFails >= 2) {
            probeFails = 0;
            if (!tryRestart("group address or relay listener no longer reachable")) { stopAll("relay unreachable and could not be restarted"); stopSelf(); }
        }
    }

    private boolean tryRestart(String why) {
        long now = System.currentTimeMillis();
        if (now - restartWindow > 600000) { restartWindow = now; restartCount = 0; }
        if (restartCount >= 6) return false;
        restartCount++;
        log("restarting sharing (" + restartCount + "/6): " + why);
        cleanup("restarting: " + why);
        state = "starting";
        testResult = "إعادة تشغيل المشاركة تلقائياً: " + why;
        resuming = true; restartPending = true;
        final int tok = ++restartToken;
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (tok == restartToken && restartPending && "starting".equals(state)) {
                restartPending = false; state = "stopped";
                try { startAll(); }
                catch (Throwable e) { log("restart error: " + e); state = "error"; stopForeground(true); stopSelf(); }
            }
        }, 4000);
        return true;
    }

    private void fail(int g, String msg) {
        if (g != gen) return;
        log("ERROR " + msg);
        if (resuming && !msg.startsWith("اتصال ثاني") && tryRestart(msg)) return;
        cleanup("error: " + msg);
        resuming = false; restartPending = false;
        SecretStore.clearNamed(this, "resume_pw");
        SecretStore.clearNamed(this, "resume_nm");
        state = "error";
        testResult = "تعذر التشغيل: " + msg;
        stopForeground(true);
        stopSelf();
    }

    private void stopAll(String why) {
        resuming = false; restartPending = false; restartToken++;
        SecretStore.clearNamed(this, "resume_pw");
        SecretStore.clearNamed(this, "resume_nm");
        cleanup(why);
        state = "stopped"; testResult = why; log(why);
        stopForeground(true);
    }

    private void cleanup(String why) {
        if ("running".equals(state) || "starting".equals(state)) RunLog.stopped(this, why);
        gen++;
        h.removeCallbacksAndMessages(null);
        if (p2pRx != null) { try { unregisterReceiver(p2pRx); } catch (Exception e) {} p2pRx = null; }
        HttpProxy hp = proxy; proxy = null; if (hp != null) hp.stop();
        SocksProxy sp = socks; socks = null; if (sp != null) sp.stop();
        NameRecv.stop();
        AppShare.stop();
        socksPass = "";
        final WifiP2pManager.Channel c = ch;
        try {
            if (mgr != null && c != null && ownedGroup) mgr.removeGroup(c, null);
        } catch (Exception e) {}
        ownedGroup = false;
        ch = null;
        if (c != null && Build.VERSION.SDK_INT >= 27)
            new Handler(Looper.getMainLooper()).postDelayed(() -> { try { c.close(); } catch (Exception e) {} }, 5000);
        if (wl != null && wl.isHeld()) wl.release();
        if (wifiLock != null && wifiLock.isHeld()) wifiLock.release();
        wifiLock = null;
        p2pClients = new String[0][];
        ssid = ""; pass = ""; ip = ""; pendingPw = null; effectiveBand = "";
    }
}
