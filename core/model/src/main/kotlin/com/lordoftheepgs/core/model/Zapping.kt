package com.lordoftheepgs.core.model

/** Channel up and down through the current list, wrapping at the ends, as on a cable box. */
class ChannelNavigator(private val channels: List<Channel>) {
    fun next(from: ChannelId?): Channel? = step(from, +1)
    fun previous(from: ChannelId?): Channel? = step(from, -1)

    /** Exact number first; otherwise the closest higher number, so "12" lands on 13 when 12 doesn't exist. */
    fun byNumber(number: String): Channel? {
        channels.firstOrNull { it.displayNumber == number }?.let { return it }
        val n = number.toDoubleOrNull() ?: return null
        return channels.mapNotNull { c -> c.displayNumber?.toDoubleOrNull()?.let { it to c } }
            .filter { it.first >= n }
            .minByOrNull { it.first }?.second
    }

    private fun step(from: ChannelId?, delta: Int): Channel? {
        if (channels.isEmpty()) return null
        val i = channels.indexOfFirst { it.id == from }
        if (i < 0) return channels.first()
        return channels[(i + delta).mod(channels.size)]
    }
}

/**
 * Number keys typed on the remote. Digits collect until [commitAfterMillis] passes with no new key,
 * or [maxDigits] are typed; then the number commits. Time is passed in so tests need no clock.
 */
class NumberEntry(private val commitAfterMillis: Long = 1_800, private val maxDigits: Int = 5) {
    var digits: String = ""
        private set
    private var lastKeyAt = 0L

    /** Returns the number to tune when this key completes it, else null. */
    fun type(digit: Char, nowMillis: Long): String? {
        require(digit.isDigit())
        if (digits.isNotEmpty() && nowMillis - lastKeyAt > commitAfterMillis) digits = ""
        digits += digit
        lastKeyAt = nowMillis
        return if (digits.length >= maxDigits) commit() else null
    }

    /** Called by a timer tick: commits when the pause is long enough. */
    fun tick(nowMillis: Long): String? =
        if (digits.isNotEmpty() && nowMillis - lastKeyAt >= commitAfterMillis) commit() else null

    /** OK pressed while typing commits right away. */
    fun commit(): String? = digits.ifEmpty { null }.also { digits = "" }

    fun clear() { digits = "" }
}
