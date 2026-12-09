package com.lordoftheepgs.core.model

/**
 * Detects a key pressed twice within [windowMs]. Feed every press with its timestamp;
 * [onPress] returns true on the second press and then resets, so a third press starts over.
 */
class DoublePress(private val windowMs: Long = 600) {
    private var last = Long.MIN_VALUE

    fun onPress(nowMs: Long): Boolean {
        val hit = last != Long.MIN_VALUE && nowMs - last in 0..windowMs
        last = if (hit) Long.MIN_VALUE else nowMs
        return hit
    }

    fun reset() { last = Long.MIN_VALUE }
}
