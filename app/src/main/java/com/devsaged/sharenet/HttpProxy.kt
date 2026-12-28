package com.devsaged.sharenet

import android.net.Network
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/// بروكسي HTTP للمرسل: يدعم CONNECT (أنفاق HTTPS) وطلبات HTTP بعنوان مطلق.
/// يمرّر عبر [upstream] (شبكة إنترنت الهاتف) لا عبر رابط Wi‑Fi Direct. يحجب الشبكة المحلية.
class HttpProxy(
    private val port: Int,
    private val upstream: () -> Network?,
) {
    @Volatile private var server: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool()
    val bytesUp = AtomicLong(0)
    val bytesDown = AtomicLong(0)
    val connections = AtomicLong(0)
    val refused = AtomicLong(0)

    fun start() {
        if (server != null) return
        val s = ServerSocket()
        s.reuseAddress = true
        s.bind(InetSocketAddress(InetAddress.getByName("0.0.0.0"), port))
        server = s
        pool.execute {
            while (!s.isClosed) {
                try {
                    val client = s.accept()
                    pool.execute { handle(client) }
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

    private fun handle(client: Socket) {
        connections.incrementAndGet()
        try {
            client.soTimeout = 30000
            val clientIp = client.inetAddress?.hostAddress
            if (Policy.isBlocked(clientIp)) {
                refused.incrementAndGet()
                return
            }
            val cin = client.getInputStream()
            val line = readLine(cin) ?: return
            val parts = line.split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val target = parts[1]
            if (method.equals("CONNECT", true)) {
                connectTunnel(client, cin, target)
            } else {
                forwardAbsolute(client, cin, method, target, line)
            }
        } catch (_: Exception) {
        } finally {
            try {
                client.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun connectTunnel(client: Socket, cin: InputStream, target: String) {
        val (host, port) = splitHostPort(target, 443)
        if (blocked(host)) {
            refused.incrementAndGet()
            client.getOutputStream().write("HTTP/1.1 403 Forbidden\r\nConnection: close\r\n\r\n".toByteArray())
            return
        }
        // استنزاف بقية ترويسات CONNECT
        drainHeaders(cin)
        val up = openUpstream(host, port) ?: run {
            refused.incrementAndGet()
            client.getOutputStream().write("HTTP/1.1 502 Bad Gateway\r\nConnection: close\r\n\r\n".toByteArray())
            return
        }
        client.getOutputStream().write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray())
        client.getOutputStream().flush()
        pipe(client, up)
    }

    private fun forwardAbsolute(client: Socket, cin: InputStream, method: String, target: String, firstLine: String) {
        if (!target.startsWith("http://", true)) {
            client.getOutputStream().write("HTTP/1.1 400 Bad Request\r\nConnection: close\r\n\r\n".toByteArray())
            return
        }
        val rest = target.substring("http://".length)
        val slash = rest.indexOf('/')
        val hostPort = if (slash >= 0) rest.substring(0, slash) else rest
        val path = if (slash >= 0) rest.substring(slash) else "/"
        val (host, port) = splitHostPort(hostPort, 80)
        if (blocked(host)) {
            refused.incrementAndGet()
            client.getOutputStream().write("HTTP/1.1 403 Forbidden\r\nConnection: close\r\n\r\n".toByteArray())
            return
        }
        val up = openUpstream(host, port) ?: run {
            refused.incrementAndGet()
            client.getOutputStream().write("HTTP/1.1 502 Bad Gateway\r\nConnection: close\r\n\r\n".toByteArray())
            return
        }
        val headers = StringBuilder()
        var l = readLine(cin)
        while (l != null && l.isNotEmpty()) {
            if (!l.startsWith("Proxy-Connection", true)) headers.append(l).append("\r\n")
            l = readLine(cin)
        }
        val req = StringBuilder()
            .append(method).append(' ').append(path).append(" HTTP/1.1\r\n")
            .append(headers)
            .append("Connection: close\r\n\r\n")
        up.getOutputStream().write(req.toString().toByteArray())
        up.getOutputStream().flush()
        pipe(client, up)
    }

    private fun openUpstream(host: String, port: Int): Socket? {
        return try {
            val net = upstream()
            val sock = Socket()
            net?.bindSocket(sock)
            sock.connect(InetSocketAddress(host, port), 15000)
            sock.soTimeout = 30000
            sock
        } catch (_: Exception) {
            null
        }
    }

    private fun pipe(a: Socket, b: Socket) {
        val clientIp = a.inetAddress?.hostAddress
        val t = Thread {
            try {
                copy(a.getInputStream(), b.getOutputStream(), bytesUp, null)
            } catch (_: Exception) {
            } finally {
                closeQuiet(a); closeQuiet(b)
            }
        }
        t.isDaemon = true
        t.start()
        try {
            copy(b.getInputStream(), a.getOutputStream(), bytesDown, Policy.Throttle(clientIp))
        } catch (_: Exception) {
        } finally {
            closeQuiet(a); closeQuiet(b)
        }
    }

    private fun copy(input: InputStream, output: OutputStream, counter: AtomicLong, throttle: Policy.Throttle?) {
        val buf = ByteArray(16384)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            output.write(buf, 0, n)
            output.flush()
            counter.addAndGet(n.toLong())
            throttle?.onBytes(n)
        }
    }

    private fun drainHeaders(cin: InputStream) {
        var l = readLine(cin)
        while (l != null && l.isNotEmpty()) l = readLine(cin)
    }

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        var prev = -1
        while (true) {
            val c = input.read()
            if (c < 0) return if (sb.isEmpty()) null else sb.toString()
            if (c == '\n'.code) {
                if (prev == '\r'.code && sb.isNotEmpty()) sb.setLength(sb.length - 1)
                return sb.toString()
            }
            sb.append(c.toChar())
            prev = c
        }
    }

    private fun splitHostPort(s: String, def: Int): Pair<String, Int> {
        val i = s.lastIndexOf(':')
        return if (i > 0 && i < s.length - 1 && s.indexOf(']') < i) {
            Pair(s.substring(0, i).removeSurrounding("[", "]"), s.substring(i + 1).toIntOrNull() ?: def)
        } else {
            Pair(s.removeSurrounding("[", "]"), def)
        }
    }

    /// حجب الوصول للشبكة المحلية والعناوين الخاصة (يمرّ للإنترنت فقط).
    private fun blocked(host: String): Boolean {
        val h = host.lowercase()
        if (h == "localhost") return true
        val a = h.split(".")
        if (a.size == 4 && a.all { it.toIntOrNull() != null }) {
            val o = a.map { it.toInt() }
            if (o[0] == 10) return true
            if (o[0] == 127) return true
            if (o[0] == 172 && o[1] in 16..31) return true
            if (o[0] == 192 && o[1] == 168) return true
            if (o[0] == 169 && o[1] == 254) return true
            if (o[0] == 0) return true
        }
        if (h.contains(":")) {
            if (h.startsWith("fc") || h.startsWith("fd") || h.startsWith("fe80") || h == "::1") return true
        }
        return false
    }

    private fun closeQuiet(s: Socket) {
        try {
            s.close()
        } catch (_: Exception) {
        }
    }
}
