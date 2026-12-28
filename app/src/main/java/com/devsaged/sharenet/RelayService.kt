package com.devsaged.sharenet

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager

/// حامل الحالة بين المحرك وقناة Dart (بلا تبعية على Flutter).
object EngineState {
    @Volatile var listener: ((Map<String, Any?>) -> Unit)? = null
    @Volatile var snapshot: Map<String, Any?> = mapOf("run" to "stopped")

    // إعدادات المرسل (من Dart).
    @Volatile var networkName: String = "كرت"
    @Volatile var wifiPassword: String = "74291835"
    @Volatile var connectPassword: String = "12345678"

    fun push(map: Map<String, Any?>) {
        snapshot = map
        listener?.invoke(map)
    }
}

/// خدمة أمامية تدير Wi‑Fi Direct + HttpProxy + SocksProxy + PacServer للمرسل،
/// وتختار شبكة إنترنت الهاتف للتمرير، وتبثّ الحالة كل ثانية.
class RelayService : Service() {
    companion object {
        const val ACTION_START = "sharenet.START"
        const val ACTION_STOP = "sharenet.STOP"
        const val HTTP_PORT = 8080
        const val SOCKS_PORT = 1080
        const val PAC_PORT = 8083
        private const val CHANNEL_ID = "sharenet_relay"
        private const val NOTIF_ID = 4121
    }

    private lateinit var wifi: WifiDirect
    private var http: HttpProxy? = null
    private var socks: SocksProxy? = null
    private var pac: PacServer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var running = false
    private var lastDown = 0L
    private var lastUp = 0L
    private var lastTick = 0L
    @Volatile private var net: Network? = null
    private var netCb: ConnectivityManager.NetworkCallback? = null
    private var lastGroupTry = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wifi = WifiDirect(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSharing()
                stopSelf()
                return START_NOT_STICKY
            }
            else -> startSharing()
        }
        return START_STICKY
    }

    private fun upstream(): Network? {
        net?.let { return it }
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        for (n in cm.allNetworks) {
            val caps = cm.getNetworkCapabilities(n) ?: continue
            if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))
            ) {
                return n
            }
        }
        return null
    }

    private fun registerNet() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(n: Network) {
                val caps = cm.getNetworkCapabilities(n) ?: return
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                ) {
                    net = n
                }
            }

            override fun onLost(n: Network) {
                if (net == n) net = null
            }
        }
        netCb = cb
        try {
            cm.registerNetworkCallback(req, cb)
        } catch (_: Exception) {
        }
    }

    private fun unregisterNet() {
        val cb = netCb ?: return
        try {
            (getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).unregisterNetworkCallback(cb)
        } catch (_: Exception) {
        }
        netCb = null
    }

    private fun startSharing() {
        if (running) return
        running = true
        startForegroundSafe()
        acquireWake()
        registerNet()
        http = HttpProxy(HTTP_PORT) { upstream() }.also { it.start() }
        socks = SocksProxy(SOCKS_PORT) { upstream() }.also { it.start() }
        pac = PacServer(PAC_PORT, "192.168.49.1", HTTP_PORT).also { it.start() }
        wifi.createGroup(EngineState.networkName, EngineState.wifiPassword) { }
        lastTick = System.currentTimeMillis()
        handler.post(ticker)
    }

    private fun stopSharing() {
        running = false
        handler.removeCallbacks(ticker)
        http?.stop(); http = null
        socks?.stop(); socks = null
        pac?.stop(); pac = null
        try {
            wifi.removeGroup { }
        } catch (_: Exception) {
        }
        unregisterNet()
        net = null
        releaseWake()
        EngineState.push(mapOf("run" to "stopped"))
        stopForegroundCompat()
    }

    private val ticker = object : Runnable {
        override fun run() {
            if (!running) return
            wifi.requestInfo { info ->
                val now = System.currentTimeMillis()
                val dt = (now - lastTick).coerceAtLeast(1)
                val down = http?.bytesDown?.get() ?: 0
                val up = http?.bytesUp?.get() ?: 0
                val downBps = ((down - lastDown) * 1000 / dt).coerceAtLeast(0)
                val upBps = ((up - lastUp) * 1000 / dt).coerceAtLeast(0)
                lastDown = down; lastUp = up; lastTick = now
                // إعادة إنشاء المجموعة إن سقطت أثناء التشغيل (كل 8 ثوانٍ كحد).
                if (running && info == null && now - lastGroupTry > 8000) {
                    lastGroupTry = now
                    wifi.createGroup(EngineState.networkName, EngineState.wifiPassword) { }
                }
                val devices = (info?.clientNames ?: emptyList()).mapIndexed { i, name ->
                    val ip = "192.168.49.${i + 2}"
                    mapOf(
                        "name" to name,
                        "ip" to ip,
                        "usedBytes" to Policy.bytesOf(ip),
                        "blocked" to Policy.isBlocked(ip),
                        "limitKbps" to Policy.limitOf(ip),
                    )
                }
                EngineState.push(
                    mapOf(
                        "run" to if (running) "running" else "stopped",
                        "mode" to "sender",
                        "ssid" to (info?.ssid?.ifEmpty { "DIRECT-wl-${EngineState.networkName}" } ?: "DIRECT-wl-${EngineState.networkName}"),
                        "wifiPassword" to (info?.passphrase?.ifEmpty { EngineState.wifiPassword } ?: EngineState.wifiPassword),
                        "connectPassword" to EngineState.connectPassword,
                        "ip" to "192.168.49.1",
                        "httpPort" to HTTP_PORT,
                        "socksPort" to SOCKS_PORT,
                        "pacPort" to PAC_PORT,
                        "downBps" to downBps,
                        "upBps" to upBps,
                        "devices" to devices,
                        "batteryOk" to batteryOk(),
                    ),
                )
            }
            handler.postDelayed(this, 1000)
        }
    }

    private fun batteryOk(): Boolean {
        return try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            pm.isIgnoringBatteryOptimizations(packageName)
        } catch (_: Exception) {
            true
        }
    }

    private fun acquireWake() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "sharenet:relay").also { it.acquire() }
        } catch (_: Exception) {
        }
    }

    private fun releaseWake() {
        try {
            wakeLock?.let { if (it.isHeld) it.release() }
        } catch (_: Exception) {
        }
        wakeLock = null
    }

    private fun startForegroundSafe() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, "مشاركة الإنترنت", NotificationManager.IMPORTANCE_LOW)
            nm.createNotificationChannel(ch)
        }
        val notif: Notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("كرت نت")
            .setContentText("المشاركة شغّالة")
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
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
        stopSharing()
        super.onDestroy()
    }
}
