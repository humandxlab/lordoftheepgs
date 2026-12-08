package com.lordoftheepgs.core.model

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** Guide time labels in the viewer's named zone. Built by hand to avoid locale-specific spacing. */
object TimeLabels {
    fun clock(at: Instant, zone: ZoneId): String {
        val t = ZonedDateTime.ofInstant(at, zone)
        val hour12 = if (t.hour % 12 == 0) 12 else t.hour % 12
        val minute = t.minute.toString().padStart(2, '0')
        val half = if (t.hour < 12) "AM" else "PM"
        return "$hour12:$minute $half"
    }

    /** Disambiguates repeated wall-clock times on a fall-back day, e.g. "1:30 AM EDT" vs "1:30 AM EST". */
    fun clockWithZone(at: Instant, zone: ZoneId): String {
        val t = ZonedDateTime.ofInstant(at, zone)
        val abbreviation = t.format(java.time.format.DateTimeFormatter.ofPattern("zzz", java.util.Locale.US))
        return "${clock(at, zone)} $abbreviation"
    }
}
