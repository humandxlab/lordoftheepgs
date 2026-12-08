package com.lordoftheepgs.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

class SeekStepsTest {
    @Test fun tapAndHoldSteps() {
        assertEquals(70_000, SeekSteps.target(60_000, 600_000, forward = true, held = false))
        assertEquals(90_000, SeekSteps.target(60_000, 600_000, forward = true, held = true))
        assertEquals(50_000, SeekSteps.target(60_000, 600_000, forward = false, held = false))
        assertEquals(30_000, SeekSteps.target(60_000, 600_000, forward = false, held = true))
    }

    @Test fun clampsToBounds() {
        assertEquals(0, SeekSteps.target(5_000, 600_000, forward = false, held = true))
        assertEquals(600_000, SeekSteps.target(590_000, 600_000, forward = true, held = true))
        assertEquals(40_000, SeekSteps.target(10_000, 0, forward = true, held = true))
    }

    @Test fun clockFormats() {
        assertEquals("0:00", SeekSteps.clock(-5))
        assertEquals("5:09", SeekSteps.clock(309_000))
        assertEquals("1:05:09", SeekSteps.clock(3_909_000))
    }
}
