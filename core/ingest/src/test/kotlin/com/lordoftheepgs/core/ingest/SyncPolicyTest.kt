package com.lordoftheepgs.core.ingest

import java.time.Duration
import java.time.Instant
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SyncPolicyTest {
    private val now = Instant.parse("2026-03-10T12:00:00Z")
    private val policy = SyncPolicy(Random(1))

    /** Random that always returns the middle of the range, so jitter is zero. */
    private val noJitter = SyncPolicy(object : Random() {
        override fun nextBits(bitCount: Int) = 0
        override fun nextDouble() = 0.5
    })

    @Test fun neverSyncedIsDueNow() {
        assertEquals(now, policy.nextRun(SyncState(), now))
    }

    @Test fun nextRunIsOneIntervalAfterSuccess() {
        val ok = now.minus(Duration.ofHours(2))
        val s = SyncState(lastSuccess = ok, lastAttempt = ok)
        assertEquals(ok.plus(Duration.ofHours(24)), policy.nextRun(s, now))
        assertEquals(ok.plus(Duration.ofHours(6)), policy.nextRun(s, now, SyncPolicy.intervalOf(6)))
        assertEquals(ok.plus(Duration.ofHours(48)), policy.nextRun(s, now, SyncPolicy.intervalOf(48)))
    }

    @Test fun intervalChoicesAreLimited() {
        listOf(6, 12, 24, 48).forEach { assertEquals(Duration.ofHours(it.toLong()), SyncPolicy.intervalOf(it)) }
        assertEquals(Duration.ofHours(24), SyncPolicy.intervalOf(5))
    }

    @Test fun refreshOnAppStartMakesHealthySourceDue() {
        val ok = now.minus(Duration.ofHours(1))
        val s = SyncState(ok, ok)
        assertEquals(now, policy.nextRun(s, now, refreshOnAppStart = true, isAppStart = true))
        // Flag off, or not an app start: normal schedule.
        assertEquals(ok.plus(Duration.ofHours(24)), policy.nextRun(s, now, refreshOnAppStart = false, isAppStart = true))
        assertEquals(ok.plus(Duration.ofHours(24)), policy.nextRun(s, now, refreshOnAppStart = true, isAppStart = false))
    }

    @Test fun appStartRefreshStillWaitsFifteenMinutesAfterLastAttempt() {
        val ok = now.minus(Duration.ofMinutes(5))
        val s = SyncState(ok, ok)
        assertEquals(ok.plus(Duration.ofMinutes(15)), policy.nextRun(s, now, refreshOnAppStart = true, isAppStart = true))
    }

    @Test fun backoffDoublesFromFifteenMinutes() {
        val hours = listOf(1, 2, 3, 4, 5).map { noJitter.backoff(it).toMinutes() }
        assertEquals(listOf(15L, 30L, 60L, 120L, 240L), hours)
    }

    @Test fun backoffIsCappedAtSixHours() {
        assertEquals(Duration.ofHours(6), noJitter.backoff(6))
        assertEquals(Duration.ofHours(6), noJitter.backoff(40))
    }

    @Test fun jitterStaysWithinTenPercent() {
        val p = SyncPolicy(Random(42))
        repeat(500) {
            val d = p.backoff(3).toMillis()
            assertTrue(d in 54 * 60_000L..66 * 60_000L, "was $d")
        }
    }

    @Test fun failureSchedulesFromLastAttempt() {
        val attempt = now.minus(Duration.ofMinutes(1))
        val s = SyncState(lastSuccess = now.minus(Duration.ofHours(30)), lastAttempt = attempt, consecutiveFailures = 2)
        assertEquals(attempt.plus(Duration.ofMinutes(30)), noJitter.nextRun(s, now))
    }

    @Test fun neverMoreOftenThanEveryFifteenMinutes() {
        val attempt = now
        val s = SyncState(lastAttempt = attempt, consecutiveFailures = 1)
        repeat(200) {
            val next = SyncPolicy(Random(it)).nextRun(s, now)
            assertFalse(next.isBefore(attempt.plus(Duration.ofMinutes(15))))
        }
    }

    @Test fun staleAfterThirtySixHours() {
        assertFalse(policy.isStale(now.minus(Duration.ofHours(36)), now))
        assertTrue(policy.isStale(now.minus(Duration.ofHours(36)).minusSeconds(1), now))
        assertFalse(policy.isStale(now.minus(Duration.ofHours(2)), now))
        assertTrue(policy.isStale(null, now))
    }

    @Test fun downloadLeavesOneConnectionForWatching() {
        assertTrue(policy.canStartDownload(0, 3))
        assertTrue(policy.canStartDownload(1, 3))
        assertFalse(policy.canStartDownload(2, 3))
        assertTrue(policy.canStartDownload(0, 2))
        assertFalse(policy.canStartDownload(1, 2))
    }

    @Test fun singleConnectionRefusesWhenStreamPlaying() {
        assertTrue(policy.canStartDownload(0, 1))
        assertFalse(policy.canStartDownload(1, 1))
        assertTrue(policy.canStartDownload(0, 0))
        assertFalse(policy.canStartDownload(1, 0))
    }
}
