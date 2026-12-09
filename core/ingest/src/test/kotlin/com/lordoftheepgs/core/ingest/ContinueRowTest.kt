package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.ChannelId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ContinueRowTest {
    private fun ch(id: String, at: Long) = RecentChannel(ChannelId("s:$id"), id, null, null, at)
    private fun movie(id: Long, at: Long) = ContinueItem.MovieItem(
        VodStream(id, "m$id", null, null, null, emptyList(), null),
        ResumePoint(VodBrowser.movieContentId(id), 600_000, 6_000_000), at,
    )
    private fun ep(series: Long, id: Long, at: Long) = ContinueItem.EpisodeItem(
        EpisodeRef(
            Series(series, "s$series", null, null, null, null, null, emptyList()),
            Episode(id, 1, 1, "e$id", null, null, null, null),
        ),
        ResumePoint(VodBrowser.episodeContentId(id), 300_000, 3_000_000), at,
    )
    private fun rec(id: String, pos: Long, at: Long) = RecordingResume(id, id, "c", pos, 1_000_000, at)

    @Test fun newestFirstAcrossKinds() {
        val r = ContinueRow.merge(listOf(ch("a", 10), ch("b", 40)), listOf(movie(1, 30)), listOf(rec("r", 1000, 20)))
        assertEquals(listOf("ch:s:b", "mv:1", "rec:r", "ch:s:a"), r.map { it.key })
    }

    @Test fun dedupesChannelsAndSeries() {
        val r = ContinueRow.merge(
            listOf(ch("a", 10), ch("a", 50)),
            listOf(ep(7, 1, 20), ep(7, 2, 60)),
            emptyList(),
        )
        assertEquals(listOf("ep:2", "ch:s:a"), r.map { it.key })
        assertEquals(50, r.last().atMs)
    }

    @Test fun dropsFinishedAndUnstartedRecordings() {
        val r = ContinueRow.merge(emptyList(), emptyList(), listOf(rec("done", 990_000, 5), rec("new", 0, 6), rec("ok", 500_000, 7)))
        assertEquals(listOf("rec:ok"), r.map { it.key })
        assertEquals(0.5f, r.single().progress)
    }

    @Test fun cappedAtTwenty() {
        val r = ContinueRow.merge((1..30).map { ch("c$it", it.toLong()) }, emptyList(), emptyList())
        assertEquals(20, r.size)
        assertEquals("ch:s:c30", r.first().key)
        assertTrue(r.none { it.progress != null })
    }
}
