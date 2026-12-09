package com.lordoftheepgs.core.model

import java.time.Duration
import java.time.Instant

/** One live or upcoming sports event. [favourite] is the team that matched, when one did. */
data class SportsEvent(val channel: Channel, val airing: Airing, val live: Boolean, val favourite: String? = null)

object SportsView {
    private val groupWords = listOf("sport", "nfl", "nba", "nhl", "mlb", "soccer", "football", "hockey", "baseball", "basketball", "espn", "tsn", "sportsnet", "golf", "tennis", "racing", "ufc", "boxing", "cricket", "rugby")
    private val titleWords = listOf(
        " vs ", " vs. ", " v ", " @ ","nfl", "nba", "nhl", "mlb", "mls", "premier league", "champions league", "la liga", "serie a", "bundesliga",
        "ufc", "wwe", "formula 1", "f1", "grand prix", "nascar", "pga", "tennis", "cricket", "rugby", "boxing", "world cup", "playoff",
    )

    /** True when a channel's groups say it carries sport. */
    fun isSportsChannel(channel: Channel): Boolean =
        (channel.groups + channel.name).any { g -> val l = g.lowercase(); groupWords.any { it in l } }

    /** True when a title reads like a fixture or a league event. */
    fun looksLikeEvent(title: String): Boolean {
        val l = " ${title.lowercase()} "
        return titleWords.any { it in l }
    }

    /** The first favourite team named in [title], matched on normalised whole words. */
    fun favouriteIn(title: String, teams: Collection<String>): String? {
        val hay = " ${Watchlist.normalise(title)} "
        return teams.firstOrNull { t ->
            val n = Watchlist.normalise(t)
            n.isNotEmpty() && " $n " in hay
        }
    }

    /**
     * Live events first, then upcoming within [horizon]. Within each: favourite teams first, then by start.
     * An airing counts when its channel is a sports channel, or when the title reads like a fixture.
     */
    fun events(
        channels: Collection<Channel>,
        airings: Collection<Airing>,
        now: Instant,
        favouriteTeams: Collection<String> = emptyList(),
        horizon: Duration = Duration.ofHours(48),
    ): List<SportsEvent> {
        val byId = channels.associateBy { it.id }
        val until = now.plus(horizon)
        val out = ArrayList<SportsEvent>()
        for (a in airings) {
            val ch = byId[a.channelId] ?: continue
            if (!a.end.isAfter(now) || a.start.isAfter(until)) continue
            val team = favouriteIn(a.title, favouriteTeams)
            if (!(isSportsChannel(ch) || looksLikeEvent(a.title) || team != null)) continue
            out += SportsEvent(ch, a, a.covers(now), team)
        }
        return out.sortedWith(
            compareByDescending<SportsEvent> { it.live }
                .thenByDescending { it.favourite != null }
                .thenBy { it.airing.start }
                .thenBy { it.airing.id },
        )
    }
}
