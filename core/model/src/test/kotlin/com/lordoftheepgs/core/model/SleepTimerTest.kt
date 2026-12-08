package com.lordoftheepgs.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SleepTimerTest {
    @Test fun remainingCountsDown() {
        val t = SleepTimer(30, 1_000)
        assertEquals(30 * 60_000L, t.remaining(1_000))
        assertEquals(29 * 60_000L, t.remaining(1_000 + 60_000))
        assertEquals(0L, t.remaining(10_000_000))
    }

    @Test fun warnsInLastMinute() {
        val t = SleepTimer(5, 0)
        assertFalse(t.warning(5 * 60_000L - 60_001))
        assertTrue(t.warning(5 * 60_000L - 60_000))
        assertTrue(t.warning(5 * 60_000L - 1))
        assertFalse(t.warning(5 * 60_000L))
        assertTrue(t.expired(5 * 60_000L))
    }

    @Test fun extendMovesEnd() {
        val t = SleepTimer(1, 0).extend(15)
        assertEquals(16 * 60_000L, t.remaining(0))
        assertFalse(t.warning(0))
    }
}
