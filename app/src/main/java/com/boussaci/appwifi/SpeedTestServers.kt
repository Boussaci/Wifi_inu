package com.boussaci.appwifi

/**
 * Serveurs de test de vitesse (téléchargement). Chaque URL doit renvoyer un fichier en HTTPS.
 * Pour ajouter un serveur, ajoute simplement une ligne ci-dessous.
 */
object SpeedTestServers {
    val servers: List<Pair<String, String>> = listOf(
        "Cloudflare" to "https://speed.cloudflare.com/__down?bytes=10000000",
        "OVH (France)" to "https://proof.ovh.net/files/10Mb.dat",
        "Tele2 (Suède)" to "https://speedtest.tele2.net/10MB.zip",
        "Hetzner (Allemagne)" to "https://nbg1-speed.hetzner.com/10MB.bin",
        "Hetzner (USA)" to "https://ash-speed.hetzner.com/10MB.bin",
        "OTEnet (Grèce)" to "https://speedtest.ftp.otenet.gr/files/test10Mb.db"
    )
}
