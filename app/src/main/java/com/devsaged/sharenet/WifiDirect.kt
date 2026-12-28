package com.devsaged.sharenet

import android.content.Context
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pGroup
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build

/// معلومات المجموعة الحالية.
data class GroupInfo(
    val ssid: String,
    val passphrase: String,
    val ownerAddress: String,
    val clientCount: Int,
    val clientNames: List<String>,
)

/// يدير مجموعة Wi‑Fi Direct للمرسل: ينشئها باسم/كلمة سر مخصّصين (API 29+) أو تلقائياً،
/// ويقرأ معلوماتها وقائمة أجهزتها.
class WifiDirect(context: Context) {
    private val manager = context.getSystemService(Context.WIFI_P2P_SERVICE) as WifiP2pManager
    private val channel = manager.initialize(context, context.mainLooper, null)

    fun createGroup(name: String, passphrase: String, onResult: (Boolean) -> Unit) {
        val netName = if (name.startsWith("DIRECT-")) name else "DIRECT-wl-$name"
        val listener = object : WifiP2pManager.ActionListener {
            override fun onSuccess() = onResult(true)
            override fun onFailure(reason: Int) = onResult(false)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val cfg = WifiP2pConfig.Builder()
                    .setNetworkName(netName)
                    .setPassphrase(passphrase)
                    .enablePersistentMode(false)
                    .build()
                manager.createGroup(channel, cfg, listener)
            } else {
                manager.createGroup(channel, listener)
            }
        } catch (_: Exception) {
            onResult(false)
        }
    }

    fun removeGroup(onResult: (Boolean) -> Unit) {
        try {
            manager.removeGroup(channel, object : WifiP2pManager.ActionListener {
                override fun onSuccess() = onResult(true)
                override fun onFailure(reason: Int) = onResult(false)
            })
        } catch (_: Exception) {
            onResult(false)
        }
    }

    fun requestInfo(onInfo: (GroupInfo?) -> Unit) {
        try {
            manager.requestGroupInfo(channel) { group: WifiP2pGroup? ->
                if (group == null) {
                    onInfo(null)
                    return@requestGroupInfo
                }
                val names = group.clientList?.map { it.deviceName ?: it.deviceAddress ?: "جهاز" } ?: emptyList()
                onInfo(
                    GroupInfo(
                        ssid = group.networkName ?: "",
                        passphrase = group.passphrase ?: "",
                        ownerAddress = "192.168.49.1",
                        clientCount = names.size,
                        clientNames = names,
                    ),
                )
            }
        } catch (_: Exception) {
            onInfo(null)
        }
    }
}
