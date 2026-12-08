package com.lordoftheepgs.core.testing

import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FixturesTest {
    @Test
    fun `normal schedules cover 96 hours past now without overlaps`() {
        val horizon = Fixtures.now.plus(Duration.ofHours(96))
        for ((channelId, airings) in Fixtures.schedules()) {
            assertTrue(airings.zipWithNext().none { (a, b) -> a.overlaps(b) }, "overlap on $channelId")
            assertEquals(horizon, airings.last().end, "horizon on $channelId")
        }
    }

    @Test
    fun `city culture has no listings`() {
        assertTrue(Fixtures.cityCulture.id !in Fixtures.schedules())
    }
}
