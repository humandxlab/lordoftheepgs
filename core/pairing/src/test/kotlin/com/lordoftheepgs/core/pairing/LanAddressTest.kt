package com.lordoftheepgs.core.pairing

import java.net.InetAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LanAddressTest {
    private fun c(name: String, vararg ips: String, up: Boolean = true, lo: Boolean = false, virt: Boolean = false) =
        LanAddress.Candidate(name, up, lo, virt, ips.map { InetAddress.getByName(it) })

    @Test
    fun prefersSiteLocalIpv4() {
        val pick = LanAddress.pick(
            listOf(
                c("lo", "127.0.0.1", lo = true),
                c("rmnet0", "100.64.0.9"),
                c("wlan0", "fe80::1", "192.168.1.40"),
            ),
        )
        assertEquals("192.168.1.40", pick)
    }

    @Test
    fun skipsDownVirtualAndPublic() {
        assertNull(
            LanAddress.pick(
                listOf(c("eth0", "10.0.0.2", up = false), c("docker0", "172.17.0.1", virt = true), c("ppp0", "8.8.8.8")),
            ),
        )
    }

    @Test
    fun fallsBackToTenNet() {
        assertEquals("10.1.2.3", LanAddress.pick(listOf(c("eth0", "10.1.2.3"))))
    }
}
