package eu.mihaibadea.netinfoview.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets

object DNSDiagnostics {
    data class DNSResult(
        val success: Boolean,
        val durationMs: Long,
        val answers: List<String>,
        val error: String? = null,
        val server: String? = null
    )

    fun currentDnsServers(context: Context): List<String> {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val lp: LinkProperties? = cm.getLinkProperties(cm.activeNetwork)
        return lp?.dnsServers?.mapNotNull { it?.hostAddress?.substringBefore('%') } ?: emptyList()
    }

    suspend fun systemLookup(host: String, timeoutMs: Int = 3000): DNSResult = withContext(Dispatchers.IO) {
        val start = System.nanoTime()
        return@withContext try {
            // honor timeout by resolving on a background thread; InetAddress lacks per-call timeout so best effort only
            val addrs = InetAddress.getAllByName(host)
            val elapsed = (System.nanoTime() - start) / 1_000_000
            DNSResult(true, elapsed, addrs.map { it.hostAddress ?: it.hostName })
        } catch (t: Throwable) {
            val elapsed = (System.nanoTime() - start) / 1_000_000
            DNSResult(false, elapsed, emptyList(), error = t.message ?: t.toString())
        }
    }

    suspend fun customLookup(host: String, server: String, timeoutMs: Int = 2000, includeAAAA: Boolean = true): DNSResult = withContext(Dispatchers.IO) {
        val answers = mutableListOf<String>()
        var err: String? = null
        val start = System.nanoTime()
        try {
            val srvAddr = InetAddress.getByName(server)
            // Query A
            answers += queryOnce(host, srvAddr, 1, timeoutMs)
            if (includeAAAA) {
                answers += queryOnce(host, srvAddr, 28, timeoutMs)
            }
        } catch (t: Throwable) {
            err = t.message ?: t.toString()
        }
        val elapsed = (System.nanoTime() - start) / 1_000_000
        val filtered = answers.filter { it.isNotBlank() }
        return@withContext DNSResult(success = filtered.isNotEmpty() && err == null, durationMs = elapsed, answers = filtered.distinct(), error = err, server = server)
    }

    private fun queryOnce(host: String, server: InetAddress, rrType: Int, timeoutMs: Int): List<String> {
        val socket = DatagramSocket(null)
        socket.soTimeout = timeoutMs
        socket.reuseAddress = false
        socket.bind(InetSocketAddress(0))
        try {
            val query = buildQuery(host, rrType)
            val packet = DatagramPacket(query, query.size, server, 53)
            val sendTime = System.nanoTime()
            socket.send(packet)
            val buf = ByteArray(1500)
            val resp = DatagramPacket(buf, buf.size)
            socket.receive(resp)
            val rttMs = (System.nanoTime() - sendTime) / 1_000_000
            return parseAnswers(buf.copyOf(resp.length))
        } finally {
            try { socket.close() } catch (_: Throwable) {}
        }
    }

    // Build a minimal DNS query for QNAME host, QTYPE rrType, IN class
    private fun buildQuery(host: String, rrType: Int): ByteArray {
        val id = (0..0xFFFF).random()
        val labels = host.trim('.').split('.')
        val qnameBytes = labels.fold(ByteArray(0)) { acc, label ->
            val lb = label.toByteArray(StandardCharsets.UTF_8)
            acc + byteArrayOf(lb.size.toByte()) + lb
        } + byteArrayOf(0x00)
        val header = ByteBuffer.allocate(12)
            .putShort(id.toShort())            // ID
            .putShort(0x0100.toShort())       // Flags: RD=1
            .putShort(1)                       // QDCOUNT
            .putShort(0)                       // ANCOUNT
            .putShort(0)                       // NSCOUNT
            .putShort(0)                       // ARCOUNT
            .array()
        val question = ByteBuffer.allocate(qnameBytes.size + 4)
            .put(qnameBytes)
            .putShort(rrType.toShort())        // QTYPE
            .putShort(1)                       // QCLASS=IN
            .array()
        return header + question
    }

    // Very small parser to extract A and AAAA answers from the response
    private fun parseAnswers(msg: ByteArray): List<String> {
        if (msg.size < 12) return emptyList()
        val buf = ByteBuffer.wrap(msg)
        buf.short // id
        buf.short // flags
        val qd = buf.short.toInt() and 0xFFFF
        val an = buf.short.toInt() and 0xFFFF
        val ns = buf.short.toInt() and 0xFFFF
        val ar = buf.short.toInt() and 0xFFFF
        // skip questions
        repeat(qd) { skipName(buf, msg); buf.position(buf.position() + 4) }
        val out = mutableListOf<String>()
        repeat(an) {
            skipName(buf, msg)
            val type = buf.short.toInt() and 0xFFFF
            buf.short // class
            buf.int   // ttl
            val rdLen = buf.short.toInt() and 0xFFFF
            if (type == 1 && rdLen == 4) { // A
                val a = ByteArray(4)
                buf.get(a)
                out += a.joinToString(".") { (it.toInt() and 0xFF).toString() }
            } else if (type == 28 && rdLen == 16) { // AAAA
                val aaaa = ByteArray(16)
                buf.get(aaaa)
                out += formatIpv6(aaaa)
            } else {
                buf.position(buf.position() + rdLen)
            }
        }
        return out
    }

    private fun formatIpv6(bytes: ByteArray): String {
        val bb = ByteBuffer.wrap(bytes)
        val parts = IntArray(8) { bb.short.toInt() and 0xFFFF }
        val hex = parts.joinToString(":") { it.toString(16) }
        // not compressing zeros for simplicity
        return hex
    }

    private fun skipName(buf: ByteBuffer, msg: ByteArray) {
        var jumped = false
        var pos = buf.position()
        var len = msg[pos].toInt() and 0xFF
        while (len != 0) {
            if (len and 0xC0 == 0xC0) { // pointer
                if (!jumped) {
                    buf.position(pos + 2)
                    jumped = true
                } else {
                    pos += 2
                }
                // pointer ends name
                return
            } else {
                pos += 1 + len
            }
            len = msg[pos].toInt() and 0xFF
        }
        // move past the zero length label
        if (!jumped) buf.position(pos + 1) else Unit
    }
}
