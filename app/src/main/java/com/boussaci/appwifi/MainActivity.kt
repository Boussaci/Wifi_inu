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
import android.graphics.Typeface
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyManager
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : AppCompatActivity() {

    private lateinit var wifiManager: WifiManager
    private lateinit var output: TextView
    private lateinit var statusText: TextView
    private lateinit var progress: View
    private lateinit var equalizer: EqualizerView
    private lateinit var signalChart: SignalChartView

    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences(ThemeHelper.PREFS, Context.MODE_PRIVATE) }
    private val history by lazy { HistoryStore(this) }
    private val cancelled = AtomicBoolean(false)
    private val bandSpeeds = mutableMapOf<String, Double>()
    private var bandFilter: String? = null
    private var pendingAction: (() -> Unit)? = null
    private var dots = 0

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
                show(getString(R.string.permission_denied))
            }
            pendingAction = null
        }

    // Points qui défilent pendant le test
    private val dotsRunnable = object : Runnable {
        override fun run() {
            dots = (dots + 1) % 4
            statusText.text = getString(R.string.status_testing) + ".".repeat(dots)
            handler.postDelayed(this, 400)
        }
    }

    // Texte d'état qui pulse pendant un test
    private val statusPulse by lazy {
        ObjectAnimator.ofFloat(statusText, View.ALPHA, 0.3f, 1f).apply {
            duration = 700
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
        }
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

    // Signal en direct : une mesure par seconde
    private val signalTick = object : Runnable {
        override fun run() {
            val info = wifiManager.connectionInfo
            if (info != null && info.rssi > -127) {
                signalChart.addValue(info.rssi)
                output.text = getString(R.string.signal_title) + "\n\n" +
                    getString(R.string.signal_force, info.rssi) + "\n" +
                    getString(R.string.signal_quality, WifiMath.signalPercent(info.rssi)) + "\n\n" +
                    getString(R.string.signal_stop_hint, getString(R.string.btn_signal))
            }
            handler.postDelayed(this, 1000)
        }
    }

    // Affichage des résultats. En thème matrix : scan, puis texte tapé caractère par caractère.
    private var typeJob: Runnable? = null

    private fun show(text: String) {
        typeJob?.let { handler.removeCallbacks(it) }
        typeJob = null
        if (ThemeHelper.themeIndex(this) != 3) {
            output.text = text
            return
        }
        val full = "wifi_inu@android:~$ scan --resultats\n\n" + text
        var i = 0
        var scanned = false
        val job = object : Runnable {
            override fun run() {
                if (!scanned) {
                    scanned = true
                    output.text = getString(R.string.scan_searching)
                    handler.postDelayed(this, 500)
                    return
                }
                i = minOf(full.length, i + 4)
                output.text = full.substring(0, i) + (if (i < full.length) "_" else "")
                if (i < full.length) handler.postDelayed(this, 12)
            }
        }
        typeJob = job
        handler.post(job)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(ThemeHelper.themeRes(ThemeHelper.themeIndex(this)))
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        output = findViewById(R.id.outputText)
        statusText = findViewById(R.id.statusText)
        progress = findViewById(R.id.progressBar)
        equalizer = findViewById(R.id.equalizer)
        signalChart = findViewById(R.id.signalChart)
        if (ThemeHelper.themeIndex(this) == 3) output.typeface = Typeface.MONOSPACE

        val accent = accentFor(ThemeHelper.themeIndex(this))
        (progress as Wifi3DView).setColors(accent.first, accent.second)
        equalizer.barColor = accent.first
        signalChart.setColor(accent.second)

        findViewById<Button>(R.id.btnNetworks).setOnClickListener { withPermissions { startScan() } }
        findViewById<Button>(R.id.btnSpeed).setOnClickListener { runSpeedTest() }
        findViewById<Button>(R.id.btnDevices).setOnClickListener { withPermissions { showConnectedDevices() } }
        findViewById<Button>(R.id.btnQuality).setOnClickListener { runQualityTest() }
        findViewById<Button>(R.id.btnNetType).setOnClickListener {
            withPermissions(listOf(Manifest.permission.READ_PHONE_STATE)) { showNetworkType() }
        }
        findViewById<Button>(R.id.btnFilterAll).setOnClickListener { bandFilter = null; showNetworks() }
        findViewById<Button>(R.id.btnFilter24).setOnClickListener { bandFilter = "2,4 GHz"; showNetworks() }
        findViewById<Button>(R.id.btnFilter5).setOnClickListener { bandFilter = "5 GHz"; showNetworks() }
        findViewById<Button>(R.id.btnSignal).setOnClickListener { toggleSignal() }
        findViewById<Button>(R.id.btnHistory).setOnClickListener { showHistory() }
        findViewById<Button>(R.id.btnClearHistory).setOnClickListener {
            history.clear()
            show(getString(R.string.history_cleared))
        }
        findViewById<Button>(R.id.btnTheme).setOnClickListener {
            val next = (ThemeHelper.themeIndex(this) + 1) % ThemeHelper.THEME_COUNT
            prefs.edit().putInt("theme", next).apply()
            recreate()
        }
        findViewById<Button>(R.id.btnLanguage).setOnClickListener { chooseLanguage() }

        // Demande des autorisations dès l'ouverture de l'application
        val missing = requiredPermissions().toList().filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            AlertDialog.Builder(this)
                .setTitle(R.string.permission_title)
                .setMessage(R.string.permission_message)
                .setPositiveButton(R.string.permission_continue) { _, _ ->
                    permissionLauncher.launch(missing.toTypedArray())
                }
                .setNegativeButton(R.string.permission_cancel, null)
                .show()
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
        cancelled.set(true)
        stopSignal()
        if (progress.visibility == View.VISIBLE || equalizer.visibility == View.VISIBLE) {
            setBusy(false)
            show(getString(R.string.interrupted))
        }
        try {
            unregisterReceiver(scanReceiver)
        } catch (_: IllegalArgumentException) {
        }
    }

    // ---------- Langue ----------

    private fun chooseLanguage() {
        val labels = arrayOf("Français", "English", "العربية")
        val tags = arrayOf("fr", "en", "ar")
        AlertDialog.Builder(this)
            .setTitle(R.string.language_title)
            .setItems(labels) { _, which ->
                // Android recrée l'activité avec la nouvelle langue et la mémorise
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tags[which]))
            }
            .show()
    }

    private fun accentFor(index: Int): Pair<Int, Int> = when (index) {
        1 -> Pair(Color.parseColor("#FF4D8D"), Color.parseColor("#7DF9FF"))
        2 -> Pair(Color.parseColor("#FF2E4D"), Color.parseColor("#FF8A95"))
        3 -> Pair(Color.parseColor("#00FF41"), Color.parseColor("#008F11"))
        else -> Pair(Color.parseColor("#F5D76E"), Color.parseColor("#D4AF37"))
    }

    // ---------- Permissions ----------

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
                .setTitle(R.string.permission_title)
                .setMessage(R.string.permission_message)
                .setPositiveButton(R.string.permission_continue) { _, _ -> permissionLauncher.launch(needed.toTypedArray()) }
                .setNegativeButton(R.string.permission_cancel) { _, _ -> pendingAction = null }
                .show()
        }
    }

    // ---------- État de l'interface ----------

    private fun stopSignal() {
        handler.removeCallbacks(signalTick)
        if (::signalChart.isInitialized) signalChart.visibility = View.GONE
    }

    private fun setBusy(busy: Boolean) {
        stopSignal()
        val hacker = ThemeHelper.themeIndex(this) == 2
        progress.visibility = if (busy && !hacker) View.VISIBLE else View.GONE
        equalizer.visibility = if (busy && hacker) View.VISIBLE else View.GONE
        statusText.visibility = if (busy) View.VISIBLE else View.GONE
        handler.removeCallbacks(dotsRunnable)
        if (busy) {
            dots = 0
            handler.post(dotsRunnable)
            statusPulse.start()
            if (hacker && !flicker.isRunning) flicker.start()
        } else {
            statusPulse.cancel()
            statusText.alpha = 1f
            if (flicker.isRunning) {
                flicker.cancel()
                window.decorView.setBackgroundColor(Color.BLACK)
            }
        }
    }

    // ---------- Wifi ----------

    @Suppress("DEPRECATION")
    private fun isWifiConnected(): Boolean {
        val info = wifiManager.connectionInfo ?: return false
        return wifiManager.isWifiEnabled && info.networkId != -1
    }

    @Suppress("DEPRECATION")
    private fun currentSsid(): String = wifiManager.connectionInfo?.ssid?.replace("\"", "") ?: "?"

    @Suppress("DEPRECATION")
    private fun currentBand(): String? {
        if (!isWifiConnected()) return null
        return WifiMath.bandOf(wifiManager.connectionInfo.frequency)
    }

    // 1. Réseaux wifi disponibles
    @Suppress("DEPRECATION")
    private fun startScan() {
        setBusy(true)
        show(getString(R.string.scan_searching))
        if (!wifiManager.startScan()) showNetworks()
    }

    @Suppress("DEPRECATION")
    private fun showNetworks() {
        setBusy(false)
        val all = wifiManager.scanResults
        if (all.isEmpty()) {
            show(getString(R.string.no_network))
            return
        }
        val results = all
            .filter { bandFilter == null || WifiMath.bandOf(it.frequency) == bandFilter }
            .sortedByDescending { it.level }
        val congestion = all.groupingBy { WifiMath.channelOf(it.frequency) }.eachCount()
        val sb = StringBuilder()
        sb.append(
            bandFilter?.let { getString(R.string.networks_title_band, results.size, it) }
                ?: getString(R.string.networks_title, results.size)
        ).append("\n")
        for (band in listOf("6 GHz", "5 GHz", "2,4 GHz")) {
            val list = results.filter { WifiMath.bandOf(it.frequency) == band }
            if (list.isEmpty()) continue
            sb.append("\n=== ").append(getString(R.string.band_header, band, list.size)).append(" ===\n\n")
            for (r in list) {
                val name = if (r.SSID.isNullOrEmpty()) getString(R.string.hidden_network) else r.SSID
                val channel = WifiMath.channelOf(r.frequency)
                val others = (congestion[channel] ?: 1) - 1
                sb.append(name).append("\n   ")
                    .append(getString(R.string.channel_line, channel, WifiMath.signalPercent(r.level), r.level))
                    .append("\n   ")
                    .append(getString(R.string.others_on_channel, others))
                    .append("\n\n")
            }
        }
        show(sb.toString())
    }

    // 2. Test de vitesse, par serveur le plus proche, avec comparaison des bandes
    private fun runSpeedTest() {
        if (!isWifiConnected()) {
            show(getString(R.string.connect_first_speed))
            return
        }
        val band = currentBand() ?: "?"
        val ssid = currentSsid()
        cancelled.set(false)
        setBusy(true)
        show(getString(R.string.speed_testing_band, band))
        Thread {
            val ordered = SpeedTestServers.servers
                .map { it to (NetworkQualityTest.ping(it.second) ?: Long.MAX_VALUE) }
                .sortedBy { it.second }
                .map { it.first }
            val sb = StringBuilder(getString(R.string.speed_title, band)).append("\n\n")
            val speeds = mutableListOf<Double>()
            for ((name, url) in ordered) {
                if (cancelled.get()) return@Thread
                if (!isWifiConnected()) {
                    handler.post {
                        setBusy(false)
                        show(getString(R.string.wifi_dropped))
                    }
                    return@Thread
                }
                val line = try {
                    val mbps = measure(url)
                    speeds.add(mbps)
                    getString(R.string.speed_line, name, mbps)
                } catch (e: Exception) {
                    getString(R.string.speed_failed, name, e.javaClass.simpleName)
                }
                sb.append(line).append("\n")
                handler.post { output.text = sb.toString() + "\n" + getString(R.string.status_testing) + "..." }
            }
            if (cancelled.get()) return@Thread

            if (speeds.isNotEmpty()) {
                val avg = speeds.average()
                bandSpeeds[band] = avg
                history.add(
                    JSONObject()
                        .put("time", System.currentTimeMillis())
                        .put("type", "vitesse")
                        .put("bande", band)
                        .put("ssid", ssid)
                        .put("mbps", avg)
                )
                sb.append("\n").append(getString(R.string.speed_avg, avg, speeds.size))
            } else {
                sb.append("\n").append(getString(R.string.speed_none))
            }
            sb.append("\n\n=== ").append(getString(R.string.compare_title)).append(" ===\n")
            for ((b, v) in bandSpeeds) {
                sb.append(getString(R.string.speed_line, b, v)).append("\n")
            }
            sb.append("\n").append(getString(R.string.compare_hint))
            handler.post {
                setBusy(false)
                show(sb.toString())
            }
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

    // 3. Test jeux, vidéo et streaming
    private fun runQualityTest() {
        if (!isWifiConnected()) {
            show(getString(R.string.connect_first_quality))
            return
        }
        val ssid = currentSsid()
        cancelled.set(false)
        setBusy(true)
        show(getString(R.string.quality_testing))
        Thread {
            val result = NetworkQualityTest.run(
                context = this,
                shouldStop = { cancelled.get() || !isWifiConnected() },
                onProgress = { msg -> handler.post { output.text = msg } }
            )
            handler.post {
                setBusy(false)
                if (result == null) {
                    show(getString(R.string.quality_stopped))
                    return@post
                }
                history.add(
                    JSONObject()
                        .put("time", System.currentTimeMillis())
                        .put("type", "qualite")
                        .put("ssid", ssid)
                        .put("ping", result.pingMs ?: -1.0)
                        .put("jitter", result.jitterMs ?: -1.0)
                        .put("loss", result.lossPct)
                        .put("mbps", result.avgMbps ?: -1.0)
                )
                show(result.report)
            }
        }.start()
    }

    // 4. Appareils connectés au wifi
    @Suppress("DEPRECATION")
    private fun showConnectedDevices() {
        val info = wifiManager.connectionInfo
        val ssid = currentSsid()
        val myIp = intToIp(info?.ipAddress ?: 0)
        if (myIp == "?") {
            show(getString(R.string.connect_first_devices))
            return
        }
        cancelled.set(false)
        setBusy(true)
        show(getString(R.string.devices_searching))
        Thread {
            val devices = DeviceScanner.scanSubnet(myIp, shouldStop = { cancelled.get() }) { done ->
                handler.post { output.text = getString(R.string.devices_progress, done) }
            }
            if (cancelled.get()) return@Thread

            val sb = StringBuilder()
            sb.append(getString(R.string.devices_wifi, ssid)).append("\n")
            sb.append(getString(R.string.devices_ip, myIp)).append("\n\n")
            if (devices.isEmpty()) {
                sb.append(getString(R.string.devices_none))
            } else {
                sb.append(getString(R.string.devices_count, devices.size)).append("\n\n")
                for (d in devices) {
                    val type = when {
                        d.ip == myIp -> getString(R.string.device_this)
                        d.ip.endsWith(".1") -> getString(R.string.device_router)
                        else -> typeLabel(DeviceGuesser.guessType(d.hostname, d.mac, d.openPorts))
                    }
                    sb.append(getString(R.string.device_type, type)).append("\n")
                    sb.append(getString(R.string.device_ip, d.ip)).append("\n")
                    if (d.mac.isNotEmpty()) sb.append(getString(R.string.device_mac, d.mac)).append("\n")
                    if (d.hostname != null) sb.append(getString(R.string.device_name, d.hostname)).append("\n")
                    sb.append("\n")
                }
            }
            handler.post {
                setBusy(false)
                show(sb.toString())
            }
        }.start()
    }

    private fun typeLabel(type: DeviceType): String = getString(
        when (type) {
            DeviceType.PHONE, DeviceType.PHONE_RANDOM_MAC -> R.string.type_phone
            DeviceType.COMPUTER -> R.string.type_computer
            DeviceType.TV -> R.string.type_tv
            DeviceType.PRINTER -> R.string.type_printer
            DeviceType.IOT -> R.string.type_iot
            DeviceType.TV_CAST -> R.string.type_tv_cast
            DeviceType.IPHONE -> R.string.type_iphone
            DeviceType.PRINTER_PROBABLE -> R.string.type_printer_probable
            DeviceType.WINDOWS -> R.string.type_windows
            DeviceType.SERVER -> R.string.type_server
            DeviceType.UNKNOWN -> R.string.type_unknown
        }
    )

    // 5. Type de réseau : Wi-Fi 6 ou 5G
    @Suppress("DEPRECATION")
    private fun showNetworkType() {
        val info = wifiManager.connectionInfo
        val sb = StringBuilder(getString(R.string.net_type_title)).append("\n\n")
        if (isWifiConnected()) {
            val standard = if (Build.VERSION.SDK_INT >= 30) {
                when (info.wifiStandard) {
                    ScanResult.WIFI_STANDARD_11AX -> getString(R.string.standard_wifi6)
                    ScanResult.WIFI_STANDARD_11AC -> getString(R.string.standard_wifi5)
                    ScanResult.WIFI_STANDARD_11N -> getString(R.string.standard_wifi4)
                    ScanResult.WIFI_STANDARD_LEGACY -> getString(R.string.standard_legacy)
                    else -> getString(R.string.standard_unknown)
                }
            } else {
                getString(R.string.standard_old_android)
            }
            sb.append(getString(R.string.wifi_line, standard)).append("\n")
            sb.append(getString(R.string.band_line, WifiMath.bandOf(info.frequency))).append("\n")
            val current = wifiManager.scanResults.firstOrNull { it.BSSID == info.bssid }
            if (current != null) {
                sb.append(getString(R.string.channel_info, WifiMath.channelOf(current.frequency))).append("\n")
                sb.append(getString(R.string.width_line, widthName(current.channelWidth))).append("\n")
            }
            sb.append(getString(R.string.signal_info, info.rssi)).append("\n\n")
        } else {
            sb.append(getString(R.string.wifi_not_connected)).append("\n\n")
        }
        val tm = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        val cellular = try {
            cellularName(tm.dataNetworkType)
        } catch (_: SecurityException) {
            getString(R.string.cell_denied)
        }
        sb.append(getString(R.string.cell_data, cellular))
        show(sb.toString())
    }

    private fun widthName(width: Int): String = getString(
        when (width) {
            ScanResult.CHANNEL_WIDTH_20MHZ -> R.string.width_20
            ScanResult.CHANNEL_WIDTH_40MHZ -> R.string.width_40
            ScanResult.CHANNEL_WIDTH_80MHZ -> R.string.width_80
            ScanResult.CHANNEL_WIDTH_160MHZ -> R.string.width_160
            ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> R.string.width_8080
            else -> R.string.width_unknown
        }
    )

    private fun cellularName(type: Int): String = getString(
        when (type) {
            TelephonyManager.NETWORK_TYPE_NR -> R.string.cell_5g
            TelephonyManager.NETWORK_TYPE_LTE -> R.string.cell_4g
            TelephonyManager.NETWORK_TYPE_HSPAP,
            TelephonyManager.NETWORK_TYPE_HSDPA,
            TelephonyManager.NETWORK_TYPE_HSUPA,
            TelephonyManager.NETWORK_TYPE_UMTS -> R.string.cell_3g
            TelephonyManager.NETWORK_TYPE_EDGE,
            TelephonyManager.NETWORK_TYPE_GPRS -> R.string.cell_2g
            TelephonyManager.NETWORK_TYPE_UNKNOWN -> R.string.cell_none
            else -> R.string.cell_other
        }
    )

    // 6. Signal en direct
    private fun toggleSignal() {
        if (signalChart.visibility == View.VISIBLE) {
            stopSignal()
            show(getString(R.string.signal_stopped))
            return
        }
        if (!wifiManager.isWifiEnabled) {
            show(getString(R.string.signal_enable_wifi))
            return
        }
        setBusy(false)
        signalChart.visibility = View.VISIBLE
        handler.post(signalTick)
    }

    // 7. Historique des tests
    private fun showHistory() {
        stopSignal()
        val entries = history.recent()
        if (entries.isEmpty()) {
            show(getString(R.string.history_empty))
            return
        }
        val format = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
        val sb = StringBuilder(getString(R.string.history_title, entries.size)).append("\n\n")
        for (e in entries) {
            val date = format.format(Date(e.getLong("time")))
            when (e.getString("type")) {
                "vitesse" -> sb.append(
                    getString(
                        R.string.history_speed,
                        date, e.getDouble("mbps"), e.optString("bande"), e.optString("ssid")
                    )
                ).append("\n")
                "qualite" -> sb.append(
                    getString(
                        R.string.history_quality,
                        date, e.getDouble("ping"), e.getDouble("jitter"), e.getDouble("loss")
                    )
                ).append("\n")
            }
        }
        show(sb.toString())
    }

    private fun intToIp(ip: Int): String {
        if (ip == 0) return "?"
        return "${ip and 0xff}.${ip shr 8 and 0xff}.${ip shr 16 and 0xff}.${ip shr 24 and 0xff}"
    }
}
