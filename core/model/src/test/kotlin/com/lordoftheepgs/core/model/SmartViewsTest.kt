package com.lordoftheepgs.core.model

import com.lordoftheepgs.core.testing.Fixtures
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SmartViewsTest {
    private fun ch(id: String, name: String, groups: List<String> = emptyList(), catchup: Boolean = false) =
        Channel(ChannelId("s:$id"), name, id, groups, catchup = if (catchup) CatchupCapability(2) else null)

    @Test fun englishAndFrenchCategories() {
        val c = ch("1", "Plain")
        assertTrue(SmartViews.matches(SmartView.Movies, c, listOf("Feature Film")))
        assertTrue(SmartViews.matches(SmartView.Movies, c, listOf("Cinéma")))
        assertTrue(SmartViews.matches(SmartView.Sports, c, listOf("Hockey")))
        assertTrue(SmartViews.matches(SmartView.Sports, c, listOf("SPORTIF")))
        assertTrue(SmartViews.matches(SmartView.Kids, c, listOf("Enfants")))
        assertTrue(SmartViews.matches(SmartView.Kids, c, listOf("Children's")))
        assertTrue(SmartViews.matches(SmartView.News, c, listOf("Actualités")))
        assertTrue(SmartViews.matches(SmartView.News, c, listOf("Nouvelles")))
        assertTrue(SmartViews.matches(SmartView.News, c, listOf("Info")))
    }

    @Test fun groupsAndNamesCount() {
        assertTrue(SmartViews.matches(SmartView.News, ch("1", "Harbour News")))
        assertTrue(SmartViews.matches(SmartView.Sports, ch("2", "X", groups = listOf("CA | Sports HD"))))
    }

    @Test fun wordStartsPreventAccidentalHits() {
        val c = ch("1", "Transport Weekly", groups = listOf("Informercial"))
        assertFalse(SmartViews.matches(SmartView.Sports, c))
        assertFalse(SmartViews.matches(SmartView.News, c))
        assertFalse(SmartViews.matches(SmartView.Movies, ch("2", "Pop Cinderella Hits").copy(name = "Cinder")))
    }

    @Test fun catchupUsesCapability() {
        assertTrue(SmartViews.matches(SmartView.Catchup, ch("1", "A", catchup = true)))
        assertFalse(SmartViews.matches(SmartView.Catchup, ch("2", "A")))
    }

    @Test fun filtersListOnlyNonEmptyViewsAndFoldGroups() {
        val f = Browse.filters(Fixtures.lineup, favorites = listOf(Fixtures.sportsWest.id), smartViews = true)
        assertEquals(listOf(ChannelFilter.All, ChannelFilter.Favorites, ChannelFilter.Recents), f.take(3))
        assertTrue(ChannelFilter.Smart(SmartView.Sports) in f)
        assertTrue(ChannelFilter.Smart(SmartView.News) in f)
        assertTrue(ChannelFilter.Smart(SmartView.Catchup) in f)
        assertFalse(ChannelFilter.Smart(SmartView.Kids) in f)
        assertFalse(ChannelFilter.Group("Sports") in f)
        assertTrue(ChannelFilter.Group("Hockey") in f)
        assertTrue(f.indexOf(ChannelFilter.Smart(SmartView.Catchup)) < f.indexOf(ChannelFilter.Group("Hockey")))
    }

    @Test fun defaultViewsAreAllThenThePlaylistsGroups() {
        val f = Browse.filters(Fixtures.lineup)
        assertEquals(ChannelFilter.All, f.first())
        assertTrue(f.none { it is ChannelFilter.Smart || it == ChannelFilter.Recents || it == ChannelFilter.Favorites })
        assertTrue(ChannelFilter.Group("Hockey") in f)
        assertTrue(ChannelFilter.Favorites in Browse.filters(Fixtures.lineup, favorites = listOf(Fixtures.sportsWest.id)))
    }

    @Test fun applyUsesProgrammeCategories() {
        val cats = mapOf(Fixtures.cityCulture.id to listOf("Movie"))
        assertEquals(listOf(Fixtures.cityCulture), Browse.apply(ChannelFilter.Smart(SmartView.Movies), Fixtures.lineup, emptyList(), emptyList(), cats))
        assertEquals(emptyList(), Browse.apply(ChannelFilter.Smart(SmartView.Movies), Fixtures.lineup, emptyList(), emptyList()))
        assertEquals(
            listOf(Fixtures.harbourNews, Fixtures.sportsEast),
            Browse.apply(ChannelFilter.Smart(SmartView.Catchup), Fixtures.lineup, emptyList(), emptyList()),
        )
    }

    @Test fun defaultViewMapsToFilter() {
        assertEquals(ChannelFilter.All, DefaultGuideView.All.toFilter())
        assertEquals(ChannelFilter.Smart(SmartView.Catchup), DefaultGuideView.Catchup.toFilter())
        DefaultGuideView.entries.forEach { it.toFilter() }
    }
}
