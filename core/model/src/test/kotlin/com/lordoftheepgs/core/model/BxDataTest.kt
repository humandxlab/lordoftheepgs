package com.lordoftheepgs.core.model

import com.lordoftheepgs.core.testing.Fixtures
import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BxDataTest {
    private val t0 = Instant.parse("2026-12-09T01:10:00Z")
    private val c1 = ChannelId("s:1")
    private val c2 = ChannelId("s:2")

    private fun airing(id: String, ch: ChannelId, title: String, startMin: Long, lenMin: Long = 60) =
        Airing(id, ch, title, t0.plus(Duration.ofMinutes(startMin)), t0.plus(Duration.ofMinutes(startMin + lenMin)))

    @Test
    fun `normalise drops case accents punctuation and episode noise`() {
        assertEquals("cafe nights", Watchlist.normalise("Café Nights!"))
        assertEquals("the show", Watchlist.normalise("The Show (New)"))
        assertEquals("the show", Watchlist.normalise("The Show S2 E4 Pilot"))
    }

    @Test
    fun `follow matches any channel or one channel`() {
        val a = airing("a", c1, "The Show", 10)
        val b = airing("b", c2, "the show", 20)
        val any = Watchlist.follow(a)
        val one = Watchlist.follow(a, anyChannel = false, mode = FollowMode.Record)
        assertTrue(Watchlist.matches(any, b))
        assertFalse(Watchlist.matches(one, b))
        assertEquals(one, Watchlist.match(listOf(any, one), a))
        assertEquals(setOf("a", "b"), Watchlist.flagged(listOf(any), listOf(a, b)).keys)
        assertTrue(Watchlist.flagged(emptyList(), listOf(a)).isEmpty())
        assertFalse(Watchlist.isFollowed(listOf(one), b))
    }

    @Test
    fun `sports puts live first then favourites then time`() {
        val sports = Channel(c1, "Sportsnet", "1", listOf("Sports"))
        val other = Channel(c2, "Drama", "2", listOf("Entertainment"))
        val airings = listOf(
            airing("late", c1, "Bruins vs Leafs", 300),
            airing("fav", c1, "Maple Leafs Hockey", 600),
            airing("live", c1, "Boxing Night", -30),
            airing("drama", c2, "Soap", 5),
            airing("fixture", c2, "Arsenal vs Chelsea", 100),
            airing("over", c1, "Old Game", -200, 60),
        )
        val ev = SportsView.events(listOf(sports, other), airings, t0, listOf("maple leafs"))
        assertEquals(listOf("live", "fav", "fixture", "late"), ev.map { it.airing.id })
        assertEquals("maple leafs", ev[1].favourite)
        assertTrue(ev[0].live)
    }

    @Test
    fun `schedule groups by local day`() {
        val zone = Fixtures.toronto
        val list = listOf(airing("a", c1, "A", 0), airing("b", c1, "B", 60 * 24), airing("c", c1, "C", 60 * 48))
        val days = ScheduleDays.group(list, t0, zone)
        assertEquals(listOf("Today", "Tomorrow"), days.take(2).map { it.label })
        assertEquals("Thursday Dec 10", days[2].label)
    }

    @Test
    fun `trash expires after seven days`() {
        val d = t0
        assertFalse(RecordingTrash.isExpired(d, d.plus(Duration.ofDays(6))))
        assertTrue(RecordingTrash.isExpired(d, d.plus(Duration.ofDays(7))))
        assertEquals(7, RecordingTrash.daysLeft(d, d))
        assertEquals(1, RecordingTrash.daysLeft(d, d.plus(Duration.ofDays(6)).plusSeconds(5)))
        assertEquals(0, RecordingTrash.daysLeft(d, d.plus(Duration.ofDays(9))))
        assertNull(Recording("i", c1, "n", "t", d, d.plusSeconds(1), RecordingStatus.Done).deletedAt)
    }
}
