package com.lordoftheepgs.core.model

import com.lordoftheepgs.core.testing.Fixtures
import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** A7: the guide stays useful when listings fail, and one bad channel never blocks the rest. */
class PartialRefreshTest {
    private val lineup = Fixtures.lineup.map { it.id }.toSet()
    private val t812 = Instant.parse("2026-12-09T01:12:00Z")
    private val t830 = Instant.parse("2026-12-09T01:30:00Z")

    private fun previousGeneration(): Generation {
        val schedules = Fixtures.schedules()
        val coverage = schedules.mapValues { (id, airings) ->
            ChannelCoverage(id, airings, freshnessDeadline = Fixtures.now.plus(Duration.ofHours(12)), retainedCoverageEnd = airings.last().end)
        }.toMutableMap()
        // The last accepted 24 airing runs 8:00 to 8:30 p.m., fresh until 8:11 p.m.
        coverage[Fixtures.sportsEast.id] = ChannelCoverage(
            Fixtures.sportsEast.id,
            listOf(Fixtures.sportsEastPregame),
            freshnessDeadline = Instant.parse("2026-12-09T01:11:00Z"),
            retainedCoverageEnd = t830,
        )
        return Generation("gen-1", Fixtures.now, Fixtures.now, coverage)
    }

    private fun refresh(): PublishReport {
        val newOn7 = Airing("7-new", Fixtures.harbourNews.id, "Harbour Tonight: Special Report", Instant.parse("2026-12-09T01:00:00Z"), Instant.parse("2026-12-09T02:00:00Z"))
        val overlapA = Airing("24-a", Fixtures.sportsEast.id, "Overlap A", Instant.parse("2026-12-09T01:00:00Z"), Instant.parse("2026-12-09T02:00:00Z"))
        val overlapB = Airing("24-b", Fixtures.sportsEast.id, "Overlap B", Instant.parse("2026-12-09T01:30:00Z"), Instant.parse("2026-12-09T02:30:00Z"))
        val outsider = ChannelId("fixture:999")
        val stray = Airing("999-x", outsider, "Not in lineup", Instant.parse("2026-12-09T01:00:00Z"), Instant.parse("2026-12-09T02:00:00Z"))
        return GenerationPublisher.publish(
            previous = previousGeneration(),
            update = mapOf(Fixtures.harbourNews.id to listOf(newOn7), Fixtures.sportsEast.id to listOf(overlapA, overlapB), outsider to listOf(stray)),
            lineup = lineup,
            newId = "gen-2",
            fetchedAt = t812,
            now = t812,
            freshness = Duration.ofHours(12),
        )
    }

    @Test
    fun `valid channel publishes, overlapping channel is rejected, outsider is discarded`() {
        val report = refresh()
        assertEquals(setOf(Fixtures.harbourNews.id), report.acceptedChannels)
        assertTrue(Fixtures.sportsEast.id in report.rejectedChannels)
        assertEquals(setOf(ChannelId("fixture:999")), report.discardedChannels)
        assertTrue(ChannelId("fixture:999") !in report.generation.coverage)
    }

    @Test
    fun `at 8_12 channel 7 shows its update and 24 shows its prior title marked stale`() {
        val gen = refresh().generation
        val seven = GuideResolver.slotAt(gen.coverage[Fixtures.harbourNews.id], Fixtures.harbourNews.id, t812, t812)
        assertEquals("Harbour Tonight: Special Report", assertIs<Slot.Listed>(seven).airing.title)

        val twentyFour = GuideResolver.slotAt(gen.coverage[Fixtures.sportsEast.id], Fixtures.sportsEast.id, t812, t812)
        val listed = assertIs<Slot.Listed>(twentyFour)
        assertEquals("Pre-game Show", listed.airing.title)
        assertTrue(listed.stale)
    }

    @Test
    fun `at 8_30 channel 24 shows a gap`() {
        val gen = refresh().generation
        val slot = GuideResolver.slotAt(gen.coverage[Fixtures.sportsEast.id], Fixtures.sportsEast.id, t830, t830)
        assertEquals(t830, assertIs<Slot.Gap>(slot).start)
    }

    @Test
    fun `channel 42 is a gap throughout but still exists in the lineup`() {
        val gen = refresh().generation
        for (at in listOf(Fixtures.now, t812, t830)) {
            assertIs<Slot.Gap>(GuideResolver.slotAt(gen.coverage[Fixtures.cityCulture.id], Fixtures.cityCulture.id, at, at))
        }
        assertTrue(Fixtures.cityCulture.id in lineup)
    }
}
