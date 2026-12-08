package com.lordoftheepgs.core.ingest

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CatchupTest {
    // 2026-03-10 18:30:05 UTC, a one-hour programme, watched two hours later.
    private val start = Instant.parse("2026-03-10T18:30:05Z")
    private val end = Instant.parse("2026-03-10T19:30:05Z")
    private val now = Instant.parse("2026-03-10T21:30:05Z")
    private val s = start.epochSecond
    private val live = "http://tv.example/live/u/p/77.ts"

    private fun m3u(mode: String, source: String? = null, days: Int = 3, url: String = live) =
        Catchup.m3u(url, M3uCatchup(mode, days, source), start, end, now)

    private fun url(r: CatchupResult) = (r as CatchupResult.Url).url

    // Xtream

    private val xtream = XtreamUrls(XtreamAccount("http://tv.example:8080", "u", "p"))

    @Test fun xtreamUsesTimeshiftInServerZone() {
        val r = Catchup.xtream(xtream, 77, 3, start, end, now, ZoneId.of("Europe/Berlin"))
        assertEquals("http://tv.example:8080/timeshift/u/p/60/2026-03-10:19-30/77.ts", url(r))
    }

    @Test fun xtreamRoundsDurationUpAndKeepsExtension() {
        val r = Catchup.xtream(xtream, 77, 3, start, start.plusSeconds(61), now, ZoneOffset.UTC, "m3u8")
        assertEquals("http://tv.example:8080/timeshift/u/p/2/2026-03-10:18-30/77.m3u8", url(r))
    }

    @Test fun xtreamWithoutArchiveIsUnsupported() {
        assertTrue(Catchup.xtream(xtream, 77, 0, start, end, now, ZoneOffset.UTC) is CatchupResult.Unsupported)
    }

    @Test fun xtreamOutsideWindowIsUnsupported() {
        val r = Catchup.xtream(xtream, 77, 1, start.minusSeconds(86_400 * 2), end, now, ZoneOffset.UTC)
        assertTrue(r is CatchupResult.Unsupported)
    }

    @Test fun xtreamStartOverRunsFromStartToNow() {
        val live = Instant.parse("2026-03-10T18:30:05Z")
        val at = Instant.parse("2026-03-10T19:00:05Z")
        val r = Catchup.startOverXtream(xtream, 77, 3, live, at, ZoneOffset.UTC)
        assertEquals("http://tv.example:8080/timeshift/u/p/30/2026-03-10:18-30/77.ts", url(r))
    }

    @Test fun endInTheFutureIsClampedToNow() {
        val r = Catchup.xtream(xtream, 77, 3, start, start.plusSeconds(7200), start.plusSeconds(600), ZoneOffset.UTC)
        assertEquals("http://tv.example:8080/timeshift/u/p/10/2026-03-10:18-30/77.ts", url(r))
    }

    // Windows and guards

    @Test fun programmeNotStartedIsUnsupported() {
        val r = Catchup.m3u(live, M3uCatchup("shift", 3, null), now.plusSeconds(10), now.plusSeconds(900), now)
        assertTrue(r is CatchupResult.Unsupported)
    }

    @Test fun exactlyAtWindowEdgeIsAllowed() {
        val edge = now.minusSeconds(3 * 86_400L)
        val r = Catchup.m3u(live, M3uCatchup("shift", 3, null), edge, edge.plusSeconds(1800), now)
        assertTrue(r is CatchupResult.Url)
    }

    @Test fun beyondDaysIsUnsupported() {
        val old = now.minusSeconds(3 * 86_400L + 1)
        val r = Catchup.m3u(live, M3uCatchup("shift", 3, null), old, old.plusSeconds(1800), now)
        assertTrue(r is CatchupResult.Unsupported)
    }

    @Test fun noCatchupOnEntryIsUnsupported() {
        assertTrue(Catchup.m3u(live, null, start, end, now) is CatchupResult.Unsupported)
    }

    @Test fun unknownModeIsUnsupported() {
        val r = m3u("weird") as CatchupResult.Unsupported
        assertTrue("weird" in r.reason)
    }

    // M3U modes

    @Test fun defaultAppendsSourceToLiveUrl() {
        assertEquals("$live?utc=$s&lutc=${now.epochSecond}", url(m3u("default", "?utc={utc}&lutc={lutc}")))
        assertEquals("$live?x=$s", url(m3u("append", "?x={start}")))
    }

    @Test fun defaultWithAbsoluteSourceUsesItAlone() {
        assertEquals("http://arch.example/rec?from=$s", url(m3u("default", "http://arch.example/rec?from={utc}")))
    }

    @Test fun defaultWithoutSourceIsUnsupported() {
        assertTrue(m3u("default") is CatchupResult.Unsupported)
        assertTrue(m3u("append", "  ") is CatchupResult.Unsupported)
    }

    @Test fun modeNameIsCaseInsensitive() {
        assertEquals("$live?a=1", url(m3u("APPEND", "?a=1")))
    }

    @Test fun shiftAddsQueryWithQuestionMark() {
        assertEquals("$live?utc=$s&lutc=${now.epochSecond}", url(m3u("shift")))
    }

    @Test fun shiftUsesAmpersandWhenQueryExists() {
        assertEquals("$live?token=t&utc=$s&lutc=${now.epochSecond}", url(m3u("shift", url = "$live?token=t")))
    }

    @Test fun flussonicHls() {
        val r = m3u("flussonic", url = "http://f.example/chan/index.m3u8")
        assertEquals("http://f.example/chan/archive-$s-3600.m3u8", url(r))
        assertEquals("http://f.example/chan/archive-$s-3600.m3u8", url(m3u("fs", url = "http://f.example/chan/video.m3u8")))
    }

    @Test fun flussonicTsAndMpegts() {
        assertEquals("http://f.example/chan/index-$s-3600.ts", url(m3u("flussonic", url = "http://f.example/chan/live.ts")))
        assertEquals("http://f.example/chan/archive-$s-3600.ts", url(m3u("fs", url = "http://f.example/chan/mpegts")))
    }

    @Test fun flussonicKeepsQuery() {
        val r = m3u("flussonic", url = "http://f.example/chan/index.m3u8?token=abc")
        assertEquals("http://f.example/chan/archive-$s-3600.m3u8?token=abc", url(r))
    }

    @Test fun xcBuildsTimeshiftPathFromLiveUrl() {
        val r = Catchup.m3u("http://tv.example:8080/live/u/p/77.m3u8", M3uCatchup("xc", 3, null), start, end, now, ZoneId.of("Asia/Tokyo"))
        assertEquals("http://tv.example:8080/timeshift/u/p/60/2026-03-11:03-30/77.m3u8", url(r))
    }

    @Test fun xcRejectsOtherUrlShapes() {
        assertTrue(m3u("xc", url = "http://x.example/chan/1.ts") is CatchupResult.Unsupported)
    }

    @Test fun startOverM3uIsStartToNow() {
        val at = start.plusSeconds(1200)
        val r = Catchup.startOverM3u("http://f.example/c/index.m3u8", M3uCatchup("flussonic", 3, null), start, at)
        assertEquals("http://f.example/c/archive-$s-1200.m3u8", url(r))
    }

    // Placeholders

    private fun expand(template: String) = url(m3u("append", template)).removePrefix(live)

    @Test fun epochPlaceholders() {
        val e = end.epochSecond
        val n = now.epochSecond
        assertEquals("$s,$s,$e,$e,$n,$n,$n", expand("{utc},{start},{utcend},{end},{lutc},{now},{timestamp}"))
    }

    @Test fun dollarForms() {
        assertEquals("$s-${end.epochSecond}-${now.epochSecond}", expand("\${start}-\${end}-\${timestamp}"))
    }

    @Test fun durationAndOffset() {
        assertEquals("3600|60|10800|180|3", expand("{duration}|{duration:60}|{offset}|{offset:60}|{offset:3600}"))
    }

    @Test fun durationUsesClampedEnd() {
        val r = Catchup.m3u(live, M3uCatchup("append", 3, "?d={duration}"), start, start.plusSeconds(7200), start.plusSeconds(600), ZoneOffset.UTC)
        assertEquals("$live?d=600", url(r))
    }

    @Test fun utcDateFields() {
        assertEquals("2026|03|10|18|30|05", expand("{Y}|{m}|{d}|{H}|{M}|{S}"))
    }

    @Test fun formattedForms() {
        assertEquals("20260310183005", expand("{utc:YmdHMS}"))
        assertEquals("2026-03-10:18-30", expand("{start:Y-m-d:H-M}"))
        assertEquals("2026-03-10T19:30:05", expand("{utcend:Y-m-dTH:M:S}"))
        assertEquals("21", expand("{now:H}"))
    }

    @Test fun unknownPlaceholdersStay() {
        assertEquals("{foo}-\${bar}-{duration:0}-{Y:x}-$s", expand("{foo}-\${bar}-{duration:0}-{Y:x}-{utc}"))
    }

    @Test fun repeatedPlaceholdersAllExpand() {
        assertEquals("$s/$s", expand("{utc}/{utc}"))
    }
}
