package hev.sockstun

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import java.io.File

/// نفق VPN لجهاز المستقبل: يبني واجهة tun ويشغّل مكتبة hev-socks5-tunnel التي توجّه كل
/// تطبيقات الجهاز عبر SOCKS5 الخاص بالمرسل (192.168.49.1:1080). اسم الكلاس والدوال مطابقان
/// لعقد المكتبة الأصلية (hev/sockstun/TProxyService + TProxyStartService/StopService).
class TProxyService : VpnService() {
    companion object {
        const val ACTION_CONNECT = "hev.sockstun.CONNECT"
        const val ACTION_DISCONNECT = "hev.sockstun.DISCONNECT"
        const val EXTRA_HOST = "socks_host"
        const val EXTRA_PORT = "socks_port"
        private const val CHANNEL_ID = "sharenet_vpn"
        private const val NOTIF_ID = 4122

        init {
            System.loadLibrary("hev-socks5-tunnel")
        }
    }

    private external fun TProxyStartService(configPath: String, fd: Int)
    private external fun TProxyStopService()

    private var pfd: ParcelFileDescriptor? = null
    @Volatile private var worker: Thread? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DISCONNECT) {
            stopTunnel()
            stopSelf()
            return START_NOT_STICKY
        }
        val host = intent?.getStringExtra(EXTRA_HOST) ?: "192.168.49.1"
        val port = intent?.getIntExtra(EXTRA_PORT, 1080) ?: 1080
        startTunnel(host, port)
        return START_STICKY
    }

    private fun startTunnel(host: String, port: Int) {
        if (worker != null) return
        val builder = Builder()
            .setSession("كرت نت")
            .setMtu(8500)
            .addAddress("198.18.0.1", 32)
            .addRoute("0.0.0.0", 0)
            .addDnsServer("198.18.0.2")
        try {
            builder.addDisallowedApplication(packageName)
        } catch (_: Exception) {
        }
        val fd = try {
            builder.establish()
        } catch (_: Exception) {
            null
        } ?: run {
            stopSelf(); return
        }
        pfd = fd

        val cfg = buildString {
            append("tunnel:\n")
            append("  mtu: 8500\n")
            append("socks5:\n")
            append("  port: ").append(port).append('\n')
            append("  address: '").append(host).append("'\n")
            append("  udp: 'udp'\n")
            append("misc:\n")
            append("  task-stack-size: 81920\n")
            append("  connect-timeout: 5000\n")
            append("  read-write-timeout: 60000\n")
        }
        val cfgFile = File(filesDir, "tproxy.yml")
        cfgFile.writeText(cfg)

        startForegroundSafe()
        val t = Thread {
            try {
                TProxyStartService(cfgFile.absolutePath, fd.fd)
            } catch (_: Throwable) {
            }
        }
        t.isDaemon = true
        worker = t
        t.start()
    }

    private fun stopTunnel() {
        try {
            TProxyStopService()
        } catch (_: Throwable) {
        }
        worker = null
        try {
            pfd?.close()
        } catch (_: Exception) {
        }
        pfd = null
        stopForegroundCompat()
    }

    private fun startForegroundSafe() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "استقبال الإنترنت", NotificationManager.IMPORTANCE_LOW),
            )
        }
        val notif: Notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("كرت نت")
            .setContentText("مستقبِل الإنترنت شغّال")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    override fun onDestroy() {
        stopTunnel()
        super.onDestroy()
    }
}
