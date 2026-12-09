package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.ChannelId

/** A live channel watched recently. */
data class RecentChannel(
    val id: ChannelId,
    val name: String,
    val number: String?,
    val logoUrl: String?,
    val watchedMs: Long,
)

/** Where the viewer stopped in a recording. */
data class RecordingResume(
    val recordingId: String,
    val title: String,
    val channelName: String,
    val positionMs: Long,
    val durationMs: Long,
    val lastWatchedMs: Long,
)

/** One card of the unified Continue row. [atMs] is when it was last watched (epoch ms). */
sealed interface ContinueEntry {
    val atMs: Long
    /** Stable across rebuilds; use as the lazy list key. */
    val key: String
    /** 0f to 1f, or null when there is nothing to resume (live channels). */
    val progress: Float?

    data class Channel(val recent: RecentChannel) : ContinueEntry {
        override val atMs get() = recent.watchedMs
        override val key get() = "ch:${recent.id.value}"
        override val progress: Float? get() = null
    }

    data class Movie(val item: ContinueItem.MovieItem) : ContinueEntry {
        override val atMs get() = item.lastWatchedMs
        override val key get() = "mv:${item.movie.streamId}"
        override val progress get() = fraction(item.point)
    }

    data class Episode(val item: ContinueItem.EpisodeItem) : ContinueEntry {
        override val atMs get() = item.lastWatchedMs
        override val key get() = "ep:${item.ref.episode.id}"
        override val progress get() = fraction(item.point)
    }

    data class Recording(val resume: RecordingResume) : ContinueEntry {
        override val atMs get() = resume.lastWatchedMs
        override val key get() = "rec:${resume.recordingId}"
        override val progress: Float?
            get() = if (resume.durationMs > 0) (resume.positionMs.toFloat() / resume.durationMs).coerceIn(0f, 1f) else null
    }

    companion object {
        internal fun fraction(p: ResumePoint): Float? =
            if (p.durationMs > 0) (p.positionMs.toFloat() / p.durationMs).coerceIn(0f, 1f) else null
    }
}

object ContinueRow {
    const val MAX = 20

    /**
     * Merges live recents, VOD resume points and recording resumes, newest first. Duplicates
     * collapse to the newest: one card per channel, movie, recording, and one per series
     * (its most recent episode). Finished recordings and unstarted ones are dropped.
     */
    fun merge(
        channels: List<RecentChannel>,
        vod: List<ContinueItem>,
        recordings: List<RecordingResume>,
        max: Int = MAX,
    ): List<ContinueEntry> {
        val all = ArrayList<ContinueEntry>()
        channels.forEach { all += ContinueEntry.Channel(it) }
        vod.forEach {
            all += when (it) {
                is ContinueItem.MovieItem -> ContinueEntry.Movie(it)
                is ContinueItem.EpisodeItem -> ContinueEntry.Episode(it)
            }
        }
        recordings
            .filter { it.positionMs > 0 && !(it.durationMs > 0 && it.positionMs * 100 >= it.durationMs * VodBrowser.FINISHED_PERCENT) }
            .forEach { all += ContinueEntry.Recording(it) }

        val seen = HashSet<String>()
        return all.sortedWith(compareByDescending<ContinueEntry> { it.atMs }.thenBy { it.key })
            .filter { seen.add(dedupeKey(it)) }
            .take(max.coerceAtLeast(0))
    }

    private fun dedupeKey(e: ContinueEntry): String =
        if (e is ContinueEntry.Episode) "series:${e.item.ref.series.seriesId}" else e.key
}
