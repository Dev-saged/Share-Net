package com.devsaged.sharenet

import android.content.Intent
import android.os.Build
import android.webkit.JavascriptInterface
import android.webkit.WebView
import hev.sockstun.TProxyService
import org.json.JSONArray
import org.json.JSONObject

/// جسر بين واجهة الويب والمحرك الأصلي. يُستدعى من JavaScript باسم AndroidBridge.
class WebBridge(private val activity: MainActivity, private val web: WebView) {

    init {
        EngineState.listener = { map ->
            val js = "window.__onState && window.__onState(${toJson(map)});"
            web.post { web.evaluateJavascript(js, null) }
        }
    }

    @JavascriptInterface
    fun state(): String = toJson(EngineState.snapshot)

    @JavascriptInterface
    fun start(name: String, wifiPassword: String, connectPassword: String) {
        if (name.isNotEmpty()) EngineState.networkName = name
        if (wifiPassword.isNotEmpty()) EngineState.wifiPassword = wifiPassword
        if (connectPassword.isNotEmpty()) EngineState.connectPassword = connectPassword
        val i = Intent(activity, RelayService::class.java).setAction(RelayService.ACTION_START)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) activity.startForegroundService(i) else activity.startService(i)
    }

    @JavascriptInterface
    fun stop() {
        activity.startService(Intent(activity, RelayService::class.java).setAction(RelayService.ACTION_STOP))
    }

    @JavascriptInterface
    fun save(name: String, wifiPassword: String, connectPassword: String) {
        if (name.isNotEmpty()) EngineState.networkName = name
        if (wifiPassword.isNotEmpty()) EngineState.wifiPassword = wifiPassword
        if (connectPassword.isNotEmpty()) EngineState.connectPassword = connectPassword
    }

    @JavascriptInterface
    fun kick(ip: String, blocked: Boolean) = Policy.setBlocked(ip, blocked)

    @JavascriptInterface
    fun limit(ip: String, kbps: Int) = Policy.setLimit(ip, kbps)

    @JavascriptInterface
    fun recvStart(host: String, port: Int) {
        activity.prepareVpnThenStart(if (host.isEmpty()) "192.168.49.1" else host, if (port <= 0) 1080 else port)
    }

    @JavascriptInterface
    fun recvStop() {
        activity.startService(Intent(activity, TProxyService::class.java).setAction(TProxyService.ACTION_DISCONNECT))
    }

    @JavascriptInterface
    fun openWifiSettings() {
        try {
            activity.startActivity(Intent(android.provider.Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }

    private fun toJson(value: Any?): String = jsonValue(value).toString()

    private fun jsonValue(value: Any?): Any {
        return when (value) {
            null -> JSONObject.NULL
            is Map<*, *> -> JSONObject().apply {
                for ((k, v) in value) put(k.toString(), jsonValue(v))
            }
            is List<*> -> JSONArray().apply {
                for (v in value) put(jsonValue(v))
            }
            else -> value
        }
    }
}
