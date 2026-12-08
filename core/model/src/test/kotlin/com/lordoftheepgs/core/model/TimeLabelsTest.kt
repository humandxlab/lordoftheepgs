package com.lordoftheepgs.core.model

import com.lordoftheepgs.core.testing.Fixtures
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** A4 and A9: local labels, midnight and daylight-saving boundaries in Toronto. */
class TimeLabelsTest {
    private val zone = Fixtures.toronto

    @Test
    fun `injected now reads 8_10 PM`() {
        assertEquals("8:10 PM", TimeLabels.clock(Fixtures.now, zone))
    }

    @Test
    fun `friday jump lands on 8_10 PM`() {
        assertEquals("8:10 PM", TimeLabels.clock(Instant.parse("2026-12-12T01:10:00Z"), zone))
    }

    @Test
    fun `midnight rolls over`() {
        assertEquals("12:00 AM", TimeLabels.clock(Instant.parse("2026-12-09T05:00:00Z"), zone))
    }

    @Test
    fun `fall back shows two distinct 1_30 AM labels`() {
        val first = Instant.parse("2026-11-01T05:30:00Z")
        val second = Instant.parse("2026-11-01T06:30:00Z")
        assertEquals("1:30 AM", TimeLabels.clock(first, zone))
        assertEquals("1:30 AM", TimeLabels.clock(second, zone))
        assertNotEquals(TimeLabels.clockWithZone(first, zone), TimeLabels.clockWithZone(second, zone))
    }

    @Test
    fun `spring forward skips 2 AM`() {
        assertEquals("1:59 AM", TimeLabels.clock(Instant.parse("2026-03-08T06:59:00Z"), zone))
        assertEquals("3:00 AM", TimeLabels.clock(Instant.parse("2026-03-08T07:00:00Z"), zone))
    }
}
