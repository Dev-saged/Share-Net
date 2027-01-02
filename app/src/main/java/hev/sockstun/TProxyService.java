package hev.sockstun;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileOutputStream;

import com.wasl.relay.MainActivity;
import com.wasl.relay.ReceiverCtl;
import com.wasl.relay.Settings;
import com.wasl.relay.SecretStore;

public class TProxyService extends VpnService {
    static { System.loadLibrary("hev-socks5-tunnel"); }

    private static native void TProxyStartService(String configPath, int fd);
    private static native void TProxyStopService();
    private static native long[] TProxyGetStats();

    public static final String ACTION_STOP = "com.wasl.relay.RECV_STOP";
    public static final String ACTION_REFRESH = "com.wasl.relay.RECV_REFRESH";

    private ParcelFileDescriptor tun;

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) { stopTun(); ReceiverCtl.writeState(this, "stopped", ""); stopSelf(); return START_NOT_STICKY; }
        if (ACTION_REFRESH.equals(action)) { foreground(); return START_STICKY; }
        startTun();
        return START_STICKY;
    }

    private void startTun() {
        try {
            String senderIp = Settings.recvIp(this);
            String pw = SecretStore.loadNamed(this, "recv");
            if (senderIp == null || senderIp.isEmpty() || pw == null) {
                ReceiverCtl.writeState(this, "error", "العنوان أو كلمة السر غير محفوظين");
                stopSelf(); return;
            }
            foreground();
            ReceiverCtl.writeState(this, "starting", "");
            ReceiverCtl.rlog(this, "EVT: building tunnel to " + senderIp);

            Builder b = new Builder();
            b.setMtu(8500);
            b.addAddress("198.18.0.1", 15);
            b.addRoute("0.0.0.0", 0);
            b.addDnsServer("198.18.0.2");
            b.setBlocking(false);
            try { b.addDisallowedApplication(getPackageName()); } catch (Exception e) {}
            if (Build.VERSION.SDK_INT >= 29) b.setMetered(false);
            tun = b.establish();
            if (tun == null) { ReceiverCtl.writeState(this, "error", "تعذر إنشاء النفق"); stopSelf(); return; }

            File cfg = new File(getFilesDir(), "tproxy.yml");
            FileOutputStream o = new FileOutputStream(cfg, false);
            o.write(ReceiverCtl.tunnelConfig(senderIp, ReceiverCtl.SOCKS_PORT, ReceiverCtl.SOCKS_USER, pw).getBytes("UTF-8"));
            o.close();

            TProxyStartService(cfg.getAbsolutePath(), tun.getFd());
            ReceiverCtl.writeState(this, "running", "0|0|r");
            ReceiverCtl.rlog(this, "EVT: tunnel up");
        } catch (Throwable e) {
            ReceiverCtl.rlog(this, "END:died  " + e.getClass().getSimpleName());
            ReceiverCtl.writeState(this, "error", "تعذر التشغيل: " + e.getClass().getSimpleName());
            stopTun();
            stopSelf();
        }
    }

    private void stopTun() {
        try { TProxyStopService(); } catch (Throwable e) {}
        if (tun != null) { try { tun.close(); } catch (Exception e) {} tun = null; }
        stopForeground(true);
    }

    @Override public void onDestroy() { stopTun(); super.onDestroy(); }

    @Override public void onRevoke() {
        ReceiverCtl.rlog(this, "END:revoked  (system or another VPN ended it)");
        ReceiverCtl.writeState(this, "stopped", "النظام أو اتصال ثاني أنهى الاتصال");
        stopTun(); stopSelf();
        super.onRevoke();
    }

    private void foreground() {
        try {
            if (Build.VERSION.SDK_INT >= 26)
                ((NotificationManager) getSystemService(NOTIFICATION_SERVICE))
                        .createNotificationChannel(new NotificationChannel("recv", "كرت نت — استقبال", NotificationManager.IMPORTANCE_LOW));
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "recv") : new Notification.Builder(this);
            b.setContentTitle("كرت نت — استقبال").setContentText("الاتصال شغّال").setSmallIcon(android.R.drawable.stat_sys_download).setOngoing(true);
            b.setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));
            startForeground(2, b.build());
        } catch (Throwable e) {}
    }
}
