package com.lordoftheepgs.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EpisodeLabelTest {
    @Test fun onscreenForms() {
        assertEquals("S9 E1", EpisodeLabel.of("S9E1"))
        assertEquals("S1 E5", EpisodeLabel.of("S01 E05"))
        assertEquals("S2 E3", EpisodeLabel.of("Season 2 Episode 3"))
        assertEquals("S12 E104", EpisodeLabel.of("s12e104"))
    }

    @Test fun xmltvNsIsZeroBased() {
        assertEquals("S9 E1", EpisodeLabel.of("8.0.0/1"))
        assertEquals("S1 E12", EpisodeLabel.of("0 . 11 . "))
        assertEquals("E4", EpisodeLabel.of(".3."))
    }

    @Test fun nothingUsable() {
        assertNull(EpisodeLabel.of(null))
        assertNull(EpisodeLabel.of(""))
        assertNull(EpisodeLabel.of("EP012345670012"))
        assertNull(EpisodeLabel.of(".."))
    }
}
