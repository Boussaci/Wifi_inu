package com.boussaci.appwifi

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs

data class QualityResult(
    val pingMs: Double?,
    val jitterMs: Double?,
    val lossPct: Double,
    val avgMbps: Double?,
    val report: String
)

/**
 * Test de qualité réseau pour les jeux, la vidéo et le streaming.
 * - Jeux : latence, gigue et perte de paquets.
 * - Vidéo : débit nécessaire pour SD, HD et 4K.
 * - Streaming : stabilité du débit sur plusieurs téléchargements.
 */
object NetworkQualityTest {

    private const val PING_URL = "https://www.google.com/generate_204"
    private const val PING_SAMPLES = 20

    /** Retourne null si le test est arrêté avant la fin. */
    fun run(context: Context, shouldStop: () -> Boolean, onProgress: (String) -> Unit): QualityResult? {
        onProgress(context.getString(R.string.q_latency))
        val samples = mutableListOf<Long>()
        var failures = 0
        repeat(PING_SAMPLES) {
            if (shouldStop()) return null
            val ms = ping(PING_URL)
            if (ms == null) failures++ else samples.add(ms)
            Thread.sleep(200)
        }
        if (shouldStop()) return null

        val avgPing = if (samples.isNotEmpty()) samples.average() else null
        val jitter = if (samples.size > 1) {
            samples.zipWithNext { a, b -> abs(b - a).toDouble() }.average()
        } else null
        val lossPct = failures * 100.0 / PING_SAMPLES

        onProgress(context.getString(R.string.q_speed))
        val speeds = mutableListOf<Double>()
        for ((_, url) in SpeedTestServers.servers.take(3)) {
            if (shouldStop()) return null
            try {
                speeds.add(downloadMbps(url))
            } catch (_: Exception) {
            }
            onProgress(context.getString(R.string.q_speed_progress, speeds.size))
        }
        val avgMbps = if (speeds.isNotEmpty()) speeds.average() else null
        val minMbps = speeds.minOrNull()

        val sb = StringBuilder()
        sb.append(context.getString(R.string.q_games)).append("\n")
        if (avgPing == null || jitter == null) {
            sb.append(context.getString(R.string.q_no_response)).append("\n\n")
        } else {
            sb.append(context.getString(R.string.q_ping, avgPing)).append("\n")
            sb.append(context.getString(R.string.q_jitter, jitter)).append("\n")
            sb.append(context.getString(R.string.q_loss, lossPct)).append("\n")
            sb.append(context.getString(R.string.q_verdict, gamingVerdict(context, avgPing, jitter, lossPct))).append("\n\n")
        }

        sb.append(context.getString(R.string.q_video_stream)).append("\n")
        if (avgMbps == null || minMbps == null) {
            sb.append(context.getString(R.string.q_no_speed)).append("\n")
        } else {
            sb.append(context.getString(R.string.q_speed_result, avgMbps, minMbps)).append("\n")
            sb.append(context.getString(R.string.q_video, videoVerdict(context, avgMbps))).append("\n")
            sb.append(context.getString(R.string.q_stream, streamingVerdict(context, avgMbps, minMbps))).append("\n")
        }
        return QualityResult(avgPing, jitter, lossPct, avgMbps, sb.toString())
    }

    private fun gamingVerdict(context: Context, ping: Double, jitter: Double, loss: Double): String = when {
        ping <= 40 && jitter <= 10 && loss <= 1 -> context.getString(R.string.gaming_excellent)
        ping <= 80 && jitter <= 30 && loss <= 3 -> context.getString(R.string.gaming_correct)
        else -> context.getString(R.string.gaming_bad)
    }

    private fun videoVerdict(context: Context, mbps: Double): String = when {
        mbps >= 25 -> context.getString(R.string.video_4k)
        mbps >= 5 -> context.getString(R.string.video_hd)
        mbps >= 3 -> context.getString(R.string.video_sd)
        else -> context.getString(R.string.video_insufficient)
    }

    private fun streamingVerdict(context: Context, avg: Double, min: Double): String = when {
        avg >= 10 && min >= 5 -> context.getString(R.string.stream_stable)
        avg >= 5 -> context.getString(R.string.stream_fragile)
        else -> context.getString(R.string.stream_bad)
    }

    fun ping(url: String): Long? = try {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 3_000
        conn.readTimeout = 3_000
        conn.useCaches = false
        val start = System.nanoTime()
        conn.responseCode
        val ms = (System.nanoTime() - start) / 1_000_000
        conn.disconnect()
        ms
    } catch (_: Exception) {
        null
    }

    private fun downloadMbps(url: String): Double {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8_000
            conn.readTimeout = 10_000
            val start = System.nanoTime()
            var total = 0L
            conn.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n == -1) break
                    total += n
                }
            }
            val seconds = (System.nanoTime() - start) / 1_000_000_000.0
            return total * 8 / seconds / 1_000_000
        } finally {
            conn.disconnect()
        }
    }
}
