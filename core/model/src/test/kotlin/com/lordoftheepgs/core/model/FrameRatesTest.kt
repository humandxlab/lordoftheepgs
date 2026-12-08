package com.lordoftheepgs.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FrameRatesTest {
    private val modes = listOf(
        DisplayModeInfo(1, 1920, 1080, 60f),
        DisplayModeInfo(2, 1920, 1080, 50f),
        DisplayModeInfo(3, 1920, 1080, 24f),
        DisplayModeInfo(4, 3840, 2160, 30f),
        DisplayModeInfo(5, 1920, 1080, 120f),
    )
    private val cur = modes[0]

    @Test fun exactAndFilm() {
        assertEquals(3, FrameRates.bestMode(modes, 24f, cur)?.id)
        assertEquals(3, FrameRates.bestMode(modes, 23.976f, cur)?.id)
        assertEquals(2, FrameRates.bestMode(modes, 25f, cur)?.id)
    }

    @Test fun lowestMultipleWins() {
        assertEquals(1, FrameRates.bestMode(modes, 30f, cur)?.id)
        assertEquals(1, FrameRates.bestMode(modes, 59.94f, cur)?.id)
    }

    @Test fun sameResolutionOnly() {
        assertNull(FrameRates.bestMode(modes.filter { it.id != 3 && it.id != 1 && it.id != 5 && it.id != 2 }, 30f, cur))
    }

    @Test fun noFit() {
        assertNull(FrameRates.bestMode(modes, 29f, cur))
        assertNull(FrameRates.bestMode(modes, 0f, cur))
        assertNull(FrameRates.bestMode(emptyList(), 24f))
    }
}
