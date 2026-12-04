package com.boussaci.appwifi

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
    fun run(shouldStop: () -> Boolean, onProgress: (String) -> Unit): QualityResult? {
        onProgress("Test de latence en cours...")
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

        onProgress("Test de débit en cours...")
        val speeds = mutableListOf<Double>()
        for ((_, url) in SpeedTestServers.servers.take(3)) {
            if (shouldStop()) return null
            try {
                speeds.add(downloadMbps(url))
            } catch (_: Exception) {
            }
            onProgress("Test de débit : ${speeds.size}/3")
        }
        val avgMbps = if (speeds.isNotEmpty()) speeds.average() else null
        val minMbps = speeds.minOrNull()

        val sb = StringBuilder()
        sb.append("JEUX\n")
        if (avgPing == null || jitter == null) {
            sb.append("Aucune réponse du serveur. Vérifie ta connexion.\n\n")
        } else {
            sb.append(String.format("Ping moyen : %.0f ms\n", avgPing))
            sb.append(String.format("Gigue : %.0f ms\n", jitter))
            sb.append(String.format("Perte de paquets : %.1f %%\n", lossPct))
            sb.append("Verdict : ${gamingVerdict(avgPing, jitter, lossPct)}\n\n")
        }

        sb.append("VIDÉO ET STREAMING\n")
        if (avgMbps == null || minMbps == null) {
            sb.append("Débit impossible à mesurer.\n")
        } else {
            sb.append(String.format("Débit moyen : %.1f Mb/s (minimum %.1f Mb/s)\n", avgMbps, minMbps))
            sb.append("Vidéo : ${videoVerdict(avgMbps)}\n")
            sb.append("Streaming : ${streamingVerdict(avgMbps, minMbps)}\n")
        }
        return QualityResult(avgPing, jitter, lossPct, avgMbps, sb.toString())
    }

    private fun gamingVerdict(ping: Double, jitter: Double, loss: Double): String = when {
        ping <= 40 && jitter <= 10 && loss <= 1 -> "Excellent, idéal pour le jeu en ligne"
        ping <= 80 && jitter <= 30 && loss <= 3 -> "Correct, quelques saccades possibles"
        else -> "Mauvais, lag et déconnexions probables"
    }

    private fun videoVerdict(mbps: Double): String = when {
        mbps >= 25 -> "4K possible"
        mbps >= 5 -> "HD (1080p) possible"
        mbps >= 3 -> "SD seulement (480p)"
        else -> "insuffisant, même en SD"
    }

    private fun streamingVerdict(avg: Double, min: Double): String = when {
        avg >= 10 && min >= 5 -> "Stable, pas de coupure attendue"
        avg >= 5 -> "Fragile, risque de mise en mémoire tampon"
        else -> "Insuffisant, coupures fréquentes probables"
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
