package com.example.appwifi

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : AppCompatActivity() {

    private lateinit var wifiManager: WifiManager
    private lateinit var output: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var pendingAction: (() -> Unit)? = null

    private val scanReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            showNetworks()
        }
    }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            if (result.values.all { it }) {
                pendingAction?.invoke()
            } else {
                output.text = "Permission refusée. L'application a besoin de la localisation pour lire les réseaux wifi."
            }
            pendingAction = null
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        output = findViewById(R.id.outputText)

        findViewById<Button>(R.id.btnNetworks).setOnClickListener { withPermissions { startScan() } }
        findViewById<Button>(R.id.btnSpeed).setOnClickListener { runSpeedTest() }
        findViewById<Button>(R.id.btnDevices).setOnClickListener { withPermissions { showConnectedDevices() } }
        findViewById<Button>(R.id.btnQuality).setOnClickListener { runQualityTest() }
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(
            this,
            scanReceiver,
            IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onStop() {
        super.onStop()
        try {
            unregisterReceiver(scanReceiver)
        } catch (_: IllegalArgumentException) {
        }
    }

    private fun requiredPermissions(): Array<String> {
        val list = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= 33) list.add(Manifest.permission.NEARBY_WIFI_DEVICES)
        return list.toTypedArray()
    }

    private fun withPermissions(action: () -> Unit) {
        val granted = requiredPermissions().all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
        if (granted) {
            action()
        } else {
            pendingAction = action
            permissionLauncher.launch(requiredPermissions())
        }
    }

    // 1. Réseaux wifi disponibles et leur force
    @Suppress("DEPRECATION")
    private fun startScan() {
        output.text = "Recherche des réseaux..."
        val started = wifiManager.startScan()
        if (!started) showNetworks()
    }

    private fun bandOf(frequency: Int): String = when {
        frequency > 5900 -> "6 GHz"
        frequency > 4900 -> "5 GHz"
        else -> "2,4 GHz"
    }

    @Suppress("DEPRECATION")
    private fun showNetworks() {
        val results = wifiManager.scanResults.sortedByDescending { it.level }
        if (results.isEmpty()) {
            output.text = "Aucun réseau trouvé."
            return
        }
        val groups = results.groupBy { bandOf(it.frequency) }
        val sb = StringBuilder("Réseaux wifi disponibles (${results.size})\n")
        for (band in listOf("6 GHz", "5 GHz", "2,4 GHz")) {
            val list = groups[band] ?: continue
            sb.append("\n=== Bande $band (${list.size}) ===\n\n")
            for (r in list) {
                val name = if (r.SSID.isNullOrEmpty()) "(réseau masqué)" else r.SSID
                val percent = (2 * (r.level + 100)).coerceIn(0, 100)
                sb.append("$name\n   Force : $percent %  (${r.level} dBm)\n\n")
            }
        }
        output.text = sb.toString()
    }

    // 2. Test de vitesse par bande (5 GHz / 2,4 GHz)
    private val bandSpeeds = mutableMapOf<String, Double>()

    @Suppress("DEPRECATION")
    private fun currentBand(): String? {
        val info = wifiManager.connectionInfo ?: return null
        if (!wifiManager.isWifiEnabled || info.networkId == -1) return null
        return bandOf(info.frequency)
    }

    private fun runSpeedTest() {
        val band = currentBand()
        if (band == null) {
            output.text = "Connecte-toi d'abord au wifi pour tester la vitesse."
            return
        }
        output.text = "Test de vitesse en cours sur la bande $band..."
        Thread {
            val sb = StringBuilder("Test de vitesse (téléchargement) sur la bande $band\n\n")
            val speeds = mutableListOf<Double>()
            for ((name, url) in SpeedTestServers.servers) {
                val line = try {
                    val mbps = measure(url)
                    speeds.add(mbps)
                    String.format("%s : %.1f Mb/s", name, mbps)
                } catch (e: Exception) {
                    "$name : échec (${e.javaClass.simpleName})"
                }
                sb.append(line).append("\n")
                handler.post { output.text = sb.toString() + "\nTest en cours..." }
            }
            if (speeds.isNotEmpty()) {
                val avg = speeds.average()
                bandSpeeds[band] = avg
                sb.append(String.format("\nMoyenne : %.1f Mb/s (%d serveurs réussis)", avg, speeds.size))
            } else {
                sb.append("\nAucun serveur n'a répondu. Vérifie ta connexion.")
            }
            sb.append("\n\n=== Comparaison des bandes ===\n")
            for ((b, v) in bandSpeeds) {
                sb.append(String.format("%s : %.1f Mb/s\n", b, v))
            }
            sb.append("\nPour comparer : connecte-toi à ton réseau 2,4 GHz puis à ton réseau 5 GHz, et relance le test.")
            handler.post { output.text = sb.toString() }
        }.start()
    }

    private fun measure(url: String): Double {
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

    // 4. Test jeux, vidéo et streaming
    private fun runQualityTest() {
        output.text = "Test de qualité en cours..."
        Thread {
            val result = NetworkQualityTest.run { msg ->
                handler.post { output.text = msg }
            }
            handler.post { output.text = result }
        }.start()
    }

    // 3. Appareils connectés au wifi
    @Suppress("DEPRECATION")
    private fun showConnectedDevices() {
        val info = wifiManager.connectionInfo
        val ssid = info?.ssid?.replace("\"", "") ?: "inconnu"
        val myIp = intToIp(info?.ipAddress ?: 0)

        val devices = try {
            File("/proc/net/arp").readLines()
                .drop(1)
                .map { it.trim().split(Regex("\\s+")) }
                .filter { it.size >= 4 && it[2] != "0x0" && it[3] != "00:00:00:00:00:00" }
        } catch (e: Exception) {
            emptyList()
        }

        val sb = StringBuilder("Wifi connecté : $ssid\nVotre adresse IP : $myIp\n\n")
        if (devices.isEmpty()) {
            sb.append("Aucun appareil détecté.\n(Android 10 et plus limite souvent cette liste.)")
        } else {
            sb.append("Appareils connectés (${devices.size})\n\n")
            for (d in devices) {
                sb.append("IP : ${d[0]}\nMAC : ${d[3]}\n\n")
            }
        }
        output.text = sb.toString()
    }

    private fun intToIp(ip: Int): String {
        if (ip == 0) return "inconnue"
        return "${ip and 0xff}.${ip shr 8 and 0xff}.${ip shr 16 and 0xff}.${ip shr 24 and 0xff}"
    }
}
