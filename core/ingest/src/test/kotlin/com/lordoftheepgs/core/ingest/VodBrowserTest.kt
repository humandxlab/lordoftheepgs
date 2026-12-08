package com.lordoftheepgs.core.ingest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VodBrowserTest {
    private fun m(id: Long, name: String, rating: Double? = null, added: Long? = null, cats: List<String> = listOf("1")) =
        VodStream(id, name, null, rating, added, cats, "mkv")

    private fun s(id: Long, name: String, cats: List<String> = listOf("1")) =
        Series(id, name, null, null, null, null, null, cats)

    private fun ep(id: Long, season: Int, n: Int) = Episode(id, season, n, "E$n", "mkv", null, null, null)

    private val info = SeriesInfo(
        listOf(Season(1, null, null), Season(2, null, null)),
        mapOf(1 to listOf(ep(11, 1, 1), ep(12, 1, 2), ep(13, 1, 3)), 2 to listOf(ep(21, 2, 1), ep(22, 2, 2))),
    )

    @Test fun filtersByCategory() {
        val l = listOf(m(1, "A", cats = listOf("1")), m(2, "B", cats = listOf("2", "1")), m(3, "C", cats = listOf("3")))
        assertEquals(listOf(1L, 2L), VodBrowser.moviesIn(l, "1").map { it.streamId })
        assertEquals(3, VodBrowser.moviesIn(l, null).size)
        assertEquals(setOf("1", "2", "3"), VodBrowser.movieCategoryIds(l))
        assertEquals(listOf("2"), VodBrowser.categoriesWithTitles(listOf(VodCategory("2", "x"), VodCategory("9", "y")), setOf("2")).map { it.id })
    }

    @Test fun searchIgnoresCaseAndDiacritics() {
        val l = listOf(m(1, "Amélie"), m(2, "Léon"), m(3, "Alien"))
        assertEquals(listOf(1L), VodBrowser.searchMovies("AMELIE", l).map { it.streamId })
        assertEquals(listOf(2L), VodBrowser.searchMovies("leon", l).map { it.streamId })
        assertEquals(listOf(1L), VodBrowser.searchSeries("éL", listOf(s(1, "Hotel"), s(2, "Zed"))).map { it.seriesId })
        assertEquals(3, VodBrowser.searchMovies("  ", l).size)
    }

    @Test fun sorting() {
        val l = listOf(m(1, "Beta", 5.0, 100), m(2, "alpha", 9.0, 50), m(3, "Émile", null, null))
        assertEquals(listOf(1L, 2L, 3L), VodBrowser.sortMovies(l, VodSort.RecentlyAdded).map { it.streamId })
        assertEquals(listOf(2L, 1L, 3L), VodBrowser.sortMovies(l, VodSort.AtoZ).map { it.streamId })
        assertEquals(listOf(2L, 1L, 3L), VodBrowser.sortMovies(l, VodSort.Rating).map { it.streamId })
        assertEquals(listOf(2L, 1L), VodBrowser.sortSeries(listOf(s(1, "b"), s(2, "a")), VodSort.AtoZ).map { it.seriesId })
    }

    @Test fun continueWatching() {
        val movies = listOf(m(1, "One"), m(2, "Two"), m(3, "Three"))
        val eps = mapOf(11L to EpisodeRef(s(9, "Show"), ep(11, 1, 1)))
        val entries = listOf(
            WatchEntry(ResumePoint("movie:1", 10_000, 100_000), 1000),
            WatchEntry(ResumePoint("movie:2", 96_000, 100_000), 5000),
            WatchEntry(ResumePoint("episode:11", 50_000, 100_000), 3000),
            WatchEntry(ResumePoint("movie:3", 0, 100_000), 4000),
            WatchEntry(ResumePoint("movie:99", 5_000, 100_000), 6000),
        )
        val out = VodBrowser.continueWatching(entries, movies, eps)
        assertEquals(listOf(3000L, 1000L), out.map { it.lastWatchedMs })
        assertEquals(true, out[0] is ContinueItem.EpisodeItem)
    }

    @Test fun nextEpisode() {
        assertEquals(13L, VodBrowser.nextEpisode(info, ep(12, 1, 2))!!.id)
        assertEquals(21L, VodBrowser.nextEpisode(info, ep(13, 1, 3))!!.id)
        assertNull(VodBrowser.nextEpisode(info, ep(22, 2, 2)))
    }

    @Test fun episodeToPlay() {
        assertEquals(11L, VodBrowser.episodeToPlay(info, emptyMap())!!.id)
        val finished3 = mapOf(13L to ResumePoint("episode:13", 99, 100))
        assertEquals(21L, VodBrowser.episodeToPlay(info, finished3)!!.id)
        val partial = finished3 + (12L to ResumePoint("episode:12", 50, 100))
        assertEquals(12L, VodBrowser.episodeToPlay(info, partial)!!.id)
    }
}
