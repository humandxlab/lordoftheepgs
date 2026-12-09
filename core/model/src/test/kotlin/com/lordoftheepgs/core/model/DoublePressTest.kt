package com.lordoftheepgs.core.model

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DoublePressTest {
    @Test fun twoWithinWindow() {
        val d = DoublePress(600)
        assertFalse(d.onPress(1_000))
        assertTrue(d.onPress(1_500))
    }

    @Test fun tooSlowStartsOver() {
        val d = DoublePress(600)
        assertFalse(d.onPress(1_000))
        assertFalse(d.onPress(1_700))
        assertTrue(d.onPress(2_000))
    }

    @Test fun thirdPressDoesNotTrigger() {
        val d = DoublePress(600)
        d.onPress(0); assertTrue(d.onPress(100))
        assertFalse(d.onPress(200))
    }
}
