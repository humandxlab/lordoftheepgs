package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.ChannelId
import java.time.Duration
import java.time.Instant

/**
 * The per-channel guide an Xtream panel gives through `get_short_epg`, used when its full xmltv.php guide can't
 * be read. Pure helpers here; the network side lives in the data layer.
 */
object ShortEpg {
    /** How long a channel's short guide is reused before asking the provider again. */
    val CACHE_FOR: Duration = Duration.ofMinutes(15)

    /** The provider's stream id in an Xtream channel id (`<source>:<streamId>`), or null. */
    fun streamId(id: ChannelId): Long? = id.value.substringAfterLast(':').toLongOrNull()

    fun sourceId(id: ChannelId): String = id.value.substringBeforeLast(':')

    /** Sorted, non-overlapping airings for [channel]; bad or overlapping entries are dropped. */
    fun airings(channel: ChannelId, listings: List<XtreamShortEpg>): List<Airing> {
        val out = mutableListOf<Airing>()
        listings.filter { it.end.isAfter(it.start) }.sortedBy { it.start }.forEach { e ->
            val last = out.lastOrNull()
            if (last != null && e.start.isBefore(last.end)) return@forEach
            out += Airing("${channel.value}@${e.start.epochSecond}", channel, e.title.trim(), e.start, e.end, e.description?.trim()?.ifEmpty { null })
        }
        return out
    }

    fun isFresh(fetchedAt: Instant, now: Instant): Boolean = Duration.between(fetchedAt, now) < CACHE_FOR
}
