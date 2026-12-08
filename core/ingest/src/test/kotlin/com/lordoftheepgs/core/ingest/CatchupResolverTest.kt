package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.CatchupCapability
import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ChannelId
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CatchupResolverTest {
    private val now = Instant.parse("2026-03-10T21:00:00Z")
    private val id = ChannelId("src:77")
    private val withArchive = Channel(id, "News", "7", catchup = CatchupCapability(3))
    private val without = Channel(id, "News", "7")
    private val urls = XtreamUrls(XtreamAccount("http://tv.example:8080", "u", "p"))
    private val builder = CatchupResolver.xtream(urls, 77, 3, ZoneOffset.UTC)

    private fun airing(start: String, end: String) = Airing("a", id, "Show", Instant.parse(start), Instant.parse(end))

    private fun reason(r: CatchupResult) = (r as CatchupResult.Unsupported).reason

    @Test fun pastInsideWindowResolvesWholeProgramme() {
        val r = CatchupResolver.resolve(withArchive, airing("2026-03-10T18:00:00Z", "2026-03-10T19:00:00Z"), now, builder)
        assertEquals("http://tv.example:8080/timeshift/u/p/60/2026-03-10:18-00/77.ts", (r as CatchupResult.Url).url)
    }

    @Test fun liveProgrammeStartsOverToNow() {
        val r = CatchupResolver.resolve(withArchive, airing("2026-03-10T20:30:00Z", "2026-03-10T21:30:00Z"), now, builder)
        assertEquals("http://tv.example:8080/timeshift/u/p/30/2026-03-10:20-30/77.ts", (r as CatchupResult.Url).url)
    }

    @Test fun channelWithoutCatchupIsRefused() {
        val r = CatchupResolver.resolve(without, airing("2026-03-10T18:00:00Z", "2026-03-10T19:00:00Z"), now, builder)
        assertEquals("Channel has no catch-up", reason(r))
    }

    @Test fun outsideWindowIsRefused() {
        val r = CatchupResolver.resolve(withArchive, airing("2026-03-05T18:00:00Z", "2026-03-05T19:00:00Z"), now, builder)
        assertTrue(reason(r).contains("3-day"))
    }

    @Test fun upcomingIsRefused() {
        val r = CatchupResolver.resolve(withArchive, airing("2026-03-10T22:00:00Z", "2026-03-10T23:00:00Z"), now, builder)
        assertEquals("Programme has not started yet", reason(r))
    }

    @Test fun m3uBuilderWorks() {
        val b = CatchupResolver.m3u("http://h/live/u/p/77.ts", M3uCatchup("shift", 3, null))
        val r = CatchupResolver.resolve(withArchive, airing("2026-03-10T18:00:00Z", "2026-03-10T19:00:00Z"), now, b)
        assertTrue((r as CatchupResult.Url).url.contains("utc="))
    }
}
