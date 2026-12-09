package com.lordoftheepgs.core.model

import java.time.Duration
import java.time.Instant

enum class RecordingStatus { Scheduled, Recording, Done, Failed, Cancelled }

/** One recording, planned or made. [start] and [end] include padding. [filePath] is set once recording begins. */
data class Recording(
    val id: String,
    val channelId: ChannelId,
    val channelName: String,
    val title: String,
    val start: Instant,
    val end: Instant,
    val status: RecordingStatus,
    val filePath: String? = null,
    val sizeBytes: Long = 0,
    /** A short failure code such as "disk_full" or "stream_lost", never a URL. */
    val error: String? = null,
    /** Set when the recording is in the trash; null otherwise. */
    val deletedAt: Instant? = null,
)

/** Recording preferences. Defaults: start 1 minute early, stop 3 minutes late, one connection. */
data class DvrSettings(
    val startEarlyMinutes: Int = 1,
    val stopLateMinutes: Int = 3,
    val maxConcurrent: Int = 1,
    /** Folder recordings go to, for example a USB drive's app folder. Null means the default (app storage). */
    val storageRoot: String? = null,
) {
    val startEarly: Duration get() = Duration.ofMinutes(startEarlyMinutes.toLong())
    val stopLate: Duration get() = Duration.ofMinutes(stopLateMinutes.toLong())

    fun sanitised(): DvrSettings = DvrSettings(
        startEarlyMinutes.coerceIn(0, 30),
        stopLateMinutes.coerceIn(0, 60),
        maxConcurrent.coerceIn(1, 8),
        storageRoot?.trim()?.takeIf { it.isNotEmpty() },
    )
}

/** Padding and timing arithmetic for recordings. */
object RecordingTiming {
    fun paddedStart(start: Instant, early: Duration): Instant = start.minus(early)
    fun paddedEnd(end: Instant, late: Duration): Instant = end.plus(late)

    /** Time left to record at [now], never negative. */
    fun remaining(now: Instant, end: Instant): Duration =
        if (now.isBefore(end)) Duration.between(now, end) else Duration.ZERO

    /** When the alarm should fire: the start, or just after [now] when the start has already passed. */
    fun alarmAt(start: Instant, now: Instant, minLead: Duration = Duration.ofSeconds(2)): Instant =
        if (start.isAfter(now.plus(minLead))) start else now.plus(minLead)
}

object DvrFormat {
    /** "812 MB", "2.3 GB": one decimal from GB up, whole numbers below. */
    fun bytes(n: Long): String {
        val v = n.coerceAtLeast(0)
        val kb = 1024.0
        return when {
            v < 1024 -> "$v B"
            v < 1024 * 1024 -> "${(v / kb).toLong()} KB"
            v < 1024L * 1024 * 1024 -> "${(v / kb / kb).toLong()} MB"
            else -> String.format(java.util.Locale.US, "%.1f GB", v / kb / kb / kb)
        }
    }
}
