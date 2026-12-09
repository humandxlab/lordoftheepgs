package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ChannelId
import com.lordoftheepgs.core.model.Generation
import com.lordoftheepgs.core.model.GenerationPublisher
import com.lordoftheepgs.core.model.PublishReport
import java.io.IOException
import java.time.Duration
import java.time.Instant

/** A source as the sync sees it. Credentials are passed in at sync time, never stored here. */
sealed interface SourceInput {
    val id: String
    /** Extra guide URLs the user added; tried after the provider's own. */
    val extraEpgUrls: List<String>

    data class Xtream(override val id: String, val account: XtreamAccount, override val extraEpgUrls: List<String> = emptyList()) : SourceInput
    data class Stalker(
        override val id: String,
        val portalUrl: String,
        val mac: String,
        override val extraEpgUrls: List<String> = emptyList(),
    ) : SourceInput {
        val account: StalkerAccount get() = StalkerAccount(portalUrl, mac)
        override fun toString() = "Stalker(id=$id, portal=***, mac=***)"
    }
    data class M3u(override val id: String, val playlistUrl: String, override val extraEpgUrls: List<String> = emptyList()) : SourceInput
}

class LoginRejected(message: String) : IOException(message)

data class SyncedChannel(
    val channel: Channel,
    /** The name before rules ran, so the user can always see and restore it. */
    val providerName: String,
    val streamUrl: String,
    val hiddenReason: String?,
    /** M3U catch-up attributes from the playlist line; null for other sources or channels without any. */
    val m3uCatchup: M3uCatchup? = null,
)

data class GuideFetch(val url: String, val stats: XmltvStats?, val error: String?)

data class SyncOutcome(
    val sourceId: String,
    val channels: List<SyncedChannel>,
    val ruleChanges: List<RuleChange>,
    val matches: MatchReport,
    val guides: List<GuideFetch>,
    /** Null when no guide could be read: the previous generation stays as the last good one. */
    val publish: PublishReport?,
    val account: XtreamAccountInfo?,
    /** Channels the guide files declared, for the manual EPG mapping list. Empty when no guide was read. */
    val xmltvChannels: List<XmltvChannel> = emptyList(),
)

/**
 * One refresh of one source: lineup, rules, guide, matching and per-channel publish.
 * Pure Kotlin over [HttpFetcher], so the whole pipeline runs in unit tests.
 */
class SourceSync(
    private val http: HttpFetcher,
    /** Needed for Stalker sources only. */
    private val headerHttp: HeaderHttpFetcher? = null,
    private val now: () -> Instant = Instant::now,
) {

    fun sync(
        input: SourceInput,
        rules: List<Rule>,
        epgOverrides: Map<ChannelId, String>,
        previous: Generation?,
        freshness: Duration = Duration.ofHours(36),
        options: SourceOptions = SourceOptions(),
    ): SyncOutcome {
        val (raw, streamUrls, providerGuides, account, m3uCatchups, portalGuide) = when (input) {
            is SourceInput.Xtream -> lineupFromXtream(input)
            is SourceInput.M3u -> lineupFromM3u(input)
            is SourceInput.Stalker -> lineupFromStalker(input)
        }
        val ruled = RuleEngine.apply(raw, rules)
        val providerNames = raw.associate { it.id to it.name }
        val withOverrides = (ruled.visible + raw.filter { it.id in ruled.hidden })
            .map { c -> epgOverrides[c.id]?.let { c.copy(epgChannelId = it) } ?: c }
        val order = (ruled.visible.map { it.id } + raw.map { it.id }).distinct().withIndex().associate { (i, id) -> id to i }
        val channels = withOverrides.sortedBy { order[it.id] }

        val at0 = now()
        val collector = AiringCollector(channels, keepFrom = at0.minus(KEEP_BEFORE), keepUntil = at0.plus(KEEP_AHEAD))
        // A Stalker portal's own listings go in first; any XMLTV the viewer added fills the gaps.
        portalGuide.forEach(collector::programme)
        val portalFetch = if (portalGuide.isEmpty()) emptyList() else {
            listOf(GuideFetch(PORTAL_GUIDE, XmltvStats(portalGuide.map { it.channelId }.distinct().size, portalGuide.size, 0), null))
        }
        val guides = portalFetch + (providerGuides + input.extraEpgUrls).distinct().map { url ->
            try {
                GuideFetch(url, http.open(url).use { XmltvParser.parse(it, collector) }, null)
            } catch (e: Exception) {
                GuideFetch(url, null, e.javaClass.simpleName) // never the URL's credentials or the body
            } catch (e: OutOfMemoryError) {
                // A guide too big for this box: keep the channels, skip this guide, and say so.
                GuideFetch(url, null, "OutOfMemoryError")
            }
        }

        val matches = EpgMatcher.match(channels, collector.xmltvChannels.distinctBy { it.id })
        // No logo in the playlist: use the guide's icon for that channel, so rows aren't blank.
        val icons = collector.xmltvChannels.mapNotNull { x -> x.iconUrl?.takeIf { it.isNotBlank() }?.let { x.id.lowercase() to it } }.toMap()
        val logoFor = { c: Channel -> c.logoUrl?.takeIf { it.isNotBlank() } ?: c.epgChannelId?.let { icons[it.lowercase()] } }
        val publish = if (guides.any { it.stats != null }) {
            val at = now()
            GenerationPublisher.publish(
                previous = previous,
                update = GuideShift.shift(collector.airings(), options.timeShiftHours),
                lineup = channels.map { it.id }.toSet(),
                newId = "${input.id}-${at.epochSecond}",
                fetchedAt = at,
                now = at,
                freshness = freshness,
            )
        } else {
            null
        }

        return SyncOutcome(
            sourceId = input.id,
            channels = channels.map { SyncedChannel(it.copy(logoUrl = logoFor(it)), providerNames.getValue(it.id), streamUrls.getValue(it.id), ruled.hidden[it.id], m3uCatchups[it.id]) },
            ruleChanges = ruled.changes,
            matches = matches,
            guides = guides,
            publish = publish,
            account = account,
            xmltvChannels = if (guides.any { it.stats != null }) collector.xmltvChannels.distinctBy { it.id } else emptyList(),
        )
    }

    private data class Lineup(val channels: List<Channel>, val streamUrls: Map<ChannelId, String>, val guideUrls: List<String>, val account: XtreamAccountInfo?,
        val m3uCatchups: Map<ChannelId, M3uCatchup> = emptyMap(), val portalGuide: List<XmltvProgramme> = emptyList())

    private fun lineupFromXtream(input: SourceInput.Xtream): Lineup {
        val client = XtreamClient(input.account, http)
        val info = client.login()
        if (!info.authenticated) throw LoginRejected("The provider didn't accept this login")
        val streams = client.liveStreams()
        val channels = LineupMapper.fromXtream(input.id, streams, client.liveCategories())
        val ext = if (info.allowedFormats.isEmpty() || "ts" in info.allowedFormats) "ts" else info.allowedFormats.first()
        val urls = streams.associate { ChannelId("${input.id}:${it.streamId}") to client.urls.live(it.streamId, ext) }
        return Lineup(channels, urls, listOf(client.urls.xmltv()), info)
    }

    /**
     * The portal's own guide is per-channel (short EPG), too chatty for a full sync, so guides come from
     * the extra XMLTV URLs; channels carry the portal's xmltv_id for matching.
     */
    private fun lineupFromStalker(input: SourceInput.Stalker): Lineup {
        val fetcher = headerHttp ?: throw IllegalArgumentException("Stalker needs a header-aware fetcher")
        val client = StalkerClient(input.account, fetcher)
        client.handshake()
        client.getProfile()
        val genres = client.genres()
        val raw = client.channels()
        // Channels without an XMLTV id still get the portal's own listings, under a portal-only id.
        val channels = StalkerMapper.toChannels(input.id, raw, genres).zip(raw).map { (c, r) ->
            if (c.epgChannelId == null) c.copy(epgChannelId = "portal-${r.id}") else c
        }
        val epgIdByPortalId = raw.zip(channels).associate { (r, c) -> r.id to c.epgChannelId!! }
        val portalGuide = try {
            client.epgInfo().flatMap { (portalId, entries) ->
                val epgId = epgIdByPortalId[portalId] ?: return@flatMap emptyList()
                entries.map { XmltvProgramme(epgId, it.start, it.end, it.title, description = it.description) }
            }
        } catch (e: Exception) {
            emptyList() // many portals have no guide call; the viewer can still add an XMLTV link
        }
        val urls = raw.associate { ChannelId("${input.id}:${it.id}") to StalkerLinks.placeholder(input.id, it.cmd) }
        return Lineup(channels, urls, emptyList(), null, portalGuide = portalGuide)
    }

    private fun lineupFromM3u(input: SourceInput.M3u): Lineup {
        val playlist = http.open(input.playlistUrl).use { M3uParser.parse(it.reader()) }
        val channels = LineupMapper.fromM3u(input.id, playlist)
        val byUrl = playlist.entries.distinctBy { it.url }
        val urls = channels.zip(byUrl).associate { (c, e) -> c.id to e.url }
        val catchups = channels.zip(byUrl).mapNotNull { (c, e) -> e.catchup?.let { c.id to it } }.toMap()
        return Lineup(channels, urls, playlist.header.epgUrls, null, catchups)
    }

    private companion object {
        const val PORTAL_GUIDE = "stalker-portal-guide"

        /** Catch-up reaches back at most a week on common panels; the guide looks a week ahead. */
        val KEEP_BEFORE: Duration = Duration.ofDays(4)
        val KEEP_AHEAD: Duration = Duration.ofDays(4)
    }
}
