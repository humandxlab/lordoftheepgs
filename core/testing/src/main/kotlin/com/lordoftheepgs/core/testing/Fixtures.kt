package com.lordoftheepgs.core.testing

import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.CatchupCapability
import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ChannelId
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * The synthetic lineup from the EPG-BUILD acceptance matrix (A1 to A10).
 * Names and shows are invented. Times are fixed so tests are deterministic.
 */
object Fixtures {
    val toronto: ZoneId = ZoneId.of("America/Toronto")

    /** Tuesday 8 December 2026, 8:10 p.m. in Toronto. */
    val now: Instant = Instant.parse("2026-12-09T01:10:00Z")

    fun clockAt(at: Instant = now): Clock = Clock.fixed(at, ZoneOffset.UTC)

    private const val SOURCE = "fixture"
    private fun id(number: String) = ChannelId("$SOURCE:$number")

    val harbourNews = Channel(id("7"), "Harbour News", "7", listOf("CA | News"), epgChannelId = "harbour.news", catchup = CatchupCapability(3))
    val sportsEast = Channel(id("24"), "Northline Sports East", "24", listOf("Sports", "Hockey"), epgChannelId = "northline.east", catchup = CatchupCapability(3))
    val cityCulture = Channel(id("42"), "City Culture", "42", listOf("Entertainment"))
    val testChannel = Channel(id("67"), "Test Channel", "67", listOf("Other"), epgChannelId = "test.channel")
    val sportsWest = Channel(id("124"), "Northline Sports West", "124", listOf("Sports", "Hockey"), epgChannelId = "northline.west")

    val lineup: List<Channel> = listOf(harbourNews, sportsEast, cityCulture, testChannel, sportsWest)

    /** Channels whose fixture player fails every tune. */
    val failingChannels: Set<ChannelId> = setOf(testChannel.id)

    /** Channels whose fixture player answers slowly on demand. */
    val slowChannels: Set<ChannelId> = setOf(sportsWest.id)

    private val dayStart: Instant = Instant.parse("2026-12-09T00:00:00Z") // 7:00 p.m. Toronto

    /** 7: "Harbour Tonight" covers now (8:00 to 9:00 p.m.), "Weather Desk" at 9:00 p.m. */
    val harbourTonight = Airing("7-harbour-tonight", harbourNews.id, "Harbour Tonight", Instant.parse("2026-12-09T01:00:00Z"), Instant.parse("2026-12-09T02:00:00Z"))
    val weatherDesk = Airing("7-weather-desk", harbourNews.id, "Weather Desk", Instant.parse("2026-12-09T02:00:00Z"), Instant.parse("2026-12-09T02:30:00Z"))

    /** 24: the 8:00 to 8:30 p.m. airing used by the partial-refresh check (A7). */
    val sportsEastPregame = Airing("24-pregame", sportsEast.id, "Pre-game Show", Instant.parse("2026-12-09T01:00:00Z"), Instant.parse("2026-12-09T01:30:00Z"))

    /** Schedules for normal channels, running 96 hours past [now]. 42 has none on purpose. */
    fun schedules(): Map<ChannelId, List<Airing>> {
        val horizon = now.plus(Duration.ofHours(96))
        return mapOf(
            harbourNews.id to listOf(airingsBefore(harbourNews.id, "Evening Brief", harbourTonight.start), listOf(harbourTonight, weatherDesk), filler(harbourNews.id, "News Hour", weatherDesk.end, horizon, 60)).flatten(),
            sportsEast.id to listOf(airingsBefore(sportsEast.id, "Sports Desk", sportsEastPregame.start), listOf(sportsEastPregame), filler(sportsEast.id, "Hockey Live", sportsEastPregame.end, horizon, 150)).flatten(),
            testChannel.id to filler(testChannel.id, "Colour Bars", dayStart, horizon, 120),
            sportsWest.id to filler(sportsWest.id, "Sports Desk West", dayStart, horizon, 90),
        )
    }

    private fun airingsBefore(channelId: ChannelId, title: String, end: Instant): List<Airing> =
        filler(channelId, title, dayStart, end, 30)

    private fun filler(channelId: ChannelId, title: String, from: Instant, until: Instant, minutes: Long): List<Airing> {
        val out = mutableListOf<Airing>()
        var start = from
        while (start.isBefore(until)) {
            val end = minOf(start.plus(Duration.ofMinutes(minutes)), until)
            out += Airing("${channelId.value}-${start.epochSecond}", channelId, title, start, end)
            start = end
        }
        return out
    }
}
