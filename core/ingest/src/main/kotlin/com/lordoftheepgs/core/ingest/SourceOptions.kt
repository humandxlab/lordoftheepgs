package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.ChannelId
import java.time.Duration
import java.time.Instant

/** How a playlist's catch-up URLs are built. [mode] is the M3U mode [Catchup] understands; null means follow the playlist. */
enum class CatchupType(val code: String, val label: String, val mode: String?) {
    Auto("auto", "Auto", null),
    Xtream("xtream", "Xtream", "xc"),
    Default("default", "Default", "default"),
    Append("append", "Append", "append"),
    Shift("shift", "Shift", "shift"),
    Flussonic("flussonic", "Flussonic", "flussonic");

    companion object {
        fun fromCode(code: String?): CatchupType = entries.firstOrNull { it.code.equals(code?.trim(), true) } ?: Auto
    }
}

/** Per-playlist guide and catch-up options. Hours are clamped to [-12, 12]. */
data class SourceOptions(
    /** Added to every airing's start and end during sync, for guides that run early or late. */
    val timeShiftHours: Int = 0,
    /** Added to the start and end asked from the archive, for providers whose archive clock is offset. */
    val catchupOffsetHours: Int = 0,
    val catchupType: CatchupType = CatchupType.Auto,
) {
    companion object {
        const val MIN_HOURS = -12
        const val MAX_HOURS = 12
        fun clampHours(hours: Int): Int = hours.coerceIn(MIN_HOURS, MAX_HOURS)
    }
}

/** Moves guide airings by whole hours. */
object GuideShift {
    fun shift(airings: Map<ChannelId, List<Airing>>, hours: Int): Map<ChannelId, List<Airing>> {
        val h = SourceOptions.clampHours(hours)
        if (h == 0) return airings
        val by = Duration.ofHours(h.toLong())
        return airings.mapValues { (id, list) ->
            list.map { a ->
                val start = a.start.plus(by)
                a.copy(id = "${id.value}@${start.epochSecond}", start = start, end = a.end.plus(by))
            }
        }
    }
}

/** Applies a playlist's catch-up options when a URL is built. */
object CatchupOptions {
    /** The stored M3U catch-up, with the playlist's type override applied. Null when the channel has none. */
    fun override(catchup: M3uCatchup?, type: CatchupType): M3uCatchup? =
        if (catchup == null || type.mode == null) catchup else catchup.copy(mode = type.mode)

    /** For sources with no per-channel attributes (Xtream): a mode built from the live URL alone, or null to use the native Xtream path. */
    fun forLiveUrl(days: Int, type: CatchupType): M3uCatchup? =
        if (type == CatchupType.Auto || type == CatchupType.Xtream || days <= 0) null else M3uCatchup(type.mode!!, days, null)

    /** Shifts the span asked from the archive by [hours]. */
    fun withOffset(base: CatchupUrlBuilder, hours: Int): CatchupUrlBuilder {
        val h = SourceOptions.clampHours(hours)
        if (h == 0) return base
        val by = Duration.ofHours(h.toLong())
        return CatchupUrlBuilder { start: Instant, end: Instant, now: Instant -> base.build(start.plus(by), end.plus(by), now) }
    }
}
