package com.lordoftheepgs.feature.guide

import com.lordoftheepgs.core.testing.Fixtures
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class GuideLayoutTest {
    private val window = GuideWindow.around(Fixtures.now)

    @Test
    fun `window starts at 7_30 PM and spans two hours`() {
        assertEquals(Instant.parse("2026-12-09T00:30:00Z"), window.start)
        assertEquals(120, window.minutes)
    }

    @Test
    fun `a channel with no listings is one gap across the window`() {
        val cells = GuideLayout.row(Fixtures.cityCulture.id, emptyList(), window)
        assertEquals(1, cells.size)
        assertIs<GuideCell.Gap>(cells.single())
    }

    @Test
    fun `cells tile the window exactly`() {
        val airings = Fixtures.schedules().getValue(Fixtures.harbourNews.id)
        val cells = GuideLayout.row(Fixtures.harbourNews.id, airings, window)
        assertEquals(window.start, cells.first().start)
        assertEquals(window.end, cells.last().end)
        cells.zipWithNext().forEach { (a, b) -> assertEquals(a.end, b.start) }
    }
}
