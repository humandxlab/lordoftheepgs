package com.lordoftheepgs.core.model

import com.lordoftheepgs.core.testing.Fixtures
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs

class GuideResolverTest {
    private val coverage = Fixtures.schedules()[Fixtures.harbourNews.id]!!.let {
        ChannelCoverage(Fixtures.harbourNews.id, it, Fixtures.now.plus(Duration.ofHours(12)), it.last().end)
    }

    @Test
    fun `now resolves to the covering airing, not stale`() {
        val slot = assertIs<Slot.Listed>(GuideResolver.slotAt(coverage, Fixtures.harbourNews.id, Fixtures.now, Fixtures.now))
        assertEquals("Harbour Tonight", slot.airing.title)
        assertFalse(slot.stale)
    }

    @Test
    fun `airings are half open, so the end instant belongs to the next airing`() {
        val slot = assertIs<Slot.Listed>(GuideResolver.slotAt(coverage, Fixtures.harbourNews.id, Fixtures.harbourTonight.end, Fixtures.now))
        assertEquals("Weather Desk", slot.airing.title)
    }

    @Test
    fun `channel ids must be namespaced`() {
        assertFailsWith<IllegalArgumentException> { ChannelId("7") }
    }
}
