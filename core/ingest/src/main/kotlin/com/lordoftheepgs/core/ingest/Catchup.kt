package com.lordoftheepgs.core.ingest

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Outcome of building a catch-up URL. */
sealed interface CatchupResult {
    data class Url(val url: String) : CatchupResult
    data class Unsupported(val reason: String) : CatchupResult
}

/** Builds archive playback URLs for past airings, for Xtream sources and M3U `catchup` modes. */
object Catchup {
    /** Xtream catch-up through [XtreamUrls.timeshift]. [archiveDays] of 0 means the channel keeps no archive. */
    fun xtream(
        urls: XtreamUrls,
        streamId: Long,
        archiveDays: Int,
        start: Instant,
        end: Instant,
        now: Instant,
        serverZone: ZoneId,
        extension: String = "ts",
    ): CatchupResult {
        val window = window(start, end, now, archiveDays) ?: return CatchupResult.Unsupported(lastReason)
        val minutes = maxOf(1L, (window.seconds + 59) / 60)
        return CatchupResult.Url(urls.timeshift(streamId, start, minutes, serverZone, extension))
    }

    /** Catch-up for an M3U entry. [serverZone] only matters for the `xc` mode. */
    fun m3u(
        liveUrl: String,
        catchup: M3uCatchup?,
        start: Instant,
        end: Instant,
        now: Instant,
        serverZone: ZoneId = ZoneOffset.UTC,
    ): CatchupResult {
        if (catchup == null) return CatchupResult.Unsupported("Channel has no catch-up")
        val window = window(start, end, now, catchup.days) ?: return CatchupResult.Unsupported(lastReason)
        val ctx = Ctx(start, minOf(end, now), now, window)
        val source = catchup.source?.trim()?.ifEmpty { null }
        return when (val mode = catchup.mode.trim().lowercase()) {
            "default", "append" -> {
                if (source == null) return CatchupResult.Unsupported("Catch-up source missing")
                val expanded = expand(source, ctx)
                // A full URL in catchup-source stands alone; anything else is appended to the live URL.
                val isAbsolute = expanded.startsWith("http://", true) || expanded.startsWith("https://", true)
                CatchupResult.Url(if (isAbsolute) expanded else liveUrl + expanded)
            }
            "shift" -> {
                val sep = if ('?' in liveUrl) '&' else '?'
                CatchupResult.Url("$liveUrl${sep}utc=${ctx.start.epochSecond}&lutc=${now.epochSecond}")
            }
            "flussonic", "fs" -> flussonic(liveUrl, ctx)
            "xc" -> xc(liveUrl, ctx, serverZone)
            else -> CatchupResult.Unsupported("Unknown catch-up mode: $mode")
        }
    }

    /** Start over: catch-up of a live programme, from its start to now. */
    fun startOverXtream(
        urls: XtreamUrls, streamId: Long, archiveDays: Int, programmeStart: Instant, now: Instant,
        serverZone: ZoneId, extension: String = "ts",
    ): CatchupResult = xtream(urls, streamId, archiveDays, programmeStart, now, now, serverZone, extension)

    fun startOverM3u(
        liveUrl: String, catchup: M3uCatchup?, programmeStart: Instant, now: Instant, serverZone: ZoneId = ZoneOffset.UTC,
    ): CatchupResult = m3u(liveUrl, catchup, programmeStart, now, now, serverZone)

    private class Ctx(val start: Instant, val end: Instant, val now: Instant, val duration: Duration)

    // Set by window() when it returns null; Catchup is used from one call at a time per thread of work,
    // so the reason is returned through a thread-local rather than a shared field.
    private val reasonHolder = ThreadLocal<String>()
    private var lastReason: String
        get() = reasonHolder.get() ?: "Outside the archive window"
        set(v) = reasonHolder.set(v)

    private fun window(start: Instant, end: Instant, now: Instant, days: Int): Duration? {
        if (days <= 0) { lastReason = "Channel keeps no archive"; return null }
        if (start.isAfter(now)) { lastReason = "Programme has not started yet"; return null }
        if (start.isBefore(now.minus(Duration.ofDays(days.toLong())))) {
            lastReason = "Outside the $days-day archive window"; return null
        }
        val clamped = minOf(end, now)
        if (!clamped.isAfter(start)) { lastReason = "Programme has no duration"; return null }
        return Duration.between(start, clamped)
    }

    private fun flussonic(liveUrl: String, ctx: Ctx): CatchupResult {
        val query = liveUrl.substringAfter('?', "").let { if (it.isEmpty()) "" else "?$it" }
        val bare = liveUrl.substringBefore('?')
        val slash = bare.lastIndexOf('/')
        if (slash < bare.indexOf("://") + 3) return CatchupResult.Unsupported("Cannot find a stream path in the URL")
        val last = bare.substring(slash + 1)
        val from = ctx.start.epochSecond
        val dur = ctx.duration.seconds
        val name = when {
            last.endsWith(".ts", true) -> "index-$from-$dur.ts"
            last.equals("mpegts", true) -> "archive-$from-$dur.ts"
            else -> "archive-$from-$dur.m3u8"
        }
        return CatchupResult.Url(bare.substring(0, slash + 1) + name + query)
    }

    private val liveShape = Regex("^(https?://[^/]+)/live/([^/]+)/([^/]+)/([^/?]+)$", RegexOption.IGNORE_CASE)

    private fun xc(liveUrl: String, ctx: Ctx, zone: ZoneId): CatchupResult {
        val m = liveShape.matchEntire(liveUrl.substringBefore('?'))
            ?: return CatchupResult.Unsupported("Not an Xtream /live/user/pass/id URL")
        val (base, user, pass, file) = m.destructured
        val minutes = maxOf(1L, (ctx.duration.seconds + 59) / 60)
        val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd:HH-mm").withZone(zone).format(ctx.start)
        return CatchupResult.Url("$base/timeshift/$user/$pass/$minutes/$stamp/$file")
    }

    private val placeholder = Regex("""\$?\{([A-Za-z]+)(?::([^}]*))?\}""")

    private fun expand(template: String, c: Ctx): String = placeholder.replace(template) { m ->
        val name = m.groupValues[1]
        val arg = m.groups[2]?.value
        when (name) {
            "utc", "start" -> time(c.start, arg)
            "utcend", "end" -> time(c.end, arg)
            "lutc", "now", "timestamp" -> time(c.now, arg)
            "duration" -> divided(c.duration.seconds, arg)
            "offset" -> divided(Duration.between(c.start, c.now).seconds, arg)
            "Y", "m", "d", "H", "M", "S" -> if (arg == null) time(c.start, name) else null
            else -> null
        } ?: m.value
    }

    private fun divided(seconds: Long, arg: String?): String? {
        if (arg == null) return seconds.toString()
        val d = arg.toLongOrNull()?.takeIf { it > 0 } ?: return null
        return (seconds / d).toString()
    }

    /** No argument: epoch seconds. Otherwise a pattern where Y m d H M S are UTC fields and other characters stay. */
    private fun time(at: Instant, pattern: String?): String {
        if (pattern == null) return at.epochSecond.toString()
        return buildString {
            for (ch in pattern) {
                val p = when (ch) {
                    'Y' -> "yyyy"; 'm' -> "MM"; 'd' -> "dd"; 'H' -> "HH"; 'M' -> "mm"; 'S' -> "ss"
                    else -> null
                }
                if (p == null) append(ch) else append(DateTimeFormatter.ofPattern(p).withZone(ZoneOffset.UTC).format(at))
            }
        }
    }
}
