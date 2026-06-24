package eu.mihaibadea.netinfoview.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.isActive
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import kotlin.math.max

object TracerouteRunner {
    data class Hop(
        val hop: Int,
        val address: String?,
        val rttMs: Long?,
        val reached: Boolean
    )

    data class Result(
        val host: String,
        val hops: List<Hop>,
        val success: Boolean
    )

    suspend fun trace(host: String, maxHops: Int = 30, timeoutSec: Int = 2): Result = withContext(Dispatchers.IO) {
        val safeHost = host.trim().trim('.')
        val v6 = isLikelyIPv6(safeHost)
        val binaryCandidates = if (v6) listOf("/system/bin/ping6", "/system/bin/ping") else listOf("/system/bin/ping")
        val hops = mutableListOf<Hop>()
        var reached = false

        // Resolve once to check if reachable; non-fatal if it fails
        val destAddrs = try { InetAddress.getAllByName(safeHost).mapNotNull { it.hostAddress } } catch (_: Throwable) { emptyList() }

        for (ttl in 1..maxHops) {
            if (!isActive) break
            var output = ""
            var hopAddr: String? = null
            var hopRtt: Long? = null
            var hopReached = false

            val started = System.nanoTime()
            var process: Process? = null
            try {
                // Try candidates until one runs
                var startedOk = false
                for (bin in binaryCandidates) {
                    try {
                        val pb = ProcessBuilder(bin, "-c", "1", "-t", ttl.toString(), "-w", timeoutSec.toString(), safeHost)
                        pb.redirectErrorStream(true)
                        process = pb.start()
                        startedOk = true
                        break
                    } catch (_: Throwable) {
                        // try next
                    }
                }
                if (!startedOk) {
                    // Cannot run ping at all
                    hops += Hop(ttl, null, null, reached = false)
                    break
                }
                val sb = StringBuilder()
                BufferedReader(InputStreamReader(process!!.inputStream)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        sb.appendLine(line)
                    }
                }
                val exit = try { process!!.waitFor() } catch (_: InterruptedException) { -1 }
                output = sb.toString()
                hopRtt = max(1, (System.nanoTime() - started) / 1_000_000)

                // Parse destination reached
                // Examples: "bytes from 8.8.8.8: ... time=xx ms" or "from 8.8.8.8: icmp_seq=1 ..."
                val lower = output.lowercase()
                val fromMatch = Regex("from\\s+([a-z0-9:._-]+)").find(lower)
                if (fromMatch != null) {
                    hopAddr = fromMatch.groupValues[1]
                }
                val timeMatch = Regex("time[=<]\\s*([0-9.]+)\\s*ms").find(lower)
                if (timeMatch != null) {
                    hopRtt = timeMatch.groupValues[1].toDouble().toLong()
                }
                // If output contains destination address and exit==0, consider reached
                val reachedNow = (exit == 0) && (hopAddr != null) && (destAddrs.isEmpty() || destAddrs.any { hopAddr!!.contains(it) })
                hopReached = reachedNow
                if (hopAddr == null && destAddrs.isNotEmpty() && reachedNow) hopAddr = destAddrs.first()
            } catch (_: Throwable) {
                // ignore, will record as unknown hop
            } finally {
                if (process != null && process!!.isAlive) try { process!!.destroyForcibly() } catch (_: Throwable) {}
            }

            hops += Hop(ttl, hopAddr, hopRtt, hopReached)
            if (hopReached) { reached = true; break }
        }

        return@withContext Result(safeHost, hops, reached)
    }

    private fun isLikelyIPv6(host: String): Boolean = host.contains(":")
}
