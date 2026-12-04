package com.boussaci.appwifi

enum class DeviceType {
    PHONE, COMPUTER, TV, PRINTER, IOT, TV_CAST, IPHONE, PRINTER_PROBABLE, WINDOWS, SERVER, PHONE_RANDOM_MAC, UNKNOWN
}

/**
 * Devine le type d'un appareil à partir de son nom réseau, de ses ports ouverts et de son adresse MAC.
 * C'est une estimation : Android ne donne pas le type exact des appareils voisins.
 */
object DeviceGuesser {

    private val phoneKeywords = listOf("iphone", "android", "galaxy", "pixel", "phone", "redmi", "xiaomi", "oneplus", "huawei", "oppo")
    private val computerKeywords = listOf("macbook", "imac", "laptop", "desktop", "thinkpad", "dell", "lenovo", "asus", "acer", "surface", "pc-")
    private val tvKeywords = listOf("tv", "bravia", "roku", "chromecast", "firetv", "fire-tv", "tizen", "webos", "shield")
    private val printerKeywords = listOf("printer", "print", "epson", "canon", "brother")
    private val iotKeywords = listOf("esp", "tuya", "shelly", "plug", "bulb", "camera", "cam")

    fun guessType(hostname: String?, mac: String, ports: List<Int> = emptyList()): DeviceType {
        val name = hostname?.lowercase().orEmpty()
        fun matches(words: List<String>) = words.any { name.contains(it) }
        return when {
            matches(phoneKeywords) -> DeviceType.PHONE
            matches(computerKeywords) -> DeviceType.COMPUTER
            matches(tvKeywords) -> DeviceType.TV
            matches(printerKeywords) -> DeviceType.PRINTER
            matches(iotKeywords) -> DeviceType.IOT
            ports.contains(7000) || ports.contains(8009) -> DeviceType.TV_CAST
            ports.contains(62078) -> DeviceType.IPHONE
            ports.contains(9100) -> DeviceType.PRINTER_PROBABLE
            ports.contains(445) -> DeviceType.WINDOWS
            ports.contains(22) -> DeviceType.SERVER
            isRandomMac(mac) -> DeviceType.PHONE_RANDOM_MAC
            else -> DeviceType.UNKNOWN
        }
    }

    // Bit 0x02 du premier octet = adresse MAC aléatoire, très utilisée par les téléphones récents
    private fun isRandomMac(mac: String): Boolean {
        val first = mac.split(":").firstOrNull()?.toIntOrNull(16) ?: return false
        return first and 0x02 != 0
    }
}
