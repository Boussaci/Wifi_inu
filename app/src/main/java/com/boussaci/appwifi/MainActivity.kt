package com.boussaci.appwifi

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyManager
import android.widget.Button
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

class MainActivity : AppCompatActivity() {

    private lateinit var wifiManager: WifiManager
    private lateinit var output: TextView
    private var bandFilter: String? = null
    private lateinit var signalChart: SignalChartView
    private lateinit var equalizer: EqualizerView
    private val prefs by lazy { getSharedPreferences("settings", MODE_PRIVATE) }
    private lateinit var progress: View
    private lateinit var statusText: TextView
    private var dots = 0
    private val dotsRunnable = object : Runnable {
        override fun run() {
            dots = (dots + 1) % 4
            statusText.text = "Test en cours" + ".".repeat(dots)
            handler.postDelayed(this, 400)
        }
    }

    private fun themeIndex(): Int = prefs.getInt("theme", 0)

    // Texte d'état qui pulse pendant un test
    private val statusPulse by lazy {
        ObjectAnimator.ofFloat(statusText, View.ALPHA, 0.3f, 1f).apply {
            duration = 700
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
        }
    }

    private fun stopSignal() {
        handler.removeCallbacks(signalTick)
        if (::signalChart.isInitialized) signalChart.visibility = View.GONE
    }

    // Fond rouge qui clignote pendant un test (thème hacker)
    private val flicker by lazy {
        ValueAnimator.ofArgb(Color.BLACK, Color.parseColor("#2A0006")).apply {
            duration = 600
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { window.decorView.setBackgroundColor(it.animatedValue as Int) }
        }
    }

    private fun setBusy(busy: Boolean) {
        stopSignal()
        val hacker = themeIndex() == 2
        progress.visibility = if (busy && !hacker) View.VISIBLE else View.GONE
        equalizer.visibility = if (busy && hacker) View.VISIBLE else View.GONE
        if (busy && hacker) {
            flicker.start()
        } else if (flicker.isRunning) {
            flicker.cancel()
            window.decorView.setBackgroundColor(Color.BLACK)
        }
        statusText.visibility = if (busy) View.VISIBLE else View.GONE
        handler.removeCallbacks(dotsRunnable)
        if (busy) {
            dots = 0
            handler.post(dotsRunnable)
            statusPulse.start()
        } else {
            statusPulse.cancel()
            statusText.alpha = 1f
        }
    }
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
        setTheme(
            when (themeIndex()) {
                1 -> R.style.Theme_AppWifi_Colorful
                2 -> R.style.Theme_AppWifi_Hacker
                else -> R.style.Theme_AppWifi
            }
        )
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        output = findViewById(R.id.outputText)
        progress = findViewById(R.id.progressBar)
        signalChart = findViewById(R.id.signalChart)
        equalizer = findViewById(R.id.equalizer)
        val accent = when (themeIndex()) {
            1 -> Pair(Color.parseColor("#FF4D8D"), Color.parseColor("#7DF9FF"))
            2 -> Pair(Color.parseColor("#FF2E4D"), Color.parseColor("#FF8A95"))
            else -> Pair(Color.parseColor("#F5D76E"), Color.parseColor("#D4AF37"))
        }
        signalChart.setColor(accent.second)
        (progress as Wifi3DView).setColors(accent.first, accent.second)
        equalizer.barColor = accent.first
        statusText = findViewById(R.id.statusText)

        findViewById<Button>(R.id.btnNetworks).setOnClickListener { withPermissions { startScan() } }
        findViewById<Button>(R.id.btnSpeed).setOnClickListener { runSpeedTest() }
        findViewById<Button>(R.id.btnDevices).setOnClickListener { withPermissions { showConnectedDevices() } }
        findViewById<Button>(R.id.btnQuality).setOnClickListener { runQualityTest() }
        findViewById<Button>(R.id.btnFilterAll).setOnClickListener { bandFilter = null; showNetworks() }
        findViewById<Button>(R.id.btnFilter24).setOnClickListener { bandFilter = "2,4 GHz"; showNetworks() }
        findViewById<Button>(R.id.btnFilter5).setOnClickListener { bandFilter = "5 GHz"; showNetworks() }
        findViewById<Button>(R.id.btnSignal).setOnClickListener { toggleSignal() }
        findViewById<Button>(R.id.btnTheme).setOnClickListener {
            prefs.edit().putInt("theme", (themeIndex() + 1) % 3).apply()
            recreate()
        }
        findViewById<Button>(R.id.btnNetType).setOnClickListener {
            withPermissions(listOf(Manifest.permission.READ_PHONE_STATE)) { showNetworkType() }
        }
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
        stopSignal()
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

    private fun withPermissions(extra: List<String> = emptyList(), action: () -> Unit) {
        val needed = requiredPermissions().toList() + extra
        val granted = needed.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
        if (granted) {
            action()
        } else {
            pendingAction = action
            AlertDialog.Builder(this)
                .setTitle("Autorisation nécessaire")
                .setMessage("Android demande la localisation pour lire les réseaux wifi à proximité. Aucune position n'est enregistrée ni envoyée.")
                .setPositiveButton("Continuer") { _, _ -> permissionLauncher.launch(needed.toTypedArray()) }
                .setNegativeButton("Annuler") { _, _ -> pendingAction = null }
                .show()
        }
    }

    // 1. Réseaux wifi disponibles et leur force
    @Suppress("DEPRECATION")
    private fun startScan() {
        setBusy(true)
        output.text = "Recherche des réseaux..."
        val started = wifiManager.startScan()
        if (!started) showNetworks()
    }

    private fun bandOf(frequency: Int): String = when {
        frequency > 5900 -> "6 GHz"
        frequency > 4900 -> "5 GHz"
        else -> "2,4 GHz"
    }

    private fun channelOf(frequency: Int): Int = when {
        frequency in 2412..2484 -> if (frequency == 2484) 14 else (frequency - 2407) / 5
        frequency in 5150..5895 -> (frequency - 5000) / 5
        frequency in 5925..7125 -> (frequency - 5950) / 5
        else -> 0
    }

    @Suppress("DEPRECATION")
    private fun showNetworks() {
        setBusy(false)
        val all = wifiManager.scanResults
        if (all.isEmpty()) {
            output.text = "Aucun réseau trouvé. Lance d'abord « Réseaux wifi disponibles »."
            return
        }
        val results = all
            .filter { bandFilter == null || bandOf(it.frequency) == bandFilter }
            .sortedByDescending { it.level }
        val congestion = all.groupingBy { channelOf(it.frequency) }.eachCount()
        val sb = StringBuilder("Réseaux wifi (${results.size})${bandFilter?.let { " - bande $it" } ?: ""}\n")
        for (band in listOf("6 GHz", "5 GHz", "2,4 GHz")) {
            val list = results.filter { bandOf(it.frequency) == band }
            if (list.isEmpty()) continue
            sb.append("\n=== Bande $band (${list.size}) ===\n\n")
            for (r in list) {
                val name = if (r.SSID.isNullOrEmpty()) "(réseau masqué)" else r.SSID
                val percent = (2 * (r.level + 100)).coerceIn(0, 100)
                val channel = channelOf(r.frequency)
                val others = (congestion[channel] ?: 1) - 1
                sb.append("$name\n   Canal $channel  •  Force : $percent %  (${r.level} dBm)\n")
                sb.append("   Autres réseaux sur ce canal : $others\n\n")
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
        setBusy(true)
        output.text = "Test de vitesse en cours sur la bande $band..."
        Thread {
            val sb = StringBuilder("Test de vitesse (téléchargement) sur la bande $band\n\n")
            val speeds = mutableListOf<Double>()
            val ordered = SpeedTestServers.servers
                .map { it to (NetworkQualityTest.ping(it.second) ?: Long.MAX_VALUE) }
                .sortedBy { it.second }
                .map { it.first }
            for ((name, url) in ordered) {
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
            handler.post { setBusy(false); output.text = sb.toString() }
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

    // Signal en direct
    private val signalTick = object : Runnable {
        override fun run() {
            val info = wifiManager.connectionInfo
            if (info != null && info.rssi > -127) {
                signalChart.addValue(info.rssi)
                output.text = "Signal en direct\n\nForce : ${info.rssi} dBm\n" +
                    "Qualité : ${(2 * (info.rssi + 100)).coerceIn(0, 100)} %\n\n" +
                    "Appuie à nouveau sur « Signal en direct » pour arrêter."
            }
            handler.postDelayed(this, 1000)
        }
    }

    private fun toggleSignal() {
        if (signalChart.visibility == View.VISIBLE) {
            stopSignal()
            output.text = "Mesure du signal arrêtée."
            return
        }
        if (!wifiManager.isWifiEnabled) {
            output.text = "Active le wifi pour mesurer le signal."
            return
        }
        setBusy(false)
        signalChart.visibility = View.VISIBLE
        handler.post(signalTick)
    }

    // 4. Test jeux, vidéo et streaming
    private fun runQualityTest() {
        if (currentBand() == null) {
            output.text = "Connecte-toi d'abord au wifi pour lancer ce test."
            return
        }
        setBusy(true)
        output.text = "Test de qualité en cours..."
        Thread {
            val result = NetworkQualityTest.run { msg ->
                handler.post { output.text = msg }
            }
            handler.post { setBusy(false); output.text = result }
        }.start()
    }

    // 5. Type de réseau : Wi-Fi 6 ou 5G
    @Suppress("DEPRECATION")
    private fun showNetworkType() {
        val info = wifiManager.connectionInfo
        val sb = StringBuilder("Type de réseau\n\n")
        if (wifiManager.isWifiEnabled && info != null && info.networkId != -1) {
            val standard = if (Build.VERSION.SDK_INT >= 30) {
                when (info.wifiStandard) {
                    ScanResult.WIFI_STANDARD_11AX -> "Wi-Fi 6 (802.11ax)"
                    ScanResult.WIFI_STANDARD_11AC -> "Wi-Fi 5 (802.11ac)"
                    ScanResult.WIFI_STANDARD_11N -> "Wi-Fi 4 (802.11n)"
                    ScanResult.WIFI_STANDARD_LEGACY -> "Ancien Wi-Fi (802.11a/b/g)"
                    else -> "Standard inconnu"
                }
            } else {
                "Standard inconnu (Android 11 ou plus requis)"
            }
            sb.append("Wi-Fi : $standard\nBande : ${bandOf(info.frequency)}\n")
            val current = wifiManager.scanResults.firstOrNull { it.BSSID == info.bssid }
            if (current != null) {
                sb.append("Canal : ${channelOf(current.frequency)}\n")
                sb.append("Largeur de canal : ${widthName(current.channelWidth)}\n")
            }
            sb.append("Signal : ${info.rssi} dBm\n\n")
        } else {
            sb.append("Wi-Fi : non connecté\n\n")
        }
        val tm = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        val cellular = try {
            cellularName(tm.dataNetworkType)
        } catch (_: SecurityException) {
            "autorisation refusée"
        }
        sb.append("Données mobiles : $cellular")
        output.text = sb.toString()
    }

    private fun widthName(width: Int): String = when (width) {
        ScanResult.CHANNEL_WIDTH_20MHZ -> "20 MHz"
        ScanResult.CHANNEL_WIDTH_40MHZ -> "40 MHz"
        ScanResult.CHANNEL_WIDTH_80MHZ -> "80 MHz"
        ScanResult.CHANNEL_WIDTH_160MHZ -> "160 MHz"
        ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> "80+80 MHz"
        else -> "inconnue"
    }

    private fun cellularName(type: Int): String = when (type) {
        TelephonyManager.NETWORK_TYPE_NR -> "5G"
        TelephonyManager.NETWORK_TYPE_LTE -> "4G (LTE)"
        TelephonyManager.NETWORK_TYPE_HSPAP,
        TelephonyManager.NETWORK_TYPE_HSDPA,
        TelephonyManager.NETWORK_TYPE_HSUPA,
        TelephonyManager.NETWORK_TYPE_UMTS -> "3G"
        TelephonyManager.NETWORK_TYPE_EDGE,
        TelephonyManager.NETWORK_TYPE_GPRS -> "2G"
        TelephonyManager.NETWORK_TYPE_UNKNOWN -> "aucune connexion mobile"
        else -> "autre"
    }

    // 3. Appareils connectés au wifi
    @Suppress("DEPRECATION")
    private fun showConnectedDevices() {
        val info = wifiManager.connectionInfo
        val ssid = info?.ssid?.replace("\"", "") ?: "inconnu"
        val myIp = intToIp(info?.ipAddress ?: 0)
        if (myIp == "inconnue") {
            output.text = "Connecte-toi d'abord au wifi."
            return
        }
        setBusy(true)
        output.text = "Recherche des appareils..."
        Thread {
            val devices = DeviceScanner.scanSubnet(myIp) { done ->
                handler.post { output.text = "Recherche des appareils... ($done/254)" }
            }
            val sb = StringBuilder("Wifi connecté : $ssid\nVotre adresse IP : $myIp\n\n")
            if (devices.isEmpty()) {
                sb.append("Aucun appareil trouvé sur ce réseau.")
            } else {
                sb.append("Appareils connectés (${devices.size})\n\n")
                for (d in devices) {
                    val type = when {
                        d.ip == myIp -> "Cet appareil"
                        d.ip.endsWith(".1") -> "Box / routeur (probable)"
                        else -> DeviceGuesser.guessType(d.hostname, d.mac, d.openPorts)
                    }
                    sb.append("Type : $type\nIP : ${d.ip}\n")
                    if (d.mac.isNotEmpty()) sb.append("MAC : ${d.mac}\n")
                    if (d.hostname != null) sb.append("Nom : ${d.hostname}\n")
                    sb.append("\n")
                }
            }
            handler.post { setBusy(false); output.text = sb.toString() }
        }.start()
    }

    private fun intToIp(ip: Int): String {
        if (ip == 0) return "inconnue"
        return "${ip and 0xff}.${ip shr 8 and 0xff}.${ip shr 16 and 0xff}.${ip shr 24 and 0xff}"
    }
}
