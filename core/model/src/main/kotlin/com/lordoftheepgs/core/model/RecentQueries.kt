package com.lordoftheepgs.core.model

/** Pure list logic for the recent searches: newest first, no repeats, capped. */
object RecentQueries {
    const val MAX = 20

    fun add(current: List<String>, query: String, max: Int = MAX): List<String> {
        val q = query.trim()
        if (q.length < 2) return current
        return (listOf(q) + current.filterNot { it.equals(q, ignoreCase = true) }).take(max)
    }
}
