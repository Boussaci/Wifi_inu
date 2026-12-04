package com.boussaci.appwifi

import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class FoundDevice(
    val ip: String,
    val hostname: String?,
    val openPorts: List<Int>,
    val mac: String
)

/**
 * Cherche les appareils du réseau local en testant chaque adresse IP de la plage (x.x.x.1 à x.x.x.254).
 * Android 10 et plus ne donne plus la liste ARP complète : on passe donc par le scan.
 */
object DeviceScanner {

    private val probePorts = listOf(80, 443, 22, 445, 7000, 8009, 9100, 62078)

    fun scanSubnet(localIp: String, shouldStop: () -> Boolean, onProgress: (Int) -> Unit): List<FoundDevice> {
        val parts = localIp.split(".")
        if (parts.size != 4) return emptyList()
        val prefix = parts.take(3).joinToString(".")

        val pool = Executors.newFixedThreadPool(48)
        val found = ConcurrentHashMap<String, FoundDevice>()
        val done = AtomicInteger(0)

        for (host in 1..254) {
            val ip = "$prefix.$host"
            pool.execute {
                try {
                    if (!shouldStop()) {
                        val ports = openPorts(ip)
                        val alive = ports.isNotEmpty() || isReachable(ip)
                        if (alive) {
                            val name = try {
                                InetAddress.getByName(ip).canonicalHostName.takeIf { it != ip }
                            } catch (_: Exception) {
                                null
                            }
                            found[ip] = FoundDevice(ip, name, ports, arpMac(ip))
                        }
                    }
                } finally {
                    onProgress(done.incrementAndGet())
                }
            }
        }
        pool.shutdown()
        pool.awaitTermination(90, TimeUnit.SECONDS)
        return found.values.sortedBy { it.ip.substringAfterLast('.').toInt() }
    }

    private fun isReachable(ip: String): Boolean = try {
        InetAddress.getByName(ip).isReachable(800)
    } catch (_: Exception) {
        false
    }

    private fun openPorts(ip: String): List<Int> = probePorts.filter { port ->
        try {
            Socket().use { it.connect(InetSocketAddress(ip, port), 400) }
            true
        } catch (_: Exception) {
            false
        }
    }

    // Peut être vide sur Android 10 et plus : c'est normal.
    private fun arpMac(ip: String): String = try {
        File("/proc/net/arp").readLines()
            .drop(1)
            .map { it.trim().split(Regex("\\s+")) }
            .firstOrNull { it.size >= 4 && it[0] == ip && it[3] != "00:00:00:00:00:00" }
            ?.get(3)
            ?: ""
    } catch (_: Exception) {
        ""
    }
}
