package com.lordoftheepgs.core.model

import java.text.Normalizer

// Compiled once: each Regex holds native ICU memory that only a GC finaliser frees, and these run per channel.
private val SMARTVIEWS_RE0 = Regex("[^a-z0-9]+")


/** Content-based guide views offered next to All, Favorites and Recents. */
enum class SmartView(val label: String) {
    Movies("Movies"),
    Sports("Sports"),
    Kids("Kids"),
    News("News"),
    Catchup("With catch-up"),
}

/** The view the guide opens on. Group views are not persisted as a default. */
enum class DefaultGuideView(val label: String) {
    All("All channels"),
    Favorites("Favorites"),
    Recents("Recents"),
    Movies("Movies"),
    Sports("Sports"),
    Kids("Kids"),
    News("News"),
    Catchup("With catch-up");

    fun toFilter(): ChannelFilter = when (this) {
        All -> ChannelFilter.All
        Favorites -> ChannelFilter.Favorites
        Recents -> ChannelFilter.Recents
        Movies -> ChannelFilter.Smart(SmartView.Movies)
        Sports -> ChannelFilter.Smart(SmartView.Sports)
        Kids -> ChannelFilter.Smart(SmartView.Kids)
        News -> ChannelFilter.Smart(SmartView.News)
        Catchup -> ChannelFilter.Smart(SmartView.Catchup)
    }
}

/**
 * Deterministic category matching. Text (XMLTV programme categories, playlist groups, channel name) is
 * lower-cased, stripped of accents and split into words; a view matches when a word starts with one of its
 * prefixes or equals one of its exact words. English and French terms.
 */
object SmartViews {
    private class Table(val prefixes: List<String>, val exact: Set<String>)

    private val tables: Map<SmartView, Table> = mapOf(
        SmartView.Movies to Table(
            prefixes = listOf("movie", "film", "cinema", "cine", "feature"),
            exact = setOf("flick", "flicks", "western", "thriller"),
        ),
        SmartView.Sports to Table(
            prefixes = listOf(
                "sport", "football", "soccer", "hockey", "basket", "baseball", "golf", "tennis", "racing", "rugby",
                "cricket", "boxing", "wrestl", "olympi", "motorsport", "formula", "nascar", "cyclisme", "natation",
            ),
            exact = setOf("nfl", "nba", "nhl", "mlb", "ufc", "mma", "f1", "fifa", "uefa", "ligue", "rds", "tsn"),
        ),
        SmartView.Kids to Table(
            prefixes = listOf("kid", "child", "enfant", "jeunesse", "junior", "cartoon", "dessin", "preschool", "toddler", "youth"),
            exact = setOf("jeunes", "famille", "family", "disney", "nick", "nickelodeon", "teletoon"),
        ),
        SmartView.News to Table(
            prefixes = listOf("news", "nouvelle", "actualit", "journal", "headline", "weather", "meteo", "informations"),
            exact = setOf("info", "infos", "information", "cnn", "bbc"),
        ),
    )

    /** Lower-case, accent-free words of [text]. */
    fun words(text: String): List<String> =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
            .split(SMARTVIEWS_RE0)
            .filter { it.isNotEmpty() }

    /** True when any of [texts] matches [view]'s keyword table. [SmartView.Catchup] is not text based. */
    fun matchesText(view: SmartView, texts: Iterable<String>): Boolean {
        val table = tables[view] ?: return false
        return texts.any { text ->
            words(text).any { w -> w in table.exact || table.prefixes.any { w.startsWith(it) } }
        }
    }

    /** [categories] are the XMLTV categories seen on the channel's programmes. */
    fun matches(view: SmartView, channel: Channel, categories: Collection<String> = emptyList()): Boolean =
        when (view) {
            SmartView.Catchup -> channel.catchup != null
            else -> matchesText(view, categories + channel.groups + channel.name)
        }
}
