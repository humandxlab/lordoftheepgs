package com.lordoftheepgs.core.ingest

import java.io.ByteArrayInputStream
import java.io.IOException
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StalkerSyncTest {
    private val now = Instant.parse("2026-12-09T01:10:00Z")
    private val mac = "00:1A:79:AA:BB:CC"
    private val portal = "http://portal.example/c/"

    private val guideXml = """
        <tv><channel id="harbour.news"><display-name>Harbour News</display-name></channel>
        <programme start="20261209010000 +0000" stop="20261209020000 +0000" channel="harbour.news"><title>Tonight</title></programme></tv>
    """.trimIndent()

    private class Portal(val noToken: Boolean = false, val failLinkOnce: Boolean = false) : HeaderHttpFetcher {
        var handshakes = 0
        var linkCalls = 0
        override fun open(url: String, headers: Map<String, String>) = run {
            val action = url.substringAfter("action=").substringBefore('&')
            val body = when (action) {
                "handshake" -> { handshakes++; if (noToken) """{"js":{}}""" else """{"js":{"token":"t$handshakes"}}""" }
                "get_profile" -> """{"js":{"name":"Demo"}}"""
                "get_genres" -> """{"js":[{"id":"1","title":"News"}]}"""
                "get_all_channels" -> """{"js":{"data":[{"id":"101","name":"Harbour News","cmd":"ffmpeg http://localhost/ch/101","tv_genre_id":"1","xmltv_id":"harbour.news"}]}}"""
                "create_link" -> {
                    linkCalls++
                    if (failLinkOnce && linkCalls == 1) throw IOException("expired")
                    """{"js":{"cmd":"ffmpeg http://stream.example/101.ts?t=${headers["Authorization"]!!.removePrefix("Bearer ")}"}}"""
                }
                else -> throw IOException("no fixture")
            }
            ByteArrayInputStream(body.toByteArray())
        }
    }

    private fun sync(portalFetcher: Portal, guide: String? = guideXml, epg: List<String> = listOf("http://g.example/x.xml")) =
        SourceSync({ url -> (if (url == "http://g.example/x.xml" && guide != null) guide else throw IOException("404")).byteInputStream() }, portalFetcher) { now }
            .sync(SourceInput.Stalker("st", portal, mac, epg), emptyList(), emptyMap(), null)

    @Test fun syncsLineupWithPlaceholderUrlsAndGuide() {
        val out = sync(Portal())
        val c = out.channels.single()
        assertEquals("st:101", c.channel.id.value)
        assertEquals(listOf("News"), c.channel.groups)
        assertEquals("stalker://st/ffmpeg+http%3A%2F%2Flocalhost%2Fch%2F101", c.streamUrl)
        assertNotNull(out.publish)
    }

    @Test fun noGuideKeepsLastGoodData() {
        val out = sync(Portal(), guide = null)
        assertEquals(1, out.channels.size)
        assertNull(out.publish)
    }

    @Test fun missingTokenIsRejectedLogin() {
        assertFailsWith<LoginRejected> { sync(Portal(noToken = true)) }
    }

    @Test fun inputNeverPrintsMac() {
        val s = SourceInput.Stalker("st", portal, mac).toString()
        assertFalse(s.contains("AA:BB") || s.contains("portal.example"))
    }

    @Test fun placeholderRoundTrips() {
        val u = StalkerLinks.placeholder("a b", "ffmpeg http://x/y?z=1&q=/2")
        assertEquals("a b" to "ffmpeg http://x/y?z=1&q=/2", StalkerLinks.parse(u))
        assertNull(StalkerLinks.parse("stalker://x"))
        assertNull(StalkerLinks.parse("http://x/y"))
    }

    @Test fun resolverPassesThroughAndResolves() {
        val p = Portal()
        val r = StalkerLinkResolver(p)
        val acc = StalkerAccount(portal, mac)
        assertEquals("http://plain/x.ts", r.resolve("http://plain/x.ts", acc))
        val url = StalkerLinks.placeholder("st", "ffmpeg http://localhost/ch/101")
        assertEquals("st", r.sourceId(url))
        assertEquals("http://stream.example/101.ts?t=t1", r.resolve(url, acc))
        assertEquals("http://stream.example/101.ts?t=t1", r.resolve(url, acc))
        assertEquals(1, p.handshakes)
    }

    @Test fun resolverRefreshesTokenOnFailure() {
        val p = Portal(failLinkOnce = true)
        val out = StalkerLinkResolver(p).resolve(StalkerLinks.placeholder("st", "c"), StalkerAccount(portal, mac))
        assertEquals("http://stream.example/101.ts?t=t2", out)
        assertEquals(2, p.handshakes)
    }

    @Test fun setupBuildsStalkerInput() {
        val i = SourceSetup.buildInput("id", SourceSetup.KIND_STALKER, portal, null, mac, emptyList())
        assertEquals(SourceInput.Stalker("id", portal, mac), i)
        assertFailsWith<IllegalArgumentException> { SourceSetup.buildInput("id", SourceSetup.KIND_STALKER, portal, null, "nope", emptyList()) }
        assertTrue(SourceSetup.isSupportedKind(SourceSetup.KIND_STALKER))
        assertEquals("http://portal.example/c/", SourceSetup.storedLocation(SourceSetup.KIND_STALKER, "portal.example/c/?x=1").serverUrl)
    }
}
