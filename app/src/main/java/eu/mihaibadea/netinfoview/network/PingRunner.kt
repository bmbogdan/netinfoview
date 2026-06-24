package eu.mihaibadea.netinfoview.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.isActive
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale

/**
 * Runs a simple ping against a host using the system ping binary.
 */
object PingRunner {
    data class Stats(
        val transmitted: Int?,
        val received: Int?,
        val lossPercent: Float?,
        val minMs: Float?,
        val avgMs: Float?,
        val maxMs: Float?,
        val resolvedIp: String?
    )

    data class Result(
        val success: Boolean,
        val output: String,
        val stats: Stats
    )

    suspend fun ping(host: String, count: Int = 4, deadlineSec: Int = 6): Result = withContext(Dispatchers.IO) {
        val safeHost = host.trim()
        val builder = ProcessBuilder("/system/bin/ping", "-c", count.toString(), "-w", deadlineSec.toString(), safeHost)
        builder.redirectErrorStream(true)
        var process: Process? = null
        try {
            process = builder.start()
        } catch (t: Throwable) {
            return@withContext Result(
                success = false,
                output = t.message ?: t.toString(),
                stats = Stats(null, null, null, null, null, null, null)
            )
        }
        try {
            val output = StringBuilder()
            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    output.appendLine(line)
                    if (!isActive) break
                }
            }
            val exit = try { process.waitFor() } catch (_: InterruptedException) { -1 }
            val outStr = output.toString()
            val stats = parseStats(outStr)
            return@withContext Result(success = (exit == 0) || (stats.received ?: 0) > 0, output = outStr, stats = stats)
        } finally {
            if (process != null && process.isAlive) {
                try { process.destroyForcibly() } catch (_: Throwable) {}
            }
        }
    }

    private fun parseStats(out: String): Stats {
        var transmitted: Int? = null
        var received: Int? = null
        var lossPercent: Float? = null
        var minMs: Float? = null
        var avgMs: Float? = null
        var maxMs: Float? = null
        var resolvedIp: String? = null

        val lines = out.lines()
        if (lines.isNotEmpty()) {
            // Example: PING google.com (142.250.186.78) 56(84) bytes of data.
            val first = lines.first()
            val idx1 = first.indexOf('(')
            val idx2 = first.indexOf(')')
            if (idx1 >= 0 && idx2 > idx1) {
                resolvedIp = first.substring(idx1 + 1, idx2).trim()
            }
        }

        for (line in lines) {
            val lower = line.lowercase(Locale.ROOT)
            // transmitted/received: "4 packets transmitted, 4 received, 0% packet loss"
            if ("packets transmitted" in lower && ("received" in lower || "received," in lower)) {
                val nums = Regex("(\\d+)").findAll(lower).map { it.value.toInt() }.toList()
                if (nums.size >= 2) {
                    transmitted = nums[0]
                    received = nums[1]
                }
                val lossMatch = Regex("(\\d+(?:\\.\\d+)?)%\\s*packet loss").find(lower)
                if (lossMatch != null) {
                    lossPercent = lossMatch.groupValues[1].toFloatOrNull()
                }
            }
            // rtt or round-trip summary: "rtt min/avg/max/mdev = 12.345/23.456/34.567/1.234 ms"
            if (lower.contains("rtt ") || lower.contains("round-trip")) {
                // Capture "min/avg/max" trio
                val numbers = Regex("(\\d+(?:\\.\\d+)?)").findAll(lower).map { it.value.toFloat() }.toList()
                if (numbers.size >= 3) {
                    minMs = numbers[0]
                    avgMs = numbers[1]
                    maxMs = numbers[2]
                }
            }
        }
        return Stats(transmitted, received, lossPercent, minMs, avgMs, maxMs, resolvedIp)
    }
}
