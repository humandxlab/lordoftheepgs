package com.lordoftheepgs.core.model

/** Sleep timer. Immutable: [extend] returns a new timer. Times are epoch/elapsed millis from one clock. */
class SleepTimer private constructor(val endMs: Long) {
    constructor(durationMin: Int, nowMs: Long) : this(nowMs + durationMin.coerceAtLeast(0) * MINUTE_MS)

    fun remaining(nowMs: Long): Long = (endMs - nowMs).coerceAtLeast(0L)

    fun extend(minutes: Int): SleepTimer = SleepTimer(endMs + minutes.coerceAtLeast(0) * MINUTE_MS)

    fun expired(nowMs: Long): Boolean = nowMs >= endMs

    /** True in the last [WARNING_MS] before the end, until it expires. */
    fun warning(nowMs: Long): Boolean = remaining(nowMs).let { it in 1..WARNING_MS }

    override fun equals(other: Any?) = other is SleepTimer && other.endMs == endMs
    override fun hashCode() = endMs.hashCode()

    companion object {
        const val MINUTE_MS = 60_000L
        const val WARNING_MS = 60_000L
        /** Choices offered to the viewer, in minutes. */
        val PRESETS = listOf(15, 30, 45, 60, 90, 120)
    }
}
