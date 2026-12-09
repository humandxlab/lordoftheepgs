package com.lordoftheepgs.core.model

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Day jumping on the guide time axis. Offsets are minutes added to the base window. */
object GuideDayJump {
    const val DAY_MINUTES = 24L * 60

    /**
     * New offset after a jump of [direction] (+1 forward, -1 back). Tries a full day, then the window length, and
     * only moves when the shifted window still overlaps the data [dataStart]..[dataEnd]; otherwise returns [current].
     */
    fun nextOffset(
        current: Long,
        direction: Int,
        baseStart: Instant,
        windowMinutes: Long,
        dataStart: Instant?,
        dataEnd: Instant?,
    ): Long {
        if (dataStart == null || dataEnd == null || direction == 0) return current
        val dir = if (direction > 0) 1 else -1
        for (step in listOf(DAY_MINUTES, windowMinutes)) {
            val candidate = current + dir * step
            val start = baseStart.plus(Duration.ofMinutes(candidate))
            val end = start.plus(Duration.ofMinutes(windowMinutes))
            if (start.isBefore(dataEnd) && end.isAfter(dataStart)) return candidate
        }
        return current
    }

    /** "Tomorrow", "Yesterday", "Today" or "Wed 10 Dec" for the day at [windowStart]. */
    fun dayLabel(windowStart: Instant, now: Instant, zone: ZoneId): String {
        val day = windowStart.atZone(zone).toLocalDate()
        val today = now.atZone(zone).toLocalDate()
        return when (java.time.temporal.ChronoUnit.DAYS.between(today, day)) {
            0L -> "Today"
            1L -> "Tomorrow"
            -1L -> "Yesterday"
            else -> DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH).format(day)
        }
    }
}
