package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ChannelId
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WizardTest {
    private fun id(n: String) = ChannelId("s:$n")
    private fun ch(n: String, name: String, group: String, epg: String? = null) =
        Channel(id(n), name, null, listOf(group), epgChannelId = epg)

    private val lineup = listOf(
        ch("1", "CA | Harbour News FHD", "CA | News", "harbour.ca"),
        ch("2", "CA | Northern Hockey Night HD", "CA | Sports", "hockey.ca"),
        ch("3", "CA | Northern Hockey Night FHD", "CA | Sports", "hockey.ca"),
        ch("4", "US: Lakers Courtside HD", "US | Sports", "lakers.us"),
        ch("5", "US: Coastline Weather", "US | News"),
        ch("6", "US: Bay Bruins Network 4K", "US | Sports", "bruins.us"),
        ch("7", "US: Bay Bruins Network HD", "US | Sports", "bruins.us"),
        ch("8", "UK - Thames News", "UK | News", "thames.uk"),
        ch("9", "UK | Premier League Live", "UK | Sports", "pl.uk"),
        ch("10", "FR|Canal Nord HD", "FR | General", "canal.fr"),
        ch("11", "FR|Sport Paris", "FR | Sports", "sportparis.fr"),
        ch("12", "[DE] Berlin Kanal", "DE Unterhaltung", "berlin.de"),
        ch("13", "[DE] Hamburg Sport", "Sport", "hamburg.de"),
        ch("14", "Christmas Classics", "Movies"),
        ch("15", "CA | Xmas Yule Log", "CA | Entertainment"),
        ch("16", "Late Night XXX Club", "Adult"),
        ch("17", "Mature Drama Collection TV-MA", "Movies"),
        ch("18", "Cartoon Corner", "Kids"),
        ch("19", "Northline Sports East HD", "Sports", "northline.east"),
        ch("20", "Northline Sports West HD", "Sports", "northline.west"),
        ch("21", "MLS Match Day", "Sports"),
        ch("22", "F1 Grand Prix Channel", "Sports"),
        ch("23", "NFL RedZone", "Sports"),
        ch("24", "City Culture +1 HD", "Entertainment", "culture"),
        ch("25", "Adult Swim Reruns", "Kids"),
        ch("26", "Ice Classics", "Hockey"),
    )
    private fun by(n: String) = lineup.first { it.id == id(n) }

    // 1
    @Test fun detectsRegionsFromAllPrefixStyles() {
        val scan = Wizard.scanRegions(lineup)
        val counts = scan.regions.associate { it.code to it.channels }
        assertEquals(4, counts["CA"])
        assertEquals(4, counts["US"])
        assertEquals(2, counts["UK"])
        assertEquals(2, counts["FR"])
        assertEquals(2, counts["DE"])
        assertEquals(scan.regions.sumOf { it.channels } + scan.unlabelled, lineup.size)
        assertNull(Wizard.regionOf(by("14")))
    }

    @Test fun lineupHidesOtherRegionsButKeepsSportsAndUnlabelled() {
        val s = Wizard.lineup(lineup, listOf("CA", "US", "UK"))
        assertEquals(setOf(id("10"), id("12")), s.hidden.map { it.channelId }.toSet())
        assertEquals(setOf(id("11"), id("13")), s.keptSports.toSet())
        assertTrue(s.hidden.all { it.reason.contains("CA, US, UK") })
        val order = s.rules.map { it.rule }.filterIsInstance<Rule.GroupOrder>().single()
        assertEquals("CA | News", order.groups.first())
        assertTrue(order.groups.indexOf("CA | Entertainment") < order.groups.indexOf("US | News"))
        val r = RuleEngine.apply(lineup, s.rules.toRules())
        assertEquals(setOf(id("10"), id("12")), r.hidden.keys)
        assertTrue(r.visible.any { it.id == id("14") })
    }

    @Test fun noChosenRegionsChangesNothing() {
        val s = Wizard.lineup(lineup, emptyList())
        assertTrue(s.rules.isEmpty() && s.hidden.isEmpty())
    }

    // 2
    @Test fun suggestsSportAndHolidayCrossListsWithEvidence() {
        val g = Wizard.groups(lineup).crossLists.associateBy { it.group }
        assertTrue(id("2") in g.getValue("NHL").channels && id("6") in g.getValue("NHL").channels)
        assertTrue(id("26") in g.getValue("NHL").channels)
        assertTrue(g.getValue("NHL").evidence.getValue(id("26")).contains("group"))
        assertEquals(listOf(id("4")), g.getValue("NBA").channels)
        assertEquals(listOf(id("21")), g.getValue("MLS").channels)
        assertEquals(listOf(id("22")), g.getValue("F1").channels)
        assertEquals(listOf(id("23")), g.getValue("NFL").channels)
        assertEquals(listOf(id("9")), g.getValue("Soccer").channels)
        assertEquals(setOf(id("14"), id("15")), g.getValue("Holiday").channels.toSet())
        assertTrue(g.getValue("Holiday").seasonal)
        assertFalse("MLB" in g)
    }

    @Test fun crossListRulesAddGroupsAndKeepProviderGroup() {
        val rules = Wizard.groups(lineup).crossLists.flatMap { it.rules }.toRules()
        val r = RuleEngine.apply(lineup, rules)
        val hockey = r.visible.first { it.id == id("2") }
        assertEquals(listOf("CA | Sports", "NHL"), hockey.groups)
        assertEquals(listOf("Hockey", "NHL"), r.visible.first { it.id == id("26") }.groups)
        assertTrue(r.visible.none { it.id == id("18") && it.groups.size > 1 })
    }

    @Test fun smallGroupsAreFlaggedNotApplied() {
        val small = Wizard.groups(lineup).smallGroups.associateBy { it.group }
        assertTrue("Adult" in small && "Kids" in small && "Movies" in small)
        assertFalse("Sports" in small)
        assertEquals(1, small.getValue("Adult").count)
        val merge = small.getValue("Adult").mergeInto("Movies")
        assertEquals(WizardStep.GROUPS, merge.single().step)
        assertEquals(Rule.RenameGroup("Adult", "Movies"), merge.single().rule)
    }

    // 3
    @Test fun previewKeepsEastWestCityAndPlusOne() {
        val p = Wizard.names(lineup).previews.associate { it.channelId to it.after }
        assertEquals("Northline Sports East", p[id("19")])
        assertEquals("Northline Sports West", p[id("20")])
        assertEquals("City Culture +1", p[id("24")])
        assertEquals("Harbour News", p[id("1")])
        assertFalse(id("18") in p)
    }

    @Test fun duplicatePrefersGuideDataThenQuality() {
        val dups = Wizard.names(lineup, withGuide = setOf(id("2"))).duplicates.associateBy { it.cleanName }
        val hockey = dups.getValue("Northern Hockey Night")
        assertEquals(id("2"), hockey.keep)
        assertEquals(listOf(id("3")), hockey.hide)
        assertTrue(hockey.reason.contains("guide data"))
        val bruins = dups.getValue("Bay Bruins Network")
        assertEquals(id("6"), bruins.keep)
        assertTrue(bruins.reason.contains("4K"))
        assertEquals(2, dups.size)
        val r = RuleEngine.apply(lineup, dups.values.flatMap { it.rules }.toRules())
        assertEquals(setOf(id("3"), id("7")), r.hidden.keys)
        assertTrue(r.hidden.getValue(id("7")).startsWith("Duplicate of"))
    }

    @Test fun channelsWithoutGuideIdOrWithDifferentEastWestAreNotDuplicates() {
        val twins = listOf(ch("a", "Same Name HD", "G"), ch("b", "Same Name FHD", "G"))
        assertTrue(Wizard.names(twins).duplicates.isEmpty())
        assertTrue(Wizard.names(lineup).duplicates.none { it.cleanName.contains("Northline") })
    }

    // 4
    private val guide = listOf(
        XmltvChannel("harbour.ca", listOf("Harbour News"), null),
        XmltvChannel("thames.news", listOf("Thames News"), null),
        XmltvChannel("canal.a", listOf("Canal Nord"), null),
        XmltvChannel("canal.b", listOf("Canal Nord"), null),
        XmltvChannel("weather.a", listOf("Coastline Weather Network"), null),
    )

    @Test fun matchingReviewKeepsExactJoinsAndWithholdsAmbiguous() {
        val review = Wizard.matching(listOf(by("1"), by("8"), by("10"), by("5")), guide)
        assertEquals(mapOf(id("1") to "harbour.ca"), review.alreadyJoined)
        val items = review.items.associateBy { it.channelId }
        val thames = items.getValue(id("8"))
        assertEquals("thames.news", thames.recommended?.xmltvId)
        assertTrue(thames.candidates.first().evidenceText.contains("equals guide channel"))
        val canal = items.getValue(id("10"))
        assertTrue(canal.ambiguous)
        assertNull(canal.recommended)
        val weather = items.getValue(id("5"))
        assertNull(weather.recommended)
        assertTrue(weather.candidates.first().evidenceText.contains("similar"))
    }

    @Test fun acceptedMatchesBecomeOverridesAndBadChoicesAreIgnored() {
        val review = Wizard.matching(listOf(by("8"), by("10")), guide)
        assertEquals(mapOf(id("8") to "thames.news"), review.acceptRecommended())
        val picked = review.accept(mapOf(id("10") to "canal.b", id("8") to "nonsense.id"))
        assertEquals(mapOf(id("10") to "canal.b"), picked)
    }

    // 5
    @Test fun gapsExplainEachCase() {
        val now = Instant.parse("2026-12-08T12:00:00Z")
        val chs = listOf(
            ch("n", "No Id", "G"),
            ch("m", "Missing", "G", "ghost"),
            ch("s", "Soon", "G", "soon"),
            ch("o", "Old", "G", "old"),
            ch("e", "Empty", "G", "empty"),
            ch("f", "Fine", "G", "fine"),
        )
        val ends = mapOf(
            id("s") to now.plusSeconds(3600 * 5),
            id("o") to now.minusSeconds(60),
            id("f") to now.plusSeconds(3600 * 72),
        )
        val gaps = Wizard.gaps(chs, setOf("SOON", "old", "empty", "fine"), ends, now).associate { it.channelId to it.reason }
        assertEquals(
            mapOf(
                id("n") to Wizard.GapReason.NoGuideId,
                id("m") to Wizard.GapReason.IdNotInGuide,
                id("s") to Wizard.GapReason.GuideEndsSoon,
                id("o") to Wizard.GapReason.Stale,
                id("e") to Wizard.GapReason.EmptyFeed,
            ),
            gaps,
        )
    }

    @Test fun emptyFeedWhenGuideHasNoChannelsAtAll() {
        val now = Instant.parse("2026-12-08T12:00:00Z")
        val g = Wizard.gaps(listOf(by("1"), by("5")), emptySet(), emptyMap(), now).associate { it.channelId to it.reason }
        assertEquals(Wizard.GapReason.EmptyFeed, g[id("1")])
        assertEquals(Wizard.GapReason.NoGuideId, g[id("5")])
    }

    // 6
    @Test fun contentFilterIsOffByDefault() {
        val s = Wizard.contentFilter(lineup)
        assertTrue(s.exclusions.isEmpty() && s.rules.isEmpty() && s.ongoingRule == null)
    }

    @Test fun contentFilterUsesExplicitWordsOnlyAndNamesTheWord() {
        val s = Wizard.contentFilter(lineup, enabled = true)
        assertEquals(listOf(id("16")), s.exclusions.map { it.channelId })
        assertEquals("xxx", s.exclusions.single().matchedWord)
        assertTrue(s.exclusions.single().reason.contains("'xxx'"))
        val r = RuleEngine.apply(lineup, s.rules.toRules())
        assertEquals(setOf(id("16")), r.hidden.keys)
        assertTrue(r.visible.any { it.id == id("17") } && r.visible.any { it.id == id("25") })
    }

    // report and undo
    @Test fun changeReportGroupsByStepAndUndoRemovesOnlyThatStep() {
        val rules = Wizard.lineup(lineup, listOf("CA", "US", "UK")).rules +
            Wizard.groups(lineup).crossLists.flatMap { it.rules } +
            Wizard.names(lineup).cleanRules +
            Wizard.names(lineup, setOf(id("2"))).duplicates.flatMap { it.rules } +
            Wizard.contentFilter(lineup, true).rules
        val before = RuleEngine.apply(lineup, emptyList())
        val after = RuleEngine.apply(lineup, rules.toRules())
        val report = ChangeReport.build(before, after, rules)

        assertEquals(2, report.byStep.getValue(WizardStep.LINEUP).count)
        assertEquals(3, report.byStep.getValue(WizardStep.NAMES).entries.count { it.kind == ChangeKind.Hidden } + 1)
        assertEquals(1, report.byStep.getValue(WizardStep.CONTENT_FILTER).count)
        assertTrue(report.byStep.getValue(WizardStep.GROUPS).entries.all { it.kind == ChangeKind.GroupsChanged })
        assertNull(report.byStep[null])
        assertEquals(report.total, report.byStep.values.sumOf { it.entries.size })

        val undone = undo(rules, WizardStep.LINEUP)
        assertTrue(undone.none { it.step == WizardStep.LINEUP })
        assertEquals(rules.count { it.step != WizardStep.LINEUP }, undone.size)
        val back = ChangeReport.build(after, RuleEngine.apply(lineup, undone.toRules()), rules)
        val restored = back.byStep.getValue(WizardStep.LINEUP).entries
        assertEquals(2, restored.size)
        assertTrue(restored.all { it.kind == ChangeKind.Restored })
    }

    @Test fun originalsAreNeverDeleted() {
        val rules = Wizard.lineup(lineup, listOf("CA")).rules + Wizard.names(lineup).cleanRules
        val r = RuleEngine.apply(lineup, rules.toRules())
        assertEquals(lineup.size, r.visible.size + r.hidden.size)
        assertNotNull(r.hidden.values.firstOrNull())
    }
}
