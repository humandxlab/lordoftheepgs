package com.lordoftheepgs.core.ingest

import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class XtreamTest {
    private val account = XtreamAccount("provider.example:8080/player_api.php", "user one", "p&ss")

    @Test fun normalisesServerAndEncodesCredentials() {
        assertEquals("http://provider.example:8080", account.baseUrl)
        val urls = XtreamUrls(account)
        assertEquals("http://provider.example:8080/player_api.php?username=user+one&password=p%26ss&action=get_live_streams", urls.playerApi("get_live_streams"))
        assertEquals("http://provider.example:8080/live/user+one/p%26ss/1007.ts", urls.live(1007))
    }

    @Test fun neverPrintsThePassword() {
        assertFalse(account.toString().contains("p&ss"))
    }

    @Test fun buildsTimeshiftInServerTime() {
        val url = XtreamUrls(account).timeshift(1007, Instant.parse("2026-12-09T01:00:00Z"), 60, ZoneId.of("America/Toronto"))
        assertEquals("http://provider.example:8080/timeshift/user+one/p%26ss/60/2026-12-08:20-00/1007.ts", url)
    }

    @Test fun readsLoginWithStringNumbers() {
        val info = XtreamJson.accountInfo("""{"user_info":{"auth":1,"status":"Active","exp_date":"1798761600","max_connections":"2","active_cons":"0","allowed_output_formats":["m3u8","ts"]},"server_info":{"timezone":"America/Toronto"}}""")
        assertTrue(info.authenticated)
        assertEquals(2, info.maxConnections)
        assertEquals(listOf("m3u8", "ts"), info.allowedFormats)
        assertEquals(ZoneId.of("America/Toronto"), info.serverTimezone)
    }

    @Test fun readsStreamsCategoriesAndArchive() {
        val streams = XtreamJson.liveStreams("""[
            {"num":7,"name":"CA | Harbour News HD","stream_id":"1007","stream_icon":"http://logo/7.png","epg_channel_id":"harbour.news","category_id":"10","tv_archive":1,"tv_archive_duration":"3"},
            {"num":"0","name":"No Number","stream_id":1099,"epg_channel_id":null,"category_ids":[11,10],"tv_archive":0}
        ]""")
        assertEquals(3, streams[0].archiveDays)
        assertEquals("7", streams[0].number)
        assertEquals(null, streams[1].number)
        assertEquals(listOf("11", "10"), streams[1].categoryIds)
        val cats = XtreamJson.categories("""[{"category_id":"10","category_name":"CA | News"},{"category_id":"11","category_name":"Local"}]""")
        val channels = LineupMapper.fromXtream("xt1", streams, cats)
        assertEquals("xt1:1007", channels[0].id.value)
        assertEquals(listOf("CA | News"), channels[0].groups)
        assertEquals(3, channels[0].catchup?.windowDays)
        assertEquals(listOf("Local", "CA | News"), channels[1].groups)
    }

    @Test fun decodesShortEpg() {
        val epg = XtreamJson.shortEpg("""{"epg_listings":[{"title":"SGFyYm91ciBUb25pZ2h0","description":"TG9jYWwgbmV3cw==","start_timestamp":"1796778000","stop_timestamp":"1796781600"}]}""")
        assertEquals("Harbour Tonight", epg.single().title)
        assertEquals("Local news", epg.single().description)
    }

    @Test fun clientUsesTheFetcher() {
        val responses = mapOf(
            XtreamUrls(account).playerApi("get_live_categories") to """[{"category_id":"1","category_name":"News"}]""",
        )
        val client = XtreamClient(account) { url -> (responses[url] ?: error("unexpected $url")).byteInputStream() }
        assertEquals("News", client.liveCategories().single().name)
    }
}
