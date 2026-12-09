package com.lordoftheepgs.core.ingest

import java.time.DateTimeException
import java.time.ZoneId
import java.time.ZoneOffset

/** Pure helpers for rebuilding catch-up inputs from what the lineup stored. */
object CatchupSupport {
    /** The Xtream stream id from a stored live URL: the last path segment without its extension. Null if it isn't numeric. */
    fun xtreamStreamId(streamUrl: String): Long? {
        val last = streamUrl.substringBefore('?').substringBefore('#').trimEnd('/').substringAfterLast('/')
        return last.substringBeforeLast('.').toLongOrNull()?.takeIf { it >= 0 }
    }

    /** The server's zone from its stored id; UTC when missing or unreadable. */
    fun zoneOrUtc(id: String?): ZoneId =
        if (id.isNullOrBlank()) ZoneOffset.UTC else try { ZoneId.of(id.trim()) } catch (e: DateTimeException) { ZoneOffset.UTC }

    /** M3U catch-up from stored columns; null when the channel has no archive (days <= 0). */
    fun m3uCatchup(mode: String?, source: String?, days: Int?): M3uCatchup? =
        if (days != null && days > 0) M3uCatchup(mode ?: "default", days, source) else null
}
