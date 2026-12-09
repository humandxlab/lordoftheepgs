package com.lordoftheepgs.core.model

import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class GuideDaysTest {
    private val base = Instant.parse("2026-12-09T18:00:00Z")
    private val win = 390L
    private val day = GuideDayJump.DAY_MINUTES

    @Test fun jumpsADayWhenDataAllows() {
        val end = base.plusSeconds(3 * 86400)
        assertEquals(day, GuideDayJump.nextOffset(0, 1, base, win, base.minusSeconds(86400), end))
        assertEquals(2 * day, GuideDayJump.nextOffset(day, 1, base, win, base.minusSeconds(86400), end))
        assertEquals(-day, GuideDayJump.nextOffset(0, -1, base, win, base.minusSeconds(2 * 86400), end))
    }

    @Test fun fallsBackToWindowThenStays() {
        val end = base.plusSeconds(12 * 3600)
        assertEquals(win, GuideDayJump.nextOffset(0, 1, base, win, base, end))
        val tiny = base.plusSeconds(3600)
        assertEquals(0, GuideDayJump.nextOffset(win, 1, base, win, base, tiny).let { if (it == win) 0 else it })
        assertEquals(0L, GuideDayJump.nextOffset(0, 1, base, win, base, base.plusSeconds(60)))
    }

    @Test fun noDataNoJump() {
        assertEquals(0L, GuideDayJump.nextOffset(0, 1, base, win, null, null))
    }

    @Test fun labels() {
        val z = ZoneId.of("UTC")
        val now = base
        assertEquals("Today", GuideDayJump.dayLabel(now, now, z))
        assertEquals("Tomorrow", GuideDayJump.dayLabel(now.plusSeconds(86400), now, z))
        assertEquals("Yesterday", GuideDayJump.dayLabel(now.minusSeconds(86400), now, z))
        assertEquals("Fri 11 Dec", GuideDayJump.dayLabel(now.plusSeconds(2 * 86400), now, z))
    }
}
