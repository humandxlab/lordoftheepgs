package com.lordoftheepgs.core.model

import java.time.Duration
import java.time.Instant

/** Deleted recordings stay restorable for [RETENTION]; then they are purged for good. */
object RecordingTrash {
    val RETENTION: Duration = Duration.ofDays(7)

    fun expiresAt(deletedAt: Instant): Instant = deletedAt.plus(RETENTION)

    fun isExpired(deletedAt: Instant, now: Instant): Boolean = !now.isBefore(expiresAt(deletedAt))

    /** Whole days left, rounded up, never negative. */
    fun daysLeft(deletedAt: Instant, now: Instant): Int {
        val left = Duration.between(now, expiresAt(deletedAt))
        if (left.isNegative || left.isZero) return 0
        return ((left.seconds + 86_399) / 86_400).toInt()
    }
}
