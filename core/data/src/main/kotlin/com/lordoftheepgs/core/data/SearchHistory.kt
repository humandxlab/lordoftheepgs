package com.lordoftheepgs.core.data

import android.content.Context
import android.content.SharedPreferences
import com.lordoftheepgs.core.model.RecentQueries

/** The last 20 searches, kept in SharedPreferences (no database). Newest first. */
class SearchHistory(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(context.applicationContext.getSharedPreferences("search_history", Context.MODE_PRIVATE))

    fun recent(): List<String> =
        prefs.getString(KEY, null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()

    /** Records [query]; returns the new list. Blank and one-letter queries are ignored. */
    fun add(query: String): List<String> {
        val next = RecentQueries.add(recent(), query.replace('\n', ' '))
        prefs.edit().putString(KEY, next.joinToString("\n")).apply()
        return next
    }

    fun clear() {
        prefs.edit().remove(KEY).apply()
    }

    private companion object {
        const val KEY = "queries"
    }
}
