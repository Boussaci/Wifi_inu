package com.boussaci.appwifi

/**
 * Devine le type d'un appareil à partir de son nom réseau et de son adresse MAC.
 * C'est une estimation : Android ne donne pas le type exact des appareils voisins.
 */
object DeviceGuesser {

    private val phoneKeywords = listOf("iphone", "android", "galaxy", "pixel", "phone", "redmi", "xiaomi", "oneplus", "huawei", "oppo")
    private val computerKeywords = listOf("macbook", "imac", "laptop", "desktop", "thinkpad", "dell", "lenovo", "asus", "acer", "surface", "pc-")
    private val tvKeywords = listOf("tv", "bravia", "roku", "chromecast", "firetv", "fire-tv", "tizen", "webos", "shield")
    private val printerKeywords = listOf("printer", "print", "epson", "canon", "brother")
    private val iotKeywords = listOf("esp", "tuya", "shelly", "plug", "bulb", "camera", "cam")

    fun guessType(hostname: String?, mac: String): String {
        val name = hostname?.lowercase().orEmpty()
        fun matches(words: List<String>) = words.any { name.contains(it) }
        return when {
            matches(phoneKeywords) -> "Téléphone"
            matches(computerKeywords) -> "Ordinateur"
            matches(tvKeywords) -> "TV"
            matches(printerKeywords) -> "Imprimante"
            matches(iotKeywords) -> "Objet connecté"
            isRandomMac(mac) -> "Téléphone probable (adresse MAC privée)"
            else -> "Appareil inconnu"
        }
    }

    // Bit 0x02 du premier octet = adresse MAC aléatoire, très utilisée par les téléphones récents
    private fun isRandomMac(mac: String): Boolean {
        val first = mac.split(":").firstOrNull()?.toIntOrNull(16) ?: return false
        return first and 0x02 != 0
    }
}
