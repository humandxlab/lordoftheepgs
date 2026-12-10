package com.lordoftheepgs.core.model

import java.time.Instant

/** Stable, namespaced channel identity: `<sourceId>:<providerStreamId>`. Never derived from name or number. */
@JvmInline
value class ChannelId(val value: String) {
    init {
        require(value.contains(':')) { "ChannelId must be namespaced as <source>:<id>, got '$value'" }
    }

    override fun toString(): String = value
}

/** What the provider says about archive playback for a channel. Absent means no catch-up. */
data class CatchupCapability(val windowDays: Int) {
    init {
        require(windowDays > 0) { "Catch-up window must be positive" }
    }
}

data class Channel(
    val id: ChannelId,
    val name: String,
    /** A lineup property, kept as text: "7", "124", "5.1". */
    val displayNumber: String?,
    val groups: List<String> = emptyList(),
    val logoUrl: String? = null,
    /** The XMLTV channel id this channel joins to, when known (`tvg-id`). */
    val epgChannelId: String? = null,
    val catchup: CatchupCapability? = null,
)

/** One scheduled airing. The interval is half-open: [start, end). */
data class Airing(
    val id: String,
    val channelId: ChannelId,
    val title: String,
    val start: Instant,
    val end: Instant,
    val description: String? = null,
    /** Season and episode as shown on screen, e.g. "S9 E1" (see [EpisodeLabel]). */
    val episode: String? = null,
) {
    init {
        require(end.isAfter(start)) { "Airing $id must end after it starts" }
    }

    fun covers(at: Instant): Boolean = !at.isBefore(start) && at.isBefore(end)

    fun overlaps(other: Airing): Boolean = start.isBefore(other.end) && other.start.isBefore(end)
}
