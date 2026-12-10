package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.ChannelId
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShortEpgTest {
    private val t0 = Instant.ofEpochSecond(1_800_000_000)

    @Test fun idsSplit() {
        assertEquals(42L, ShortEpg.streamId(ChannelId("src-1:42")))
        assertEquals("src-1", ShortEpg.sourceId(ChannelId("src-1:42")))
        assertNull(ShortEpg.streamId(ChannelId("src-1:abc")))
    }

    @Test fun airingsSortedAndClean() {
        val ch = ChannelId("s:7")
        val list = listOf(
            XtreamShortEpg("Later", null, t0.plusSeconds(3600), t0.plusSeconds(7200)),
            XtreamShortEpg("First", " Desc ", t0, t0.plusSeconds(3600)),
            XtreamShortEpg("Overlap", null, t0.plusSeconds(1800), t0.plusSeconds(5400)),
            XtreamShortEpg("Broken", null, t0, t0),
        )
        val a = ShortEpg.airings(ch, list)
        assertEquals(listOf("First", "Later"), a.map { it.title })
        assertEquals("Desc", a[0].description)
        assertEquals(ch, a[0].channelId)
    }

    @Test fun cacheWindow() {
        assertTrue(ShortEpg.isFresh(t0, t0.plusSeconds(14 * 60)))
        assertFalse(ShortEpg.isFresh(t0, t0.plusSeconds(16 * 60)))
    }
}
