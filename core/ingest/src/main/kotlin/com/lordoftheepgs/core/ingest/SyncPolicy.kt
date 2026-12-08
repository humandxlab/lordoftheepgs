package com.lordoftheepgs.core.ingest

import java.time.Duration
import java.time.Instant
import kotlin.random.Random

/** What the scheduler knows about a source's guide refreshes. */
data class SyncState(
    val lastSuccess: Instant? = null,
    val lastAttempt: Instant? = null,
    val consecutiveFailures: Int = 0,
)

/** Pure scheduling policy for guide refresh. Randomness is injected so tests are deterministic. */
class SyncPolicy(private val random: Random = Random.Default) {

    /**
     * When the next refresh should run. The result may be in the past, meaning "due now".
     * After failures it backs off from the last attempt; otherwise it is one [interval] after the last success.
     * With [refreshOnAppStart] set, an app start ([isAppStart]) makes a healthy source due immediately.
     * Never sooner than [MIN_GAP] after the last attempt.
     */
    fun nextRun(
        state: SyncState,
        now: Instant,
        interval: Duration = DEFAULT_INTERVAL,
        refreshOnAppStart: Boolean = false,
        isAppStart: Boolean = false,
    ): Instant {
        val lastAttempt = state.lastAttempt
        val base = when {
            state.consecutiveFailures > 0 -> (lastAttempt ?: now).plus(backoff(state.consecutiveFailures))
            state.lastSuccess == null -> now
            isAppStart && refreshOnAppStart -> now
            else -> state.lastSuccess.plus(interval)
        }
        val floor = lastAttempt?.plus(MIN_GAP) ?: base
        return maxOf(base, floor)
    }

    /** 15 minutes doubling per failure, capped at 6 hours, then +/-10% jitter. */
    fun backoff(consecutiveFailures: Int): Duration {
        val steps = (consecutiveFailures - 1).coerceIn(0, 10)
        val raw = minOf(BACKOFF_START.multipliedBy(1L shl steps), BACKOFF_CAP)
        val factor = 1.0 + (random.nextDouble() * 2 - 1) * JITTER
        return Duration.ofMillis((raw.toMillis() * factor).toLong())
    }

    /** True when there has been no successful refresh for more than 36 hours, or never. */
    fun isStale(lastSuccess: Instant?, now: Instant): Boolean =
        lastSuccess == null || Duration.between(lastSuccess, now) > STALE_AFTER

    /**
     * Whether a background download may open another stream. [activeStreams] counts all open connections.
     * With more than one connection allowed, one stays free for watching; with one, any open stream blocks.
     * An unknown or non-positive limit is treated as one connection.
     */
    fun canStartDownload(activeStreams: Int, maxConnections: Int): Boolean {
        val limit = if (maxConnections < 1) 1 else maxConnections
        return if (limit > 1) activeStreams < limit - 1 else activeStreams < 1
    }

    companion object {
        val DEFAULT_INTERVAL: Duration = Duration.ofHours(24)
        val ALLOWED_INTERVALS: List<Duration> = listOf(6L, 12L, 24L, 48L).map(Duration::ofHours)
        val MIN_GAP: Duration = Duration.ofMinutes(15)
        val BACKOFF_START: Duration = Duration.ofMinutes(15)
        val BACKOFF_CAP: Duration = Duration.ofHours(6)
        val STALE_AFTER: Duration = Duration.ofHours(36)
        private const val JITTER = 0.10

        /** The user's pick in hours, or the default when it is not one of 6/12/24/48. */
        fun intervalOf(hours: Int): Duration =
            ALLOWED_INTERVALS.firstOrNull { it.toHours() == hours.toLong() } ?: DEFAULT_INTERVAL
    }
}
