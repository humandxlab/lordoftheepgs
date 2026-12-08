package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ChannelId
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MatchingTest {
    private fun ch(id: String, name: String, epg: String? = null) = Channel(ChannelId("s:$id"), name, null, epgChannelId = epg)
    private val guide = listOf(
        XmltvChannel("Harbour.News", listOf("Harbour News"), null),
        XmltvChannel("northline.east", listOf("Northline Sports East"), null),
        XmltvChannel("northline.west", listOf("Northline Sports West"), null),
        XmltvChannel("city.culture.plus1", listOf("City Culture +1"), null),
    )

    @Test fun exactIdJoinIgnoresCase() {
        val r = EpgMatcher.match(listOf(ch("7", "anything", "harbour.news")), guide)
        assertEquals("Harbour.News", r.exact[ChannelId("s:7")])
    }

    @Test fun sameNameAfterStrippingTagsIsSuggestedNotApplied() {
        val r = EpgMatcher.match(listOf(ch("24", "CA | Northline Sports East FHD")), guide)
        assertTrue(r.exact.isEmpty())
        val top = r.suggestions.getValue(ChannelId("s:24")).first()
        assertEquals("northline.east", top.xmltvId)
        assertEquals(MatchEvidence.SameName, top.evidence)
    }

    @Test fun keepsEastWestAndPlusOneApart() {
        assertEquals("northline sports west", EpgMatcher.normalise("US: Northline Sports West HD"))
        assertEquals("city culture plus1", EpgMatcher.normalise("City Culture +1 (backup)"))
        val r = EpgMatcher.match(listOf(ch("42", "City Culture")), guide)
        assertTrue(r.suggestions[ChannelId("s:42")]?.none { it.evidence == MatchEvidence.SameName } ?: true)
    }

    @Test fun collectorJoinsFillsMissingStopAndDropsOverlaps() {
        val channels = listOf(ch("7", "Harbour News", "harbour.news"), ch("7b", "Harbour News backup", "HARBOUR.NEWS"))
        val c = AiringCollector(channels)
        val t = { s: String -> Instant.parse("2026-12-09T${s}:00Z") }
        c.programme(XmltvProgramme("harbour.news", t("01:00"), null, "Harbour Tonight"))
        c.programme(XmltvProgramme("harbour.news", t("02:00"), t("02:30"), "Weather Desk"))
        c.programme(XmltvProgramme("harbour.news", t("02:15"), t("02:45"), "Overlap"))
        c.programme(XmltvProgramme("elsewhere", t("01:00"), t("02:00"), "Nobody"))
        val a = c.airings()
        val list = a.getValue(ChannelId("s:7"))
        assertEquals(listOf("Harbour Tonight", "Weather Desk"), list.map { it.title })
        assertEquals(t("02:00"), list[0].end)
        assertEquals(2, a.getValue(ChannelId("s:7b")).size)
        assertEquals(1, c.unjoinedProgrammes)
    }
}
