package com.lordoftheepgs.core.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** One day of a single channel's schedule. */
data class ScheduleDay(val date: LocalDate, val label: String, val airings: List<Airing>)

object ScheduleDays {
    fun label(date: LocalDate, today: LocalDate): String = when (date) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        today.minusDays(1) -> "Yesterday"
        else -> date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US) + " " +
            date.month.getDisplayName(TextStyle.SHORT, Locale.US) + " " + date.dayOfMonth
    }

    /** Airings sorted and grouped by their start day in [zone]. */
    fun group(airings: Collection<Airing>, now: Instant, zone: ZoneId): List<ScheduleDay> {
        val today = now.atZone(zone).toLocalDate()
        return airings.sortedBy { it.start }
            .groupBy { it.start.atZone(zone).toLocalDate() }
            .map { (d, list) -> ScheduleDay(d, label(d, today), list) }
            .sortedBy { it.date }
    }
}
