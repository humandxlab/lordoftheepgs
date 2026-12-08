package com.lordoftheepgs.core.ingest

import java.text.Normalizer

enum class VodSort { RecentlyAdded, AtoZ, Rating }

/** A resume point plus when it was last updated (epoch ms). */
data class WatchEntry(val point: ResumePoint, val lastWatchedMs: Long)

data class EpisodeRef(val series: Series, val episode: Episode)

sealed interface ContinueItem {
    val point: ResumePoint
    val lastWatchedMs: Long

    data class MovieItem(val movie: VodStream, override val point: ResumePoint, override val lastWatchedMs: Long) : ContinueItem
    data class EpisodeItem(val ref: EpisodeRef, override val point: ResumePoint, override val lastWatchedMs: Long) : ContinueItem
}

/** Pure browsing logic for movies and series. */
object VodBrowser {
    const val FINISHED_PERCENT = 95

    fun movieContentId(streamId: Long) = "movie:$streamId"
    fun episodeContentId(episodeId: Long) = "episode:$episodeId"

    /** Lower-cased, diacritics stripped. */
    fun fold(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(MARKS, "").lowercase().trim()

    private val MARKS = Regex("\\p{M}+")

    /** Categories that hold at least one title, in provider order. */
    fun categoriesWithTitles(categories: List<VodCategory>, usedIds: Set<String>): List<VodCategory> =
        categories.filter { it.id in usedIds }

    fun movieCategoryIds(movies: List<VodStream>): Set<String> = movies.flatMapTo(HashSet()) { it.categoryIds }
    fun seriesCategoryIds(series: List<Series>): Set<String> = series.flatMapTo(HashSet()) { it.categoryIds }

    fun moviesIn(movies: List<VodStream>, categoryId: String?): List<VodStream> =
        if (categoryId == null) movies else movies.filter { categoryId in it.categoryIds }

    fun seriesIn(series: List<Series>, categoryId: String?): List<Series> =
        if (categoryId == null) series else series.filter { categoryId in it.categoryIds }

    fun searchMovies(query: String, movies: List<VodStream>): List<VodStream> {
        val q = fold(query)
        return if (q.isEmpty()) movies else movies.filter { fold(it.name).contains(q) }
    }

    fun searchSeries(query: String, series: List<Series>): List<Series> {
        val q = fold(query)
        return if (q.isEmpty()) series else series.filter { fold(it.name).contains(q) }
    }

    fun sortMovies(movies: List<VodStream>, sort: VodSort): List<VodStream> = when (sort) {
        VodSort.RecentlyAdded -> movies.sortedWith(compareByDescending<VodStream> { it.added ?: Long.MIN_VALUE }.thenBy { fold(it.name) })
        VodSort.AtoZ -> movies.sortedBy { fold(it.name) }
        VodSort.Rating -> movies.sortedWith(compareByDescending<VodStream> { it.rating ?: -1.0 }.thenBy { fold(it.name) })
    }

    fun sortSeries(series: List<Series>, sort: VodSort): List<Series> = when (sort) {
        VodSort.RecentlyAdded -> series.sortedWith(compareByDescending<Series> { it.lastModified ?: Long.MIN_VALUE }.thenBy { fold(it.name) })
        VodSort.AtoZ -> series.sortedBy { fold(it.name) }
        VodSort.Rating -> series.sortedWith(compareByDescending<Series> { it.rating ?: -1.0 }.thenBy { fold(it.name) })
    }

    fun isFinished(p: ResumePoint): Boolean = p.durationMs > 0 && p.positionMs * 100 >= p.durationMs * FINISHED_PERCENT

    /**
     * Unfinished titles, most recently watched first. Entries whose content is unknown
     * (not in [movies] or [episodes]) are dropped, as are ones that never really started.
     */
    fun continueWatching(
        entries: List<WatchEntry>,
        movies: List<VodStream>,
        episodes: Map<Long, EpisodeRef>,
    ): List<ContinueItem> {
        val byMovie = movies.associateBy { movieContentId(it.streamId) }
        return entries.asSequence()
            .filter { it.point.positionMs > 0 && !isFinished(it.point) }
            .sortedByDescending { it.lastWatchedMs }
            .mapNotNull { e ->
                val id = e.point.contentId
                byMovie[id]?.let { ContinueItem.MovieItem(it, e.point, e.lastWatchedMs) }
                    ?: id.removePrefix("episode:").takeIf { id.startsWith("episode:") }?.toLongOrNull()
                        ?.let { episodes[it] }
                        ?.let { ContinueItem.EpisodeItem(it, e.point, e.lastWatchedMs) }
            }
            .toList()
    }

    /** The episode after [current]: same season next number, else first episode of the next season that has any. */
    fun nextEpisode(info: SeriesInfo, current: Episode): Episode? {
        val inSeason = info.episodes[current.season].orEmpty().sortedBy { it.number }
        inSeason.firstOrNull { it.number > current.number }?.let { return it }
        return info.episodes.keys.sorted()
            .filter { it > current.season }
            .firstNotNullOfOrNull { s -> info.episodes[s].orEmpty().minByOrNull { it.number } }
    }

    /**
     * What to play for a series: the unfinished episode watched most recently, otherwise the
     * episode after the last finished one, otherwise the first episode.
     */
    fun episodeToPlay(info: SeriesInfo, resume: Map<Long, ResumePoint>): Episode? {
        val all = info.episodes.keys.sorted().flatMap { s -> info.episodes[s].orEmpty().sortedBy { it.number } }
        if (all.isEmpty()) return null
        val started = all.filter { resume[it.id]?.let { p -> p.positionMs > 0 && !isFinished(p) } == true }
        started.lastOrNull()?.let { return it }
        val lastFinished = all.lastOrNull { resume[it.id]?.let(::isFinished) == true }
        return lastFinished?.let { nextEpisode(info, it) } ?: all.first()
    }
}
