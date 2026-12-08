package com.lordoftheepgs.core.model

import com.lordoftheepgs.core.testing.Fixtures
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** A5 and A8: last channel, failed tunes and out-of-order results. */
class TuneArbiterTest {
    private val seven = Fixtures.harbourNews.id
    private val twentyFour = Fixtures.sportsEast.id
    private val sixtySeven = Fixtures.testChannel.id
    private val oneTwentyFour = Fixtures.sportsWest.id

    @Test
    fun `last channel returns to the previous successful station`() {
        val arbiter = TuneArbiter(seven)
        val token = arbiter.request(twentyFour)
        arbiter.onResult(token, twentyFour, success = true)
        assertEquals(twentyFour, arbiter.playing)
        assertEquals(seven, arbiter.lastChannel())
    }

    @Test
    fun `a failed tune names the channel and keeps the previous one playing`() {
        val arbiter = TuneArbiter(seven)
        val token = arbiter.request(sixtySeven)
        arbiter.onResult(token, sixtySeven, success = false)
        assertEquals(seven, arbiter.playing)
        assertEquals(sixtySeven, arbiter.lastFailure)
    }

    @Test
    fun `a superseded slow tune never changes playback`() {
        val arbiter = TuneArbiter(seven)
        val slow = arbiter.request(oneTwentyFour)
        val fast = arbiter.request(twentyFour)
        arbiter.onResult(fast, twentyFour, success = true)
        assertFalse(arbiter.onResult(slow, oneTwentyFour, success = true))
        assertEquals(twentyFour, arbiter.playing)
    }

    @Test
    fun `when the newer request fails, the original channel stays current`() {
        val arbiter = TuneArbiter(seven)
        val slow = arbiter.request(oneTwentyFour)
        val newer = arbiter.request(sixtySeven)
        assertFalse(arbiter.onResult(slow, oneTwentyFour, success = true))
        arbiter.onResult(newer, sixtySeven, success = false)
        assertEquals(seven, arbiter.playing)
    }
}
