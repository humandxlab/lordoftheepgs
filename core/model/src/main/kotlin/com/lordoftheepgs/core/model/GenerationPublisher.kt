package com.lordoftheepgs.core.model

import java.time.Duration
import java.time.Instant

data class PublishReport(
    val generation: Generation,
    val acceptedChannels: Set<ChannelId>,
    /** Channels whose update was rejected; their previous coverage was kept. */
    val rejectedChannels: Map<ChannelId, String>,
    /** Rows for channels outside the lineup, discarded. */
    val discardedChannels: Set<ChannelId>,
)

/**
 * Builds the next generation from a fetched update.
 *
 * Each channel is judged on its own: an invalid update (overlapping airings) is rejected and that
 * channel keeps its last accepted, still-valid coverage, while valid channels publish normally.
 */
object GenerationPublisher {
    fun publish(
        previous: Generation?,
        update: Map<ChannelId, List<Airing>>,
        lineup: Set<ChannelId>,
        newId: String,
        fetchedAt: Instant,
        now: Instant,
        freshness: Duration,
    ): PublishReport {
        val accepted = mutableSetOf<ChannelId>()
        val rejected = mutableMapOf<ChannelId, String>()
        val discarded = update.keys.filterNot { it in lineup }.toSet()
        val coverage = previous?.coverage?.filterKeys { it in lineup }?.toMutableMap() ?: mutableMapOf()

        for ((channelId, airings) in update) {
            if (channelId !in lineup) continue
            val sorted = airings.sortedBy { it.start }
            val problem = validate(channelId, sorted)
            if (problem != null) {
                rejected[channelId] = problem
                continue
            }
            accepted += channelId
            coverage[channelId] = ChannelCoverage(
                channelId = channelId,
                airings = sorted,
                freshnessDeadline = now.plus(freshness),
                retainedCoverageEnd = sorted.maxOfOrNull { it.end } ?: now,
            )
        }

        val generation = Generation(newId, fetchedAt, now, coverage.toMap())
        return PublishReport(generation, accepted, rejected, discarded)
    }

    private fun validate(channelId: ChannelId, sorted: List<Airing>): String? {
        if (sorted.any { it.channelId != channelId }) return "airing filed under the wrong channel"
        val overlap = sorted.zipWithNext().firstOrNull { (a, b) -> a.overlaps(b) }
        return overlap?.let { (a, b) -> "airings ${a.id} and ${b.id} overlap" }
    }
}
