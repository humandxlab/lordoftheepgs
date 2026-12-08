package com.lordoftheepgs.core.model

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SchedulingTest {
    private val a = ChannelId("src:a")
    private val b = ChannelId("src:b")
    private val c = ChannelId("src:c")
    private val created = Instant.parse("2026-10-01T00:00:00Z")
    private val zero = Duration.ZERO

    private fun t(s: String) = Instant.parse(s)
    private fun airing(id: String, ch: ChannelId, title: String, start: String, end: String) = Airing(id, ch, title, t(start), t(end))

    @Test
    fun timeSlotAcrossTorontoFallBack() {
        val rule = RecordingRule.TimeSlot(
            "slot", created, a, LocalTime.of(0, 30), Duration.ofHours(3),
            setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY), ZoneId.of("America/Toronto"), zero, zero,
        )
        val plan = RecordingPlanner.plan(listOf(rule), emptyMap(), t("2026-10-31T00:00:00Z"), t("2026-11-03T00:00:00Z"), 1)
        assertEquals(
            listOf(
                t("2026-10-31T04:30:00Z") to t("2026-10-31T07:30:00Z"),
                t("2026-11-01T04:30:00Z") to t("2026-11-01T07:30:00Z"), // 00:30 EDT to 02:30 EST: three real hours across the repeated hour
                t("2026-11-02T05:30:00Z") to t("2026-11-02T08:30:00Z"), // 00:30 EST
            ),
            plan.jobs.map { it.start to it.end },
        )
        assertTrue(plan.conflicts.isEmpty())
    }

    @Test
    fun defaultPaddingIsTwoBeforeFiveAfter() {
        val rule = RecordingRule.Once("o", created, a, t("2026-12-09T02:00:00Z"), t("2026-12-09T03:00:00Z"))
        val job = RecordingPlanner.plan(listOf(rule), emptyMap(), t("2026-12-09T00:00:00Z"), t("2026-12-10T00:00:00Z"), 1).jobs.single()
        assertEquals(t("2026-12-09T01:58:00Z"), job.start)
        assertEquals(t("2026-12-09T03:05:00Z"), job.end)
    }

    @Test
    fun sameChannelOverlapsFromDifferentRulesMerge() {
        val a1 = airing("1", a, "Show", "2026-12-09T02:00:00Z", "2026-12-09T03:00:00Z")
        val a2 = airing("2", a, "Show", "2026-12-09T03:00:00Z", "2026-12-09T04:00:00Z")
        val rules = listOf(
            RecordingRule.ForAiring("r1", created, a, "Show", a1.start, a1.end),
            RecordingRule.Series("r2", created.plusSeconds(5), a, "show"),
        )
        val plan = RecordingPlanner.plan(rules, mapOf(a to listOf(a1, a2)), t("2026-12-09T00:00:00Z"), t("2026-12-10T00:00:00Z"), 1)
        val job = plan.jobs.single()
        assertEquals(t("2026-12-09T01:58:00Z"), job.start)
        assertEquals(t("2026-12-09T04:05:00Z"), job.end)
        assertEquals(listOf("r1", "r2"), job.ruleIds)
        assertTrue(plan.conflicts.isEmpty())
    }

    @Test
    fun conflictKeepsEarlierRuleAndReportsTheRest() {
        val older = RecordingRule.Once("old", created, a, t("2026-12-09T02:00:00Z"), t("2026-12-09T03:00:00Z"))
        val newer = RecordingRule.Once("new", created.plusSeconds(60), b, t("2026-12-09T02:30:00Z"), t("2026-12-09T03:30:00Z"))
        val later = RecordingRule.Once("later", created.plusSeconds(120), c, t("2026-12-09T05:00:00Z"), t("2026-12-09T06:00:00Z"))
        val plan = RecordingPlanner.plan(listOf(newer, later, older), emptyMap(), t("2026-12-09T00:00:00Z"), t("2026-12-10T00:00:00Z"), 1)
        assertEquals(listOf("old", "later"), plan.jobs.flatMap { it.ruleIds })
        val conflict = plan.conflicts.single()
        assertEquals(listOf("new"), conflict.rejected.ruleIds)
        assertEquals(listOf("old"), conflict.blockedBy.flatMap { it.ruleIds })
        assertEquals(2, RecordingPlanner.plan(listOf(newer, older), emptyMap(), t("2026-12-09T00:00:00Z"), t("2026-12-10T00:00:00Z"), 2).jobs.size)
    }

    @Test
    fun seriesWithoutChannelMatchesAcrossChannels() {
        val schedules = mapOf(
            a to listOf(airing("a1", a, "Hockey Live", "2026-12-09T02:00:00Z", "2026-12-09T04:30:00Z")),
            b to listOf(airing("b1", b, "Hockey Night", "2026-12-09T06:00:00Z", "2026-12-09T08:00:00Z"), airing("b2", b, "News", "2026-12-09T08:00:00Z", "2026-12-09T09:00:00Z")),
            c to listOf(airing("c1", c, "Cooking", "2026-12-09T10:00:00Z", "2026-12-09T11:00:00Z")),
        )
        val plan = RecordingPlanner.plan(listOf(RecordingRule.Series("s", created, null, "hockey")), schedules, t("2026-12-09T00:00:00Z"), t("2026-12-10T00:00:00Z"), 1)
        assertEquals(listOf(a, b), plan.jobs.map { it.channelId })
        assertEquals(listOf("Hockey Live", "Hockey Night"), plan.jobs.map { it.title })
    }

    @Test
    fun reminderDueAndNext() {
        val now = t("2026-12-09T01:10:00Z")
        val soon = Reminder("x1", a, "Soon", t("2026-12-09T01:10:30Z"))
        val later = Reminder("x2", a, "Later", t("2026-12-09T03:00:00Z"), leadTime = Duration.ofMinutes(5))
        val started = Reminder("x3", a, "Started", t("2026-12-09T01:00:00Z"))
        val all = listOf(later, started, soon)
        assertEquals(listOf(soon), ReminderPlanner.due(all, now))
        assertEquals(later, ReminderPlanner.next(all, now))
        assertEquals(t("2026-12-09T02:55:00Z"), later.fireAt)
        assertNull(ReminderPlanner.next(listOf(started), now))
    }

    @Test
    fun reanchorFollowsMovesAndKeepsVanished() {
        val moved = Reminder("old-1", a, "Film", t("2026-12-09T02:00:00Z"), autoSwitch = true)
        val tooFar = Reminder("old-2", a, "Doc", t("2026-12-09T02:00:00Z"))
        val gone = Reminder("old-3", a, "Gone", t("2026-12-09T02:00:00Z"))
        val schedules = mapOf(
            a to listOf(
                airing("new-1", a, "Film", "2026-12-09T03:30:00Z", "2026-12-09T05:00:00Z"),
                airing("new-2", a, "Doc", "2026-12-09T05:00:00Z", "2026-12-09T06:00:00Z"),
            ),
        )
        val (m, f, g) = ReminderPlanner.reanchor(listOf(moved, tooFar, gone), schedules)
        assertEquals("new-1", m.airingId)
        assertEquals(t("2026-12-09T03:30:00Z"), m.start)
        assertTrue(m.autoSwitch)
        assertEquals(ReminderStatus.NoLongerListed, f.status)
        assertEquals(ReminderStatus.NoLongerListed, g.status)
        assertEquals("old-3", g.airingId)
        assertTrue(ReminderPlanner.due(listOf(g), t("2026-12-09T02:00:00Z")).isEmpty())
    }
}
