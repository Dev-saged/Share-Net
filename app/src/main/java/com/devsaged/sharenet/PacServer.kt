package com.devsaged.sharenet

import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors

/// خادم محلي صغير: يقدّم proxy.pac وصفحة بوابة للآيفون/الكمبيوتر على عنوان المرسل.
class PacServer(
    private val port: Int,
    private val proxyHost: String,
    private val httpPort: Int,
) {
    @Volatile private var server: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool()

    private fun pac(): String =
        "function FindProxyForURL(url, host) {\n" +
            "  if (isPlainHostName(host) || shExpMatch(host, '192.168.*') || shExpMatch(host, '10.*') || host == '$proxyHost') return 'DIRECT';\n" +
            "  return 'PROXY $proxyHost:$httpPort';\n" +
            "}\n"

    private fun portal(): String =
        "<!doctype html><html lang=ar dir=rtl><meta charset=utf-8>" +
            "<meta name=viewport content='width=device-width,initial-scale=1'>" +
            "<title>كرت نت</title>" +
            "<style>body{font-family:system-ui;background:#15171C;color:#EFEBE2;margin:0;padding:24px;line-height:1.7}" +
            "h1{color:#EEBC4A}code{background:#1B1E24;padding:2px 8px;border-radius:6px;direction:ltr;display:inline-block}" +
            ".c{background:#1B1E24;border:1px solid #2D313A;border-radius:14px;padding:16px;margin:12px 0}</style>" +
            "<h1>كرت نت</h1><p>مشاركة الإنترنت لجهازك.</p>" +
            "<div class=c><b>آيفون/آيباد:</b><p>Settings ← Wi‑Fi ← (i) ← Configure Proxy ← Automatic، والصق:</p>" +
            "<code>http://$proxyHost:$port/proxy.pac</code></div>" +
            "<div class=c><b>يدوي (أي جهاز):</b><p>الخادم <code>$proxyHost</code> المنفذ <code>$httpPort</code></p></div>"

    fun start() {
        if (server != null) return
        val s = ServerSocket()
        s.reuseAddress = true
        s.bind(InetSocketAddress(InetAddress.getByName("0.0.0.0"), port))
        server = s
        pool.execute {
            while (!s.isClosed) {
                try {
                    val c = s.accept()
                    pool.execute { serve(c) }
                } catch (_: Exception) {
                    break
                }
            }
        }
    }

    fun stop() {
        try {
            server?.close()
        } catch (_: Exception) {
        }
        server = null
        pool.shutdownNow()
    }

    private fun serve(c: Socket) {
        try {
            val path = requestPath(c.getInputStream())
            val isPac = path.contains("proxy.pac")
            val body = if (isPac) pac() else portal()
            val type = if (isPac) "application/x-ns-proxy-autoconfig" else "text/html; charset=utf-8"
            val bytes = body.toByteArray()
            val head = "HTTP/1.1 200 OK\r\nContent-Type: $type\r\nContent-Length: ${bytes.size}\r\n" +
                "Connection: close\r\nCache-Control: no-store\r\n\r\n"
            val out = c.getOutputStream()
            out.write(head.toByteArray())
            out.write(bytes)
            out.flush()
        } catch (_: Exception) {
        } finally {
            try {
                c.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun requestPath(input: InputStream): String {
        val sb = StringBuilder()
        var prev = -1
        while (true) {
            val ch = input.read()
            if (ch < 0 || ch == '\n'.code) break
            if (ch != '\r'.code) sb.append(ch.toChar())
            prev = ch
        }
        val parts = sb.toString().split(" ")
        return if (parts.size >= 2) parts[1] else "/"
    }
}
