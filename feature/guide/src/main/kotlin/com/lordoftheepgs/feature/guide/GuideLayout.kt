package com.lordoftheepgs.feature.guide

import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.ChannelId
import java.time.Duration
import java.time.Instant

/** The visible time window of the grid. */
data class GuideWindow(val start: Instant, val end: Instant) {
    val minutes: Long get() = Duration.between(start, end).toMinutes()

    companion object {
        /**
         * Starts at the half hour before [now], minus [back] slots so recent airings (catch-up) are in the
         * grid: Left from the live cell then reaches earlier airings instead of the channel column.
         */
        fun around(now: Instant, slotMinutes: Long = 30, slots: Int = 4, back: Int = 1): GuideWindow {
            val slotSeconds = slotMinutes * 60
            val floored = Instant.ofEpochSecond(now.epochSecond - Math.floorMod(now.epochSecond, slotSeconds))
            val start = floored.minusSeconds(slotSeconds * back)
            return GuideWindow(start, start.plusSeconds(slotSeconds * slots))
        }
    }
}

/** One cell in a guide row, already clipped to the window. */
sealed interface GuideCell {
    val start: Instant
    val end: Instant

    data class Programme(val airing: Airing, override val start: Instant, override val end: Instant) : GuideCell

    /** A contiguous span with no listing. Still selectable: selecting it tunes the channel. */
    data class Gap(val channelId: ChannelId, override val start: Instant, override val end: Instant) : GuideCell
}

object GuideLayout {
    /** Clips [airings] to [window] and fills uncovered spans with one gap cell each. */
    fun row(channelId: ChannelId, airings: List<Airing>, window: GuideWindow): List<GuideCell> {
        val cells = mutableListOf<GuideCell>()
        var cursor = window.start
        for (airing in airings.sortedBy { it.start }) {
            if (!airing.end.isAfter(window.start) || !airing.start.isBefore(window.end)) continue
            val start = maxOf(airing.start, window.start)
            val end = minOf(airing.end, window.end)
            if (start.isAfter(cursor)) cells += GuideCell.Gap(channelId, cursor, start)
            if (end.isAfter(maxOf(start, cursor))) {
                cells += GuideCell.Programme(airing, maxOf(start, cursor), end)
                cursor = end
            }
        }
        if (cursor.isBefore(window.end)) cells += GuideCell.Gap(channelId, cursor, window.end)
        return cells
    }
}
