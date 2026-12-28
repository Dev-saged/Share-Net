package com.devsaged.sharenet

import android.net.Network
import java.io.DataInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/// بروكسي SOCKS5 للمرسل (يمرّر تطبيقات مستقبل الأندرويد عبر نفق VPN). بلا مصادقة، أمر CONNECT فقط.
class SocksProxy(
    private val port: Int,
    private val upstream: () -> Network?,
) {
    @Volatile private var server: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool()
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
                    val c = s.accept()
                    pool.execute { handle(c) }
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
            val cin = DataInputStream(client.getInputStream())
            val out = client.getOutputStream()
            // greeting
            val ver = cin.read()
            if (ver != 0x05) return
            val nMethods = cin.read()
            if (nMethods <= 0) return
            cin.skipBytes(nMethods)
            out.write(byteArrayOf(0x05, 0x00)) // no auth
            out.flush()
            // request
            if (cin.read() != 0x05) return
            val cmd = cin.read()
            cin.read() // rsv
            val atyp = cin.read()
            val host: String = when (atyp) {
                0x01 -> {
                    val a = ByteArray(4); cin.readFully(a); InetAddress.getByAddress(a).hostAddress ?: ""
                }
                0x03 -> {
                    val len = cin.read(); val d = ByteArray(len); cin.readFully(d); String(d)
                }
                0x04 -> {
                    val a = ByteArray(16); cin.readFully(a); InetAddress.getByAddress(a).hostAddress ?: ""
                }
                else -> return
            }
            val p = (cin.read() shl 8) or cin.read()
            if (cmd != 0x01) {
                reply(out, 0x07); return
            }
            if (blocked(host)) {
                refused.incrementAndGet(); reply(out, 0x02); return
            }
            val up = openUpstream(host, p)
            if (up == null) {
                refused.incrementAndGet(); reply(out, 0x05); return
            }
            reply(out, 0x00)
            pipe(client, up)
        } catch (_: Exception) {
        } finally {
            try {
                client.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun reply(out: OutputStream, status: Int) {
        out.write(byteArrayOf(0x05, status.toByte(), 0x00, 0x01, 0, 0, 0, 0, 0, 0))
        out.flush()
    }

    private fun openUpstream(host: String, port: Int): Socket? {
        return try {
            val sock = Socket()
            upstream()?.bindSocket(sock)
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
                copy(a.getInputStream(), b.getOutputStream(), null)
            } catch (_: Exception) {
            } finally {
                closeQuiet(a); closeQuiet(b)
            }
        }
        t.isDaemon = true
        t.start()
        try {
            copy(b.getInputStream(), a.getOutputStream(), Policy.Throttle(clientIp))
        } catch (_: Exception) {
        } finally {
            closeQuiet(a); closeQuiet(b)
        }
    }

    private fun copy(input: InputStream, output: OutputStream, throttle: Policy.Throttle?) {
        val buf = ByteArray(16384)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            output.write(buf, 0, n)
            output.flush()
            throttle?.onBytes(n)
        }
    }

    private fun blocked(host: String): Boolean {
        val h = host.lowercase()
        if (h == "localhost") return true
        val a = h.split(".")
        if (a.size == 4 && a.all { it.toIntOrNull() != null }) {
            val o = a.map { it.toInt() }
            if (o[0] == 10 || o[0] == 127 || o[0] == 0) return true
            if (o[0] == 172 && o[1] in 16..31) return true
            if (o[0] == 192 && o[1] == 168) return true
            if (o[0] == 169 && o[1] == 254) return true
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
