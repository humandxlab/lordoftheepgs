package com.lordoftheepgs.core.pairing

import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

/** Picks the address the TV should advertise to phones on the same network. */
object LanAddress {

    data class Candidate(
        val name: String,
        val isUp: Boolean,
        val isLoopback: Boolean,
        val isVirtual: Boolean,
        val addresses: List<InetAddress>,
    )

    /** Site-local IPv4 of the best interface, or null when none is usable. */
    fun pick(interfaces: List<Candidate>): String? {
        val found = interfaces
            .filter { it.isUp && !it.isLoopback && !it.isVirtual }
            .flatMap { it.addresses }
            .filterIsInstance<Inet4Address>()
            .filter { it.isSiteLocalAddress && !it.isLoopbackAddress }
            .mapNotNull { it.hostAddress }
        // Home routers hand out 192.168.x.x far more often than 10.x or 172.16/12.
        return found.firstOrNull { it.startsWith("192.168.") } ?: found.firstOrNull()
    }

    fun find(): String? = pick(systemInterfaces())

    private fun systemInterfaces(): List<Candidate> = try {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().mapNotNull { ni ->
            try {
                Candidate(ni.name, ni.isUp, ni.isLoopback, ni.isVirtual, ni.inetAddresses.toList())
            } catch (_: java.net.SocketException) {
                null
            }
        }
    } catch (_: java.net.SocketException) {
        emptyList()
    }
}
