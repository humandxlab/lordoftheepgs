package com.lordoftheepgs.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

class RecentQueriesTest {
    @Test fun newestFirstWithoutRepeats() {
        val l = RecentQueries.add(RecentQueries.add(emptyList(), "news"), "sport")
        assertEquals(listOf("sport", "news"), l)
        assertEquals(listOf("NEWS", "sport"), RecentQueries.add(l, " NEWS "))
    }

    @Test fun ignoresTinyAndCaps() {
        assertEquals(emptyList(), RecentQueries.add(emptyList(), " a "))
        var l = emptyList<String>()
        repeat(30) { l = RecentQueries.add(l, "query $it") }
        assertEquals(RecentQueries.MAX, l.size)
        assertEquals("query 29", l.first())
    }
}
