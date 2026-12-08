package com.lordoftheepgs.core.model

import kotlin.math.abs
import kotlin.math.roundToInt

/** A display mode reduced to what matching needs. */
data class DisplayModeInfo(val id: Int, val width: Int, val height: Int, val refreshRate: Float)

object FrameRates {
    private const val TOLERANCE_HZ = 0.1f

    /**
     * The mode whose refresh rate is a whole multiple of [frameRate] (23.976 matches 24 Hz, 59.94
     * matches 60 Hz), at the same resolution as [current] (or as the first mode when null). The
     * lowest multiple wins, then the closest refresh. Null when no mode fits or [frameRate] is unknown.
     */
    fun bestMode(modes: List<DisplayModeInfo>, frameRate: Float, current: DisplayModeInfo? = null): DisplayModeInfo? {
        if (frameRate <= 0f || frameRate.isNaN()) return null
        val ref = current ?: modes.firstOrNull() ?: return null
        var best: DisplayModeInfo? = null
        var bestN = Int.MAX_VALUE
        var bestErr = Float.MAX_VALUE
        for (m in modes) {
            if (m.width != ref.width || m.height != ref.height) continue
            val n = (m.refreshRate / frameRate).roundToInt()
            if (n < 1) continue
            val err = abs(m.refreshRate - n * frameRate)
            if (err > TOLERANCE_HZ) continue
            if (n < bestN || (n == bestN && err < bestErr)) {
                best = m; bestN = n; bestErr = err
            }
        }
        return best
    }
}
