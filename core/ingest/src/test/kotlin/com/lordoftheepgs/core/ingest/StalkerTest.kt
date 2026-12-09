package com.lordoftheepgs.core.ingest

import java.io.ByteArrayInputStream
import java.io.IOException
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StalkerTest {
    private val mac = "00:1a:79:aa:bb:cc"
    private val endpoint = "http://portal.example/stalker_portal/server/load.php"

    private class Fake(val responses: Map<String, String>) : HeaderHttpFetcher {
        val calls = mutableListOf<Pair<String, Map<String, String>>>()
        override fun open(url: String, headers: Map<String, String>) = run {
            calls += url to headers
            val action = url.substringAfter("action=").substringBefore('&')
            if (action != "handshake") check(headers["Authorization"] == "Bearer tok123") { "missing token for $url" }
            ByteArrayInputStream((responses[action] ?: throw IOException("no fixture for $action")).toByteArray())
        }
    }

    private val fixtures = mapOf(
        "handshake" to """{"js":{"token":"tok123","random":"x"}}""",
        "get_profile" to """{"js":{"name":"Demo","status":1,"end_date":"2027-01-01"}}""",
        "get_genres" to """{"js":[{"id":"*","title":"All"},{"id":"1","title":"News"},{"id":2,"title":"Sport"}]}""",
        "get_all_channels" to """{"js":{"total_items":3,"data":[
            {"id":"101","name":"Harbour News","number":"7","cmd":"ffmpeg http://localhost/ch/101","logo":"http://l/7.png","tv_genre_id":"1","xmltv_id":"harbour.news","tv_archive":1,"tv_archive_duration":"49"},
            {"id":102,"name":"Plain","number":0,"cmd":"ffrt http://localhost/ch/102","tv_genre_id":2,"tv_archive":0,"tv_archive_duration":"72"},
            {"id":103,"name":"Day","cmd":"http://x/103","tv_genre_id":"9","tv_archive":"1","tv_archive_duration":24}]}}""",
        "create_link" to """{"js":{"cmd":"ffmpeg http://stream.example/live/101.ts?play_token=abc"}}""",
        "get_short_epg" to """{"js":[{"name":"Morning","descr":"News","start_timestamp":"1800000000","stop_timestamp":"1800003600"},{"name":"Bad","start_timestamp":"5","stop_timestamp":"5"}]}""",
    )

    private fun client(f: Fake) = StalkerClient(StalkerAccount("http://portal.example/stalker_portal/c/", mac), f)

    @Test fun normalisesPortalForms() {
        assertEquals("http://h/server/load.php", StalkerAccount.normalise("http://h/c/"))
        assertEquals(endpoint, StalkerAccount.normalise("http://portal.example/stalker_portal/c/"))
        assertEquals("http://h/portal.php", StalkerAccount.normalise("http://h/portal.php"))
        assertEquals("http://h:8080/portal.php", StalkerAccount.normalise("h:8080"))
        assertEquals("http://h/server/load.php", StalkerAccount.normalise("http://h/server/load.php"))
    }

    @Test fun validatesAndMasksMac() {
        assertEquals("00:1A:79:AA:BB:CC", StalkerAccount("h", mac).mac)
        assertFailsWith<IllegalArgumentException> { StalkerAccount("h", "00:1A:79:AA:BB") }
        assertFailsWith<IllegalArgumentException> { StalkerAccount("h", "00-1A-79-AA-BB-CC") }
        assertFalse(StalkerAccount("h", mac).toString().contains("BB:CC"))
    }

    @Test fun handshakesThenSendsBearerAndCookie() {
        val f = Fake(fixtures)
        val c = client(f)
        c.genres()
        assertEquals(listOf("handshake", "get_genres"), f.calls.map { it.first.substringAfter("action=").substringBefore('&') })
        val (_, h) = f.calls.last()
        assertEquals("Bearer tok123", h["Authorization"])
        assertTrue(h.getValue("Cookie").contains("mac=00:1A:79:AA:BB:CC"))
        assertTrue(h.getValue("Cookie").contains("stb_lang=en"))
        assertTrue(h.getValue("User-Agent").contains("MAG"))
        assertTrue(h.containsKey("X-User-Agent"))
        assertNull(f.calls.first().second["Authorization"])
        assertTrue(f.calls.first().first.startsWith("$endpoint?type=stb&action=handshake"))
    }

    @Test fun readsChannelsLeniently() {
        val ch = client(Fake(fixtures)).channels()
        assertEquals(3, ch.size)
        assertEquals("7", ch[0].number)
        assertNull(ch[1].number)
        assertEquals("harbour.news", ch[0].xmltvId)
        assertEquals(49, ch[0].archiveHours)
        assertEquals("ffmpeg http://localhost/ch/101", ch[0].cmd)
    }

    @Test fun mapsToModelChannels() {
        val c = client(Fake(fixtures))
        val out = StalkerMapper.toChannels("st1", c.channels(), c.genres())
        assertEquals("st1:101", out[0].id.value)
        assertEquals(listOf("News"), out[0].groups)
        assertEquals(3, out[0].catchup?.windowDays)
        assertEquals("harbour.news", out[0].epgChannelId)
        assertNull(out[1].catchup)
        assertEquals(listOf("Sport"), out[1].groups)
        assertEquals(1, out[2].catchup?.windowDays)
        assertTrue(out[2].groups.isEmpty())
    }

    @Test fun createLinkStripsPlayerPrefix() {
        val f = Fake(fixtures)
        assertEquals("http://stream.example/live/101.ts?play_token=abc", client(f).createLink("ffmpeg http://localhost/ch/101"))
        assertTrue(f.calls.last().first.contains("action=create_link&cmd=ffmpeg+http%3A%2F%2Flocalhost%2Fch%2F101"))
        assertEquals("http://a/b", StalkerJson.stripPrefix("ffrt http://a/b"))
        assertEquals("http://a/b", StalkerJson.stripPrefix("http://a/b"))
    }

    @Test fun readsShortEpgAndProfile() {
        val c = client(Fake(fixtures))
        val epg = c.shortEpg("101")
        assertEquals(1, epg.size)
        assertEquals("Morning", epg[0].title)
        assertEquals(Instant.ofEpochSecond(1800003600), epg[0].end)
        assertEquals("Demo", c.getProfile().name)
    }

    @Test fun missingTokenFails() {
        val f = Fake(fixtures + ("handshake" to """{"js":{}}"""))
        assertFailsWith<IOException> { client(f).handshake() }
    }

    @Test fun unknownMacProfileIsNotRegistered() {
        kotlin.test.assertTrue(StalkerJson.profile("""{"js":{"name":"Demo","status":1}}""").registered)
        kotlin.test.assertTrue(StalkerJson.profile("""{"js":{"id":"42","name":"Demo"}}""").registered)
        kotlin.test.assertFalse(StalkerJson.profile("""{"js":{}}""").registered)
        kotlin.test.assertFalse(StalkerJson.profile("""{"js":[]}""").registered)
        kotlin.test.assertFalse(StalkerJson.profile("""{"js":{"id":null,"name":null}}""").registered)
        kotlin.test.assertFalse(StalkerJson.profile("""{"js":{"id":"0"}}""").registered)
    }
}
