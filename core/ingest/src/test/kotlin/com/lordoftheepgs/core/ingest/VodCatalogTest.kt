package com.lordoftheepgs.core.ingest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VodCatalogTest {
    private val catalog = VodCatalog(
        movieCategories = listOf(VodCategory("1", "Action")),
        seriesCategories = listOf(VodCategory("9", "Drama \"x\"")),
        movies = listOf(
            VodStream(5, "Heat", "http://i/h.png", 4.5, 1700000000, listOf("1", "2"), "mkv"),
            VodStream(6, "Bare", null, null, null, emptyList(), null),
        ),
        series = listOf(Series(3, "Show", "c", "p", "g", 3.0, 99, listOf("9"))),
    )

    @Test fun roundTrip() {
        val (back, at) = VodCatalogCodec.decode(VodCatalogCodec.encode(catalog, 1234))!!
        assertEquals(catalog, back)
        assertEquals(1234, at)
    }

    @Test fun badDataIsNull() {
        assertNull(VodCatalogCodec.decode("nope"))
        assertNull(VodCatalogCodec.decode("{\"v\":99,\"fetchedAt\":1}"))
        assertNull(VodCatalogCodec.decode("{\"v\":1}"))
    }

    @Test fun ttl() {
        val h = 3_600_000L
        assertTrue(VodCachePolicy.isFresh(0, 6 * h))
        assertFalse(VodCachePolicy.isFresh(0, 6 * h + 1))
        assertFalse(VodCachePolicy.isFresh(10, 5))
    }

    @Test fun progressMapping() {
        val e = VodProgress.entry("movie:7", -5, 100, 42)
        assertEquals(0, e.point.positionMs)
        assertEquals(42, e.lastWatchedMs)
        assertEquals(7L, VodProgress.movieId("movie:7"))
        assertNull(VodProgress.movieId("episode:7"))
        assertEquals(7L, VodProgress.episodeId("episode:7"))
        assertNull(VodProgress.episodeId("episode:x"))
    }
}
