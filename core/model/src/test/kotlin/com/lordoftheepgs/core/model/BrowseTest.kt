package com.lordoftheepgs.core.model

import com.lordoftheepgs.core.testing.Fixtures
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BrowseTest {
    private val now = Fixtures.now
    private val schedules = Fixtures.schedules()

    @Test fun nowNextShowsMinutesLeftAndProgress() {
        val row = Browse.nowNext(Fixtures.harbourNews, schedules.getValue(Fixtures.harbourNews.id), now)
        assertEquals("Harbour Tonight", row.now?.title)
        assertEquals("Weather Desk", row.next?.title)
        assertEquals(50, row.minutesLeft)
        assertEquals(10f / 60f, row.progress!!, 0.001f)
    }

    @Test fun channelWithNoListingsStillHasARow() {
        val row = Browse.nowNext(Fixtures.cityCulture, emptyList(), now)
        assertEquals(null, row.now)
        assertEquals(Fixtures.cityCulture, row.channel)
    }

    @Test fun liveBeatsCatchUpAndDetailsOfferTheRightActions() {
        val live = Browse.details(Fixtures.harbourNews, Fixtures.harbourTonight, now, isFavorite = true)
        assertEquals(AiringState.Live, live.state)
        assertEquals(listOf(DetailAction.Watch, DetailAction.StartOver, DetailAction.Record, DetailAction.RemoveFromFavorites), live.actions)
        val earlier = schedules.getValue(Fixtures.harbourNews.id).first()
        assertEquals(AiringState.CatchUp, Browse.state(earlier, Fixtures.harbourNews, now))
        assertEquals(AiringState.Past, Browse.state(earlier, Fixtures.testChannel.copy(id = Fixtures.harbourNews.id), now))
        val upcoming = Browse.details(Fixtures.harbourNews, Fixtures.weatherDesk, now, isFavorite = false)
        assertEquals(listOf(DetailAction.Remind, DetailAction.Record, DetailAction.AddToFavorites), upcoming.actions)
    }

    @Test fun catchUpEndsAtTheArchiveWindow() {
        val old = Airing("old", Fixtures.harbourNews.id, "Old", Instant.parse("2026-12-05T00:00:00Z"), Instant.parse("2026-12-05T01:00:00Z"))
        assertEquals(AiringState.Past, Browse.state(old, Fixtures.harbourNews, now))
    }

    @Test fun filtersAndSearch() {
        val filters = Browse.filters(Fixtures.lineup)
        assertEquals(ChannelFilter.All, filters.first())
        assertTrue(ChannelFilter.Group("Hockey") in filters)
        assertEquals(listOf(Fixtures.sportsEast, Fixtures.sportsWest), Browse.apply(ChannelFilter.Group("Hockey"), Fixtures.lineup, emptyList(), emptyList()))
        assertEquals(listOf(Fixtures.sportsWest), Browse.apply(ChannelFilter.Favorites, Fixtures.lineup, listOf(Fixtures.sportsWest.id), emptyList()))
        assertEquals(listOf(Fixtures.sportsEast, Fixtures.sportsWest), Browse.searchChannels("north sports", Fixtures.lineup))
        assertEquals(listOf("124"), Browse.searchChannels("12", Fixtures.lineup).map { it.displayNumber })
        assertFalse(Browse.searchProgrammes("weather", schedules, now).isEmpty())
    }
}
