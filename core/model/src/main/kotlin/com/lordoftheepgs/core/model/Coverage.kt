package com.lordoftheepgs.core.model

import java.time.Instant

/**
 * Accepted schedule for one channel.
 *
 * After [freshnessDeadline] the listings are still shown but marked stale.
 * From [retainedCoverageEnd] onwards nothing is shown: that time is a gap.
 */
data class ChannelCoverage(
    val channelId: ChannelId,
    val airings: List<Airing>,
    val freshnessDeadline: Instant,
    val retainedCoverageEnd: Instant,
) {
    init {
        require(airings.all { it.channelId == channelId }) { "Coverage for $channelId holds another channel's airing" }
        require(airings.zipWithNext().all { (a, b) -> !a.start.isAfter(b.start) }) { "Airings must be sorted by start" }
    }
}

/** An immutable, published snapshot of the guide. Replaced atomically, never edited in place. */
data class Generation(
    val id: String,
    val fetchedAt: Instant,
    val acceptedAt: Instant,
    val coverage: Map<ChannelId, ChannelCoverage>,
)

/** What the guide shows for one channel at one moment. */
sealed interface Slot {
    val channelId: ChannelId

    data class Listed(val airing: Airing, val stale: Boolean) : Slot {
        override val channelId: ChannelId get() = airing.channelId
    }

    /** A contiguous span with no usable listing. A null bound means the gap is open on that side. */
    data class Gap(override val channelId: ChannelId, val start: Instant?, val end: Instant?) : Slot
}

object GuideResolver {
    /** The slot covering [at] on [channelId], judged as of [now]. The channel stays tunable either way. */
    fun slotAt(coverage: ChannelCoverage?, channelId: ChannelId, at: Instant, now: Instant): Slot {
        if (coverage == null) return Slot.Gap(channelId, null, null)
        val usable = coverage.airings.filter { it.start.isBefore(coverage.retainedCoverageEnd) }
        val hit = usable.firstOrNull { it.covers(at) }
        if (hit != null && at.isBefore(coverage.retainedCoverageEnd)) {
            return Slot.Listed(hit, stale = now.isAfter(coverage.freshnessDeadline))
        }
        val previousEnd = usable.filter { !it.end.isAfter(at) }.maxOfOrNull { minOf(it.end, coverage.retainedCoverageEnd) }
        val gapStart = when {
            !at.isBefore(coverage.retainedCoverageEnd) -> maxOf(previousEnd ?: coverage.retainedCoverageEnd, coverage.retainedCoverageEnd)
            else -> previousEnd
        }
        val nextStart = usable.filter { it.start.isAfter(at) }.minOfOrNull { it.start }
        return Slot.Gap(channelId, gapStart, nextStart)
    }
}
