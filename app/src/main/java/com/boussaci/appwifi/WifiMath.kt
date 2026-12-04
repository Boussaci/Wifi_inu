package com.boussaci.appwifi

/**
 * Calculs purs sur les réseaux wifi (sans dépendance Android, donc testables).
 */
object WifiMath {

    fun bandOf(frequency: Int): String = when {
        frequency > 5900 -> "6 GHz"
        frequency > 4900 -> "5 GHz"
        else -> "2,4 GHz"
    }

    fun channelOf(frequency: Int): Int = when {
        frequency in 2412..2484 -> if (frequency == 2484) 14 else (frequency - 2407) / 5
        frequency in 5150..5895 -> (frequency - 5000) / 5
        frequency in 5925..7125 -> (frequency - 5950) / 5
        else -> 0
    }

    /** Convertit un signal en dBm en pourcentage de qualité (-100 dBm = 0 %, -50 dBm = 100 %). */
    fun signalPercent(rssi: Int): Int = (2 * (rssi + 100)).coerceIn(0, 100)
}
