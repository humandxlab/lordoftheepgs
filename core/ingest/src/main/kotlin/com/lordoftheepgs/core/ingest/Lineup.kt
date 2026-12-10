package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.CatchupCapability
import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ChannelId

// Compiled once (each Regex holds native ICU memory freed only by a GC finaliser; these run per item).
private val LINEUP_RX0 = Regex("""\s*\(\?\)\s*$""")

/** Turns raw source data into the guide's [Channel] model. Channel IDs come from provider IDs, never names. */
object LineupMapper {
    fun fromXtream(sourceId: String, streams: List<XtreamLiveStream>, categories: List<XtreamCategory>): List<Channel> {
        val names = categories.associate { it.id to it.name }
        return streams.map { s ->
            Channel(
                id = ChannelId("$sourceId:${s.streamId}"),
                name = s.name,
                displayNumber = s.number,
                groups = s.categoryIds.mapNotNull { names[it] }.distinct(),
                logoUrl = s.icon,
                epgChannelId = s.epgChannelId,
                catchup = s.archiveDays.takeIf { it > 0 }?.let(::CatchupCapability),
            )
        }
    }

    /** M3U has no stream ID, so the URL path is the identity; duplicates of the same URL collapse. */
    fun fromM3u(sourceId: String, playlist: Playlist): List<Channel> =
        playlist.entries.distinctBy { it.url }.map { e ->
            Channel(
                id = ChannelId("$sourceId:${stableKey(e)}"),
                name = e.name,
                displayNumber = e.channelNumber,
                groups = e.groups,
                logoUrl = e.logo,
                epgChannelId = e.tvgId,
                catchup = e.catchup?.let { CatchupCapability(it.days) },
            )
        }

    private fun stableKey(e: PlaylistEntry): String {
        // Xtream-style M3U URLs end in /<streamId>.<ext>: use the number when it's there.
        val last = e.url.substringBefore('?').substringAfterLast('/').substringBeforeLast('.')
        return if (last.isNotEmpty() && last.all { it.isDigit() }) last else Integer.toHexString(e.url.hashCode())
    }
}

/**
 * Collects programmes for joined channels into [Airing]s. Fills a missing stop with the next start
 * on the same channel and drops overlaps, keeping the earlier airing.
 */
/**
 * Gathers the XMLTV programmes for the lineup's channels. With [keepFrom] and [keepUntil] set, it
 * drops programmes outside that window as they stream past, and long descriptions are cut, so a
 * provider's two-week guide doesn't have to fit in a low-end box's memory all at once.
 */
class AiringCollector(
    channels: List<Channel>,
    private val keepFrom: java.time.Instant? = null,
    private val keepUntil: java.time.Instant? = null,
) : XmltvSink {
    private val byEpgId: Map<String, List<ChannelId>> = channels
        .filter { it.epgChannelId != null }
        .groupBy({ it.epgChannelId!!.lowercase() }, { it.id })
    private val pending = HashMap<String, MutableList<XmltvProgramme>>()
    val xmltvChannels = mutableListOf<XmltvChannel>()
    var unjoinedProgrammes = 0
        private set

    override fun channel(channel: XmltvChannel) { xmltvChannels += channel }

    override fun programme(programme: XmltvProgramme) {
        val key = programme.channelId.lowercase()
        if (key !in byEpgId) { unjoinedProgrammes++; return }
        val stop = programme.stop ?: programme.start
        if (keepFrom != null && stop.isBefore(keepFrom)) return
        if (keepUntil != null && programme.start.isAfter(keepUntil)) return
        val desc = programme.description
        val kept = if (desc != null && desc.length > MAX_DESCRIPTION) programme.copy(description = desc.take(MAX_DESCRIPTION - 1).trimEnd() + "…") else programme
        pending.getOrPut(key) { mutableListOf() } += kept
    }

    fun airings(): Map<ChannelId, List<Airing>> {
        val out = HashMap<ChannelId, MutableList<Airing>>()
        // Each channel's programmes are dropped as soon as its airings are built, so the two copies
        // never sit in memory together for the whole guide.
        for (key in pending.keys.toList()) {
            val list = pending.remove(key) ?: continue
            val sorted = list.sortedBy { it.start }
            val built = mutableListOf<Airing>()
            sorted.forEachIndexed { i, p ->
                val end = p.stop ?: sorted.getOrNull(i + 1)?.start ?: return@forEachIndexed
                val last = built.lastOrNull()
                if (!end.isAfter(p.start) || (last != null && p.start.isBefore(last.end))) return@forEachIndexed
                built += Airing("${p.channelId}@${p.start.epochSecond}", ChannelId("xmltv:${p.channelId}"), cleanTitle(p.title), p.start, end, p.description, com.lordoftheepgs.core.model.EpisodeLabel.of(p.episode))
            }
            for (channelId in byEpgId.getValue(key)) {
                out.getOrPut(channelId) { mutableListOf() } += built.map { it.copy(id = "${channelId.value}@${it.start.epochSecond}", channelId = channelId) }
            }
        }
        return out
    }

    private companion object {
        const val MAX_DESCRIPTION = 600
    }
}

/** Some free guides mark uncertain listings with a trailing "(?)"; viewers only see noise. */
internal fun cleanTitle(title: String): String = title.replace(LINEUP_RX0, "").ifEmpty { title }
