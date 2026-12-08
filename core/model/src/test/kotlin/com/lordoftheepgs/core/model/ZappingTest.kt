package com.lordoftheepgs.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ZappingTest {
    private fun ch(n: String) = Channel(ChannelId("s:$n"), "Channel $n", n)
    private val nav = ChannelNavigator(listOf(ch("7"), ch("13"), ch("24"), ch("124")))

    @Test fun channelUpAndDownWrap() {
        assertEquals("13", nav.next(ChannelId("s:7"))?.displayNumber)
        assertEquals("7", nav.next(ChannelId("s:124"))?.displayNumber)
        assertEquals("124", nav.previous(ChannelId("s:7"))?.displayNumber)
        assertEquals("7", nav.next(null)?.displayNumber)
    }

    @Test fun numberEntryFindsExactOrNextHigher() {
        assertEquals("24", nav.byNumber("24")?.displayNumber)
        assertEquals("13", nav.byNumber("12")?.displayNumber)
        assertNull(nav.byNumber("500"))
    }

    @Test fun digitsCommitAfterAPause() {
        val entry = NumberEntry(commitAfterMillis = 1_000)
        assertNull(entry.type('2', 0))
        assertNull(entry.type('4', 400))
        assertNull(entry.tick(1_000))
        assertEquals("24", entry.tick(1_400))
        assertEquals("", entry.digits)
    }

    @Test fun aLongPauseStartsANewNumberAndMaxDigitsCommits() {
        val entry = NumberEntry(commitAfterMillis = 1_000, maxDigits = 3)
        entry.type('9', 0)
        assertNull(entry.type('1', 5_000))
        assertEquals("1", entry.digits)
        entry.type('2', 5_100)
        assertEquals("124", entry.type('4', 5_200))
    }

    @Test fun lastChannelFollowsSuccessfulTunesOnly() {
        val a = TuneArbiter(ChannelId("s:7"))
        a.onResult(a.request(ChannelId("s:24")), ChannelId("s:24"), true)
        a.onResult(a.request(ChannelId("s:13")), ChannelId("s:13"), false)
        assertEquals(ChannelId("s:7"), a.lastChannel())
        assertEquals(ChannelId("s:24"), a.playing)
    }
}
