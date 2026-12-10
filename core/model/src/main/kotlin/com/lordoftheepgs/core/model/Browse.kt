package com.lordoftheepgs.core.model

import java.time.Duration
import java.time.Instant

/** One row of the Now & Next list. */
data class NowNextRow(val channel: Channel, val now: Airing?, val next: Airing?, val minutesLeft: Long?, val progress: Float?)

/** Where an airing sits relative to now, which decides its label and what Select does. */
enum class AiringState { Live, CatchUp, Past, Upcoming }

/** An action offered in programme details, in display order. */
enum class DetailAction { Watch, StartOver, PlayFromStart, AddToFavorites, RemoveFromFavorites, Remind, Record, Follow }

data class ProgrammeDetails(val channel: Channel, val airing: Airing, val state: AiringState, val actions: List<DetailAction>)

object Browse {
    fun nowNext(channel: Channel, airings: List<Airing>, at: Instant): NowNextRow {
        val sorted = airings.sortedBy { it.start }
        val now = sorted.firstOrNull { it.covers(at) }
        val next = sorted.firstOrNull { !it.start.isBefore(now?.end ?: at) && it != now }
        val left = now?.let { Duration.between(at, it.end).toMinutes().coerceAtLeast(0) + if (Duration.between(at, it.end).seconds % 60 > 0) 1 else 0 }
        val progress = now?.let { Duration.between(it.start, at).seconds.toFloat() / Duration.between(it.start, it.end).seconds }
        return NowNextRow(channel, now, next, left, progress)
    }

    /**
     * Live wins over everything: a film on now is Live, never Catch-up, even on a catch-up channel.
     * Past airings are Catch-up only inside the channel's archive window.
     */
    fun state(airing: Airing, channel: Channel, at: Instant): AiringState = when {
        airing.covers(at) -> AiringState.Live
        airing.start.isAfter(at) -> AiringState.Upcoming
        channel.catchup != null && !airing.start.isBefore(at.minus(Duration.ofDays(channel.catchup.windowDays.toLong()))) -> AiringState.CatchUp
        else -> AiringState.Past
    }

    /** The actions details offers, matching the channel's real state (no "Add" on a favourite). */
    fun details(channel: Channel, airing: Airing, at: Instant, isFavorite: Boolean): ProgrammeDetails {
        val state = state(airing, channel, at)
        val actions = buildList {
            when (state) {
                AiringState.Live -> { add(DetailAction.Watch); if (channel.catchup != null) add(DetailAction.StartOver); add(DetailAction.Record) }
                AiringState.CatchUp -> add(DetailAction.PlayFromStart)
                AiringState.Upcoming -> { add(DetailAction.Remind); add(DetailAction.Record) }
                AiringState.Past -> Unit
            }
            add(if (isFavorite) DetailAction.RemoveFromFavorites else DetailAction.AddToFavorites)
        }
        return ProgrammeDetails(channel, airing, state, actions)
    }

    /**
     * Filter chips in order: All, Favorites, Recents, then the smart views that have at least one channel
     * (Movies, Sports, Kids, News, With catch-up), then playlist groups in lineup order. A group named like a
     * smart view is folded into that view. [categories] maps a channel to the XMLTV categories on its programmes.
     */
    /**
     * The guide's views: All, Favorites once there are any, then the playlist's own groups. The built-in shortcut
     * views (Movies, Sports, Kids, News, Recents) are left out unless [smartViews] is on (DS, 10 Dec: they sat
     * above the playlist and Movies looked like the film library). One pass over the lineup.
     */
    fun filters(
        channels: List<Channel>,
        categories: Map<ChannelId, Collection<String>> = emptyMap(),
        favorites: List<ChannelId> = emptyList(),
        smartViews: Boolean = false,
    ): List<ChannelFilter> {
        val groups = LinkedHashSet<String>()
        channels.forEach { c -> c.groups.forEach(groups::add) }
        val out = ArrayList<ChannelFilter>(groups.size + 8)
        out += ChannelFilter.All
        if (favorites.isNotEmpty()) out += ChannelFilter.Favorites
        if (smartViews) {
            out += ChannelFilter.Recents
            SmartView.entries.filter { v -> channels.any { SmartViews.matches(v, it, categories[it.id].orEmpty()) } }
                .forEach { out += ChannelFilter.Smart(it) }
            val reserved = SmartView.entries.map { it.label.lowercase() }.toSet()
            groups.filter { it.trim().lowercase() !in reserved }.forEach { out += ChannelFilter.Group(it) }
        } else {
            groups.forEach { out += ChannelFilter.Group(it) }
        }
        return out
    }

    fun apply(
        filter: ChannelFilter,
        channels: List<Channel>,
        favorites: List<ChannelId>,
        recents: List<ChannelId>,
        categories: Map<ChannelId, Collection<String>> = emptyMap(),
    ): List<Channel> = when (filter) {
        ChannelFilter.All -> channels
        ChannelFilter.Favorites -> pick(favorites, channels)
        ChannelFilter.Recents -> pick(recents, channels)
        is ChannelFilter.Group -> channels.filter { filter.name in it.groups }
        is ChannelFilter.Smart -> channels.filter { SmartViews.matches(filter.view, it, categories[it.id].orEmpty()) }
    }

    /** [ids] in their own order, looked up through one index instead of a scan of the lineup per id. */
    private fun pick(ids: List<ChannelId>, channels: List<Channel>): List<Channel> {
        if (ids.isEmpty()) return emptyList()
        val wanted = ids.toHashSet()
        val byId = HashMap<ChannelId, Channel>(wanted.size * 2)
        for (c in channels) if (c.id in wanted && c.id !in byId) byId[c.id] = c
        return ids.mapNotNull { byId[it] }
    }

    /** Channels by number prefix or name words; exact number first. */
    fun searchChannels(query: String, channels: List<Channel>): List<Channel> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        if (q.all { it.isDigit() || it == '.' }) {
            return channels.filter { it.displayNumber?.startsWith(q) == true }
                .sortedWith(compareBy({ it.displayNumber != q }, { it.displayNumber?.length ?: 0 }))
        }
        val words = q.lowercase().split(' ').filter { it.isNotBlank() }
        return channels.filter { c -> words.all { c.name.lowercase().contains(it) } }
            .sortedBy { !it.name.lowercase().startsWith(words.first()) }
    }

    /** Programmes by title that haven't ended, soonest first. */
    fun searchProgrammes(query: String, airings: Map<ChannelId, List<Airing>>, at: Instant, limit: Int = 50): List<Airing> {
        val q = query.trim().lowercase()
        if (q.length < 2) return emptyList()
        return airings.values.asSequence().flatten()
            .filter { it.end.isAfter(at) && it.title.lowercase().contains(q) }
            .sortedBy { it.start }
            .take(limit).toList()
    }
}
