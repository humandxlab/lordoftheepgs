package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.ChannelId
import java.io.IOException
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SourceSyncTest {
    private val now = Instant.parse("2026-12-09T01:10:00Z")
    private val account = XtreamAccount("provider.example", "u", "p")
    private val urls = XtreamUrls(account)

    private val guideXml = """
        <tv>
          <channel id="harbour.news"><display-name>Harbour News</display-name></channel>
          <channel id="northline.east"><display-name>Northline Sports East</display-name></channel>
          <programme start="20261209010000 +0000" stop="20261209020000 +0000" channel="harbour.news"><title>Harbour Tonight</title></programme>
          <programme start="20261209010000 +0000" stop="20261209013000 +0000" channel="northline.east"><title>Pre-game Show</title></programme>
        </tv>
    """.trimIndent()

    private fun xtreamResponses(guide: String? = guideXml, auth: Int = 1) = mapOf(
        urls.playerApi() to """{"user_info":{"auth":$auth,"allowed_output_formats":["m3u8","ts"]},"server_info":{"timezone":"America/Toronto"}}""",
        urls.playerApi("get_live_categories") to """[{"category_id":"1","category_name":"CA | News"},{"category_id":"2","category_name":"Sports"}]""",
        urls.playerApi("get_live_streams") to """[
            {"num":7,"name":"CA | Harbour News FHD","stream_id":7,"epg_channel_id":"harbour.news","category_id":"1","tv_archive":1,"tv_archive_duration":3},
            {"num":24,"name":"Northline Sports East HD","stream_id":24,"epg_channel_id":"","category_id":"2"},
            {"num":99,"name":"Late Night Adult","stream_id":99,"category_id":"2"}
        ]""",
    ) + (guide?.let { mapOf(urls.xmltv() to it) } ?: emptyMap())

    private fun fetcher(map: Map<String, String>) = HttpFetcher { url -> (map[url] ?: throw IOException("404")).byteInputStream() }

    @Test fun xtreamSyncAppliesRulesMatchesAndPublishes() {
        val sync = SourceSync(fetcher(xtreamResponses())) { now }
        val out = sync.sync(
            SourceInput.Xtream("xt", account),
            rules = listOf(Rule.CleanNames(), Rule.ContentFilter(listOf("adult"))),
            epgOverrides = emptyMap(),
            previous = null,
        )
        val harbour = out.channels.first { it.channel.id == ChannelId("xt:7") }
        assertEquals("Harbour News", harbour.channel.name)
        assertEquals("CA | Harbour News FHD", harbour.providerName)
        assertEquals("http://provider.example/live/u/p/7.ts", harbour.streamUrl)
        assertEquals("Content filter: adult", out.channels.first { it.channel.id == ChannelId("xt:99") }.hiddenReason)
        // 24 has no guide ID: it gets a confirmed-by-user suggestion, not a silent join.
        assertEquals("northline.east", out.matches.suggestions.getValue(ChannelId("xt:24")).first().xmltvId)
        val publish = assertNotNull(out.publish)
        assertEquals(setOf(ChannelId("xt:7")), publish.acceptedChannels)
        assertTrue(out.guides.single().error == null)
    }

    @Test fun confirmedOverrideJoinsTheGuide() {
        val sync = SourceSync(fetcher(xtreamResponses())) { now }
        val out = sync.sync(SourceInput.Xtream("xt", account), emptyList(), mapOf(ChannelId("xt:24") to "northline.east"), null)
        assertTrue(ChannelId("xt:24") in assertNotNull(out.publish).acceptedChannels)
    }

    @Test fun guideOutageKeepsTheLastGoodGeneration() {
        val sync = SourceSync(fetcher(xtreamResponses(guide = null))) { now }
        val out = sync.sync(SourceInput.Xtream("xt", account), emptyList(), emptyMap(), null)
        assertNull(out.publish)
        assertEquals("IOException", out.guides.single().error)
        assertEquals(3, out.channels.size)
    }

    @Test fun rejectedLoginFails() {
        val sync = SourceSync(fetcher(xtreamResponses(auth = 0))) { now }
        assertFailsWith<LoginRejected> { sync.sync(SourceInput.Xtream("xt", account), emptyList(), emptyMap(), null) }
    }

    @Test fun m3uSyncUsesHeaderGuide() {
        val m3u = """
            #EXTM3U url-tvg="http://guide.example/g.xml"
            #EXTINF:-1 tvg-id="harbour.news" group-title="News",Harbour News
            http://cdn.example/s/7.ts
        """.trimIndent()
        val sync = SourceSync(fetcher(mapOf("http://pl.example/list.m3u" to m3u, "http://guide.example/g.xml" to guideXml))) { now }
        val out = sync.sync(SourceInput.M3u("m3", "http://pl.example/list.m3u"), emptyList(), emptyMap(), null)
        assertEquals("m3:7", out.channels.single().channel.id.value)
        assertEquals(setOf(ChannelId("m3:7")), assertNotNull(out.publish).acceptedChannels)
    }
}
