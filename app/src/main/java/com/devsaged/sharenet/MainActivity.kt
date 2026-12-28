package com.devsaged.sharenet

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.webkit.WebView
import android.widget.FrameLayout
import hev.sockstun.TProxyService

/// نافذة التطبيق: WebView تحمّل الواجهة (assets/index.html) وتتصل بالمحرك عبر جسر JavaScript.
class MainActivity : Activity() {
    private lateinit var web: WebView
    private var pendingReceiver: Pair<String, Int>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
            textZoom = 100
        }
        web.addJavascriptInterface(WebBridge(this, web), "AndroidBridge")
        val root = FrameLayout(this)
        root.fitsSystemWindows = true
        root.addView(web)
        setContentView(root)
        web.loadUrl("file:///android_asset/index.html")
        requestRuntimePerms()
    }

    private fun requestRuntimePerms() {
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add("android.permission.NEARBY_WIFI_DEVICES")
            perms.add("android.permission.POST_NOTIFICATIONS")
        }
        perms.add("android.permission.ACCESS_FINE_LOCATION")
        val need = perms.filter { checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (need.isNotEmpty()) {
            try {
                requestPermissions(need.toTypedArray(), 42)
            } catch (_: Exception) {
            }
        }
    }

    /// يطلب إذن VPN إن لزم ثم يبدأ الاستقبال.
    fun prepareVpnThenStart(host: String, port: Int) {
        val i = VpnService.prepare(this)
        if (i != null) {
            pendingReceiver = host to port
            try {
                startActivityForResult(i, 77)
            } catch (_: Exception) {
            }
        } else {
            startReceiver(host, port)
        }
    }

    fun startReceiver(host: String, port: Int) {
        val i = Intent(this, TProxyService::class.java)
            .setAction(TProxyService.ACTION_CONNECT)
            .putExtra(TProxyService.EXTRA_HOST, host)
            .putExtra(TProxyService.EXTRA_PORT, port)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(i) else startService(i)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 77 && resultCode == Activity.RESULT_OK) {
            pendingReceiver?.let { startReceiver(it.first, it.second) }
        }
        pendingReceiver = null
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else super.onBackPressed()
    }
}
