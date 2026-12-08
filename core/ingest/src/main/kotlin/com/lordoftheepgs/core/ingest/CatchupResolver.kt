package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.AiringState
import com.lordoftheepgs.core.model.Browse
import com.lordoftheepgs.core.model.Channel
import java.time.Instant

/**
 * Builds the URL for one span of a channel's archive. The caller closes over whatever it needs
 * (Xtream account, M3U live URL and catchup attributes), so the resolver never sees credentials.
 * Implementations typically delegate to [Catchup].
 */
fun interface CatchupUrlBuilder {
    fun build(start: Instant, end: Instant, now: Instant): CatchupResult
}

/** Decides whether an airing can be played from the archive, and if so, its URL. */
object CatchupResolver {
    /**
     * - No catch-up on the channel: unsupported.
     * - Upcoming: unsupported.
     * - Live: start over, from the programme start to [now].
     * - Past inside the channel's archive window: the whole programme.
     * - Past outside the window: unsupported.
     */
    fun resolve(channel: Channel, airing: Airing, now: Instant, builder: CatchupUrlBuilder): CatchupResult {
        if (channel.catchup == null) return CatchupResult.Unsupported("Channel has no catch-up")
        return when (Browse.state(airing, channel, now)) {
            AiringState.Upcoming -> CatchupResult.Unsupported("Programme has not started yet")
            AiringState.Past -> CatchupResult.Unsupported("Outside the ${channel.catchup!!.windowDays}-day archive window")
            AiringState.Live -> builder.build(airing.start, now, now)
            AiringState.CatchUp -> builder.build(airing.start, airing.end, now)
        }
    }

    /** Xtream builder for [resolve]. */
    fun xtream(
        urls: XtreamUrls, streamId: Long, archiveDays: Int, serverZone: java.time.ZoneId, extension: String = "ts",
    ) = CatchupUrlBuilder { start, end, now -> Catchup.xtream(urls, streamId, archiveDays, start, end, now, serverZone, extension) }

    /** M3U builder for [resolve]. */
    fun m3u(
        liveUrl: String, catchup: M3uCatchup?, serverZone: java.time.ZoneId = java.time.ZoneOffset.UTC,
    ) = CatchupUrlBuilder { start, end, now -> Catchup.m3u(liveUrl, catchup, start, end, now, serverZone) }
}
