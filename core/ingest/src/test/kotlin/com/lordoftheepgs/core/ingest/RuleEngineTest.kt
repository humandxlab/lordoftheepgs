package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ChannelId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RuleEngineTest {
    private fun ch(id: String, name: String, vararg groups: String) = Channel(ChannelId("s:$id"), name, null, groups.toList())
    private val lineup = listOf(
        ch("1", "CA | Harbour News FHD", "CA | News"),
        ch("2", "US: Northline Sports East HD", "Sports"),
        ch("3", "Northline Sports West (4K)", "Sports"),
        ch("4", "City Culture +1 HD", "Entertainment"),
        ch("5", "Late Night Adult", "Adult"),
    )

    @Test fun cleanNamesKeepsEastWestAndPlusOne() {
        val r = RuleEngine.apply(lineup, listOf(Rule.CleanNames()))
        assertEquals(listOf("Harbour News", "Northline Sports East", "Northline Sports West", "City Culture +1", "Late Night Adult"), r.visible.map { it.name })
        assertEquals(4, r.changes.size)
    }

    @Test fun crossListKeepsTheProviderGroup() {
        val r = RuleEngine.apply(lineup, listOf(Rule.CrossList(Selector.NameMatches("Northline Sports"), "NHL")))
        assertEquals(listOf("Sports", "NHL"), r.visible[1].groups)
    }

    @Test fun contentFilterHidesWithAReason() {
        val r = RuleEngine.apply(lineup, listOf(Rule.ContentFilter(listOf("adult"))))
        assertEquals("Content filter: adult", r.hidden[ChannelId("s:5")])
        assertTrue(r.visible.none { it.id == ChannelId("s:5") })
    }

    @Test fun groupOrderPutsChosenGroupsFirstAndKeepsTheRestStable() {
        val r = RuleEngine.apply(lineup, listOf(Rule.GroupOrder(listOf("Sports", "CA | News"))))
        assertEquals(listOf("2", "3", "1", "4", "5"), r.visible.map { it.id.value.substringAfter(':') })
    }

    @Test fun renameAndRenameGroup() {
        val r = RuleEngine.apply(lineup, listOf(Rule.Rename(Selector.Id(ChannelId("s:4")), "City Culture East +1"), Rule.RenameGroup("CA | News", "News")))
        assertEquals("City Culture East +1", r.visible[3].name)
        assertEquals(listOf("News"), r.visible[0].groups)
    }
}
