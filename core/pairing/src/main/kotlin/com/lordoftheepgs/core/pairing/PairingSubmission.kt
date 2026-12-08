package com.lordoftheepgs.core.pairing

sealed interface PairingSource {
    data class Xtream(val server: String, val username: String, val password: String) : PairingSource {
        override fun toString() = "Xtream(server=$server, username=***, password=***)"
    }

    data class M3u(val url: String) : PairingSource {
        override fun toString() = "M3u(url=***)"
    }

    data class Stalker(val portalUrl: String, val mac: String) : PairingSource {
        override fun toString() = "Stalker(portalUrl=$portalUrl, mac=***)"
    }
}

/** What the phone sent. toString never prints credentials. */
data class PairingSubmission(val source: PairingSource, val epgUrl: String?)
