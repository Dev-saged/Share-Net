package {{PACKAGE}}

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Handler
import android.os.Looper
import hev.sockstun.TProxyService
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodChannel

/// جسر المحرك ↔ Dart. method: sharenet/engine ، أحداث الحالة: sharenet/events.
object EngineChannel {
    private const val METHOD = "sharenet/engine"
    private const val EVENTS = "sharenet/events"
    private val main = Handler(Looper.getMainLooper())

    fun register(context: Context, messenger: BinaryMessenger) {
        val app = context.applicationContext

        MethodChannel(messenger, METHOD).setMethodCallHandler { call, result ->
            when (call.method) {
                "start" -> {
                    EngineState.networkName = call.argument<String>("name") ?: EngineState.networkName
                    EngineState.wifiPassword = call.argument<String>("wifiPassword") ?: EngineState.wifiPassword
                    EngineState.connectPassword = call.argument<String>("connectPassword") ?: EngineState.connectPassword
                    val i = Intent(app, RelayService::class.java).setAction(RelayService.ACTION_START)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) app.startForegroundService(i) else app.startService(i)
                    result.success(true)
                }
                "stop" -> {
                    val i = Intent(app, RelayService::class.java).setAction(RelayService.ACTION_STOP)
                    app.startService(i)
                    result.success(true)
                }
                "setConfig" -> {
                    call.argument<String>("name")?.let { EngineState.networkName = it }
                    call.argument<String>("wifiPassword")?.let { EngineState.wifiPassword = it }
                    call.argument<String>("connectPassword")?.let { EngineState.connectPassword = it }
                    result.success(true)
                }
                "kick" -> {
                    val ip = call.argument<String>("ip")
                    if (ip != null) Policy.setBlocked(ip, call.argument<Boolean>("blocked") ?: true)
                    result.success(true)
                }
                "limit" -> {
                    val ip = call.argument<String>("ip")
                    if (ip != null) Policy.setLimit(ip, call.argument<Int>("kbps") ?: 0)
                    result.success(true)
                }
                "startReceiver" -> {
                    val prep = VpnService.prepare(app)
                    if (prep != null) {
                        try {
                            prep.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            (context as? Activity ?: app).startActivity(prep)
                        } catch (_: Exception) {
                        }
                        result.success("need_permission")
                    } else {
                        val i = Intent(app, TProxyService::class.java)
                            .setAction(TProxyService.ACTION_CONNECT)
                            .putExtra(TProxyService.EXTRA_HOST, call.argument<String>("host") ?: "192.168.49.1")
                            .putExtra(TProxyService.EXTRA_PORT, call.argument<Int>("port") ?: 1080)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) app.startForegroundService(i) else app.startService(i)
                        result.success(true)
                    }
                }
                "stopReceiver" -> {
                    app.startService(Intent(app, TProxyService::class.java).setAction(TProxyService.ACTION_DISCONNECT))
                    result.success(true)
                }
                "getState" -> result.success(EngineState.snapshot)
                else -> result.notImplemented()
            }
        }

        EventChannel(messenger, EVENTS).setStreamHandler(object : EventChannel.StreamHandler {
            override fun onListen(arguments: Any?, events: EventChannel.EventSink?) {
                EngineState.listener = { map -> main.post { events?.success(map) } }
                main.post { events?.success(EngineState.snapshot) }
            }

            override fun onCancel(arguments: Any?) {
                EngineState.listener = null
            }
        })
    }
}
