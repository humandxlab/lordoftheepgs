package com.lordoftheepgs.core.model

/** D-pad seeking: a tap steps 10 seconds, holding steps 30. */
object SeekSteps {
    const val TAP_MS = 10_000L
    const val HOLD_MS = 30_000L

    /** Position after one step, kept inside [0, durationMs] (or just at least 0 when the length is unknown). */
    fun target(positionMs: Long, durationMs: Long, forward: Boolean, held: Boolean): Long {
        val step = if (held) HOLD_MS else TAP_MS
        val moved = if (forward) positionMs + step else positionMs - step
        val floor = moved.coerceAtLeast(0L)
        return if (durationMs > 0) floor.coerceAtMost(durationMs) else floor
    }

    /** "1:05:09" or "5:09". Negative values are shown as zero. */
    fun clock(ms: Long): String {
        val total = (ms.coerceAtLeast(0L)) / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}
