package com.devsaged.sharenet

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/// سياسة مشتركة بين البروكسيات: حظر أجهزة (طرد) + حدّ سرعة + عدّاد استهلاك لكل IP عميل.
object Policy {
    private val blocked = ConcurrentHashMap.newKeySet<String>()
    private val limitKbps = ConcurrentHashMap<String, Int>()
    private val usedBytes = ConcurrentHashMap<String, AtomicLong>()

    fun setBlocked(ip: String, value: Boolean) {
        if (value) blocked.add(ip) else blocked.remove(ip)
    }

    fun isBlocked(ip: String?): Boolean = ip != null && blocked.contains(ip)

    fun setLimit(ip: String, kbps: Int) {
        if (kbps <= 0) limitKbps.remove(ip) else limitKbps[ip] = kbps
    }

    fun limitOf(ip: String?): Int = if (ip == null) 0 else (limitKbps[ip] ?: 0)

    fun addBytes(ip: String?, n: Long) {
        if (ip == null) return
        usedBytes.getOrPut(ip) { AtomicLong(0) }.addAndGet(n)
    }

    fun bytesOf(ip: String?): Long = if (ip == null) 0 else (usedBytes[ip]?.get() ?: 0)

    fun reset() {
        blocked.clear()
        limitKbps.clear()
        usedBytes.clear()
    }

    /// يضبط إيقاع النقل حسب حدّ السرعة (بايت/ث): ينام إن تجاوز المسموح في النافذة.
    class Throttle(private val ip: String?) {
        private var windowStart = System.currentTimeMillis()
        private var windowBytes = 0L

        fun onBytes(n: Int) {
            addBytes(ip, n.toLong())
            val kbps = limitOf(ip)
            if (kbps <= 0) return
            windowBytes += n
            val cap = kbps.toLong() * 1024
            val now = System.currentTimeMillis()
            val elapsed = now - windowStart
            if (elapsed >= 1000) {
                windowStart = now
                windowBytes = 0
                return
            }
            if (windowBytes >= cap) {
                try {
                    Thread.sleep(1000 - elapsed)
                } catch (_: InterruptedException) {
                }
                windowStart = System.currentTimeMillis()
                windowBytes = 0
            }
        }
    }
}
