package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ChannelId
import java.io.IOException
import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SourceOptionsTest {
    private val start = Instant.parse("2026-12-09T10:00:00Z")
    private val ch = ChannelId("s:1")
    private val airing = Airing("s:1@${start.epochSecond}", ch, "News", start, start.plusSeconds(3600))

    @Test fun guideShiftMovesStartEndAndId() {
        val out = GuideShift.shift(mapOf(ch to listOf(airing)), 2).getValue(ch).single()
        assertEquals(start.plus(Duration.ofHours(2)), out.start)
        assertEquals(start.plus(Duration.ofHours(3)), out.end)
        assertEquals("s:1@${out.start.epochSecond}", out.id)
    }

    @Test fun guideShiftClampsAndZeroIsIdentity() {
        val m = mapOf(ch to listOf(airing))
        assertEquals(m, GuideShift.shift(m, 0))
        assertEquals(start.minus(Duration.ofHours(12)), GuideShift.shift(m, -40).getValue(ch).single().start)
    }

    @Test fun catchupTypeFromCodeFallsBackToAuto() {
        assertEquals(CatchupType.Flussonic, CatchupType.fromCode("Flussonic"))
        assertEquals(CatchupType.Auto, CatchupType.fromCode("nonsense"))
        assertEquals(CatchupType.Auto, CatchupType.fromCode(null))
    }

    @Test fun typeOverridesPlaylistMode() {
        val c = M3uCatchup("default", 3, "?x=1")
        assertEquals(c, CatchupOptions.override(c, CatchupType.Auto))
        assertEquals("shift", CatchupOptions.override(c, CatchupType.Shift)?.mode)
        assertEquals(null, CatchupOptions.override(null, CatchupType.Shift))
        assertEquals(null, CatchupOptions.forLiveUrl(3, CatchupType.Auto))
        assertEquals("flussonic", CatchupOptions.forLiveUrl(3, CatchupType.Flussonic)?.mode)
    }

    @Test fun offsetShiftsTheSpanAskedFromTheArchive() {
        val now = start.plus(Duration.ofHours(5))
        val builder = CatchupOptions.withOffset(
            CatchupResolver.m3u("http://h/live/a", M3uCatchup("shift", 3, null)), 1,
        )
        val url = assertIs<CatchupResult.Url>(builder.build(start, start.plusSeconds(3600), now)).url
        assertTrue("utc=${start.plus(Duration.ofHours(1)).epochSecond}" in url, url)
        val plain = assertIs<CatchupResult.Url>(
            CatchupOptions.withOffset(CatchupResolver.m3u("http://h/live/a", M3uCatchup("shift", 3, null)), 0).build(start, start.plusSeconds(3600), now),
        ).url
        assertTrue("utc=${start.epochSecond}" in plain, plain)
    }

    private fun c(id: String, name: String, vararg g: String) = Channel(ChannelId("s:$id"), name, null, g.toList())

    @Test fun channelOrderSwapsIntoOccupiedSlots() {
        val lineup = listOf(c("1", "A", "X"), c("2", "B", "Y"), c("3", "C", "X"), c("4", "D", "X"))
        val r = RuleEngine.apply(lineup, listOf(Rule.ChannelOrder(listOf(ChannelId("s:4"), ChannelId("s:1"), ChannelId("s:3")))))
        assertEquals(listOf("4", "2", "1", "3"), r.visible.map { it.id.value.substringAfter(':') })
    }

    @Test fun anyOfSelectorHidesAndGroupsASelection() {
        val lineup = listOf(c("1", "A", "X"), c("2", "B", "X"), c("3", "C", "X"))
        val ids = setOf(ChannelId("s:1"), ChannelId("s:3"))
        val hidden = RuleEngine.apply(lineup, listOf(Rule.Hide(Selector.AnyOf(ids))))
        assertEquals(listOf("B"), hidden.visible.map { it.name })
        val grouped = RuleEngine.apply(lineup, listOf(Rule.CrossList(Selector.AnyOf(ids), "Mine")))
        assertEquals(listOf("A", "C"), grouped.visible.filter { "Mine" in it.groups }.map { it.name })
    }

    @Test fun cleanNamesStripsCustomPrefixesAndSuffixes() {
        val rule = Rule.CleanNames(false, false, listOf("UK -"), listOf("[backup]"))
        val r = RuleEngine.apply(listOf(c("1", "UK - Harbour News [Backup]", "X")), listOf(rule))
        assertEquals("Harbour News", r.visible.single().name)
        assertEquals("Harbour News", RuleEngine.cleanName("uk - Harbour News", false, false, listOf("UK -"), emptyList()))
    }

    @Test fun newRulesAndSelectorsSurviveTheCodec() {
        val rules = listOf(
            Rule.ChannelOrder(listOf(ChannelId("s:2"), ChannelId("s:1"))),
            Rule.Hide(Selector.AnyOf(setOf(ChannelId("s:1"), ChannelId("s:2"))), "Hidden by you"),
            Rule.CleanNames(false, false, listOf("UK -"), listOf("(b)")),
            Rule.CleanNames(),
        )
        rules.forEach { assertEquals(it, RuleCodec.decode(RuleCodec.encode(it))) }
    }

    @Test fun backupRemapsNewSelectors() {
        val map = mapOf("old" to "new")
        val r = BackupRemap.rule(Rule.Hide(Selector.AnyOf(setOf(ChannelId("old:1")))), map) as Rule.Hide
        assertEquals(Selector.AnyOf(setOf(ChannelId("new:1"))), r.selector)
        assertEquals(Rule.ChannelOrder(listOf(ChannelId("new:1"))), BackupRemap.rule(Rule.ChannelOrder(listOf(ChannelId("old:1"))), map))
    }

    @Test fun syncShiftsTheGuideAndReportsXmltvChannels() {
        val account = XtreamAccount("provider.example", "u", "p")
        val urls = XtreamUrls(account)
        val guide = """<tv><channel id="a.b"><display-name>Alpha</display-name></channel>
            <programme start="20261209010000 +0000" stop="20261209020000 +0000" channel="a.b"><title>Show</title></programme></tv>"""
        val map = mapOf(
            urls.playerApi() to """{"user_info":{"auth":1,"allowed_output_formats":["ts"]},"server_info":{}}""",
            urls.playerApi("get_live_categories") to """[{"category_id":"1","category_name":"News"}]""",
            urls.playerApi("get_live_streams") to """[{"num":1,"name":"Alpha","stream_id":1,"epg_channel_id":"a.b","category_id":"1"}]""",
            urls.xmltv() to guide,
        )
        val now = Instant.parse("2026-12-09T01:10:00Z")
        val sync = SourceSync(HttpFetcher { u -> (map[u] ?: throw IOException("404")).byteInputStream() }) { now }
        val out = sync.sync(SourceInput.Xtream("s", account), emptyList(), emptyMap(), null, options = SourceOptions(timeShiftHours = 2))
        assertEquals(listOf("a.b"), out.xmltvChannels.map { it.id })
        val a = out.publish!!.generation.coverage.getValue(ChannelId("s:1")).airings.single()
        assertEquals(Instant.parse("2026-12-09T03:00:00Z"), a.start)
    }
}
