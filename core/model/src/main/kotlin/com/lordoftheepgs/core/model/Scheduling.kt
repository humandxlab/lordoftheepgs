package com.lordoftheepgs.core.model

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/**
 * A standing instruction to record. Every rule has a stable [id] and a [createdAt]; earlier-created
 * rules win when the provider connection limit forces a choice.
 */
sealed class RecordingRule {
    abstract val id: String
    abstract val createdAt: Instant
    abstract val startEarly: Duration
    abstract val stopLate: Duration

    /** A one-off window on one channel, whatever is airing. */
    data class Once(
        override val id: String,
        override val createdAt: Instant,
        val channelId: ChannelId,
        val start: Instant,
        val end: Instant,
        override val startEarly: Duration = DEFAULT_START_EARLY,
        override val stopLate: Duration = DEFAULT_STOP_LATE,
    ) : RecordingRule() {
        init { require(end.isAfter(start)) { "Rule $id must end after it starts" } }
    }

    /** One programme. Follows the schedule if the same title on the same channel moved by under [Reminders.REANCHOR_LIMIT]. */
    data class ForAiring(
        override val id: String,
        override val createdAt: Instant,
        val channelId: ChannelId,
        val title: String,
        val start: Instant,
        val end: Instant,
        override val startEarly: Duration = DEFAULT_START_EARLY,
        override val stopLate: Duration = DEFAULT_STOP_LATE,
    ) : RecordingRule() {
        init { require(end.isAfter(start)) { "Rule $id must end after it starts" } }
    }

    /** Every airing whose title contains [titleMatch] (case-insensitive), on [channelId] or on any channel when null. */
    data class Series(
        override val id: String,
        override val createdAt: Instant,
        val channelId: ChannelId?,
        val titleMatch: String,
        override val startEarly: Duration = DEFAULT_START_EARLY,
        override val stopLate: Duration = DEFAULT_STOP_LATE,
    ) : RecordingRule() {
        init { require(titleMatch.isNotBlank()) { "Series rule $id needs a title match" } }
    }

    /** Recurring wall-clock slot in [zone]; the real length is [duration] of elapsed time, so DST days stay correct. */
    data class TimeSlot(
        override val id: String,
        override val createdAt: Instant,
        val channelId: ChannelId,
        val localTime: LocalTime,
        val duration: Duration,
        val daysOfWeek: Set<DayOfWeek>,
        val zone: ZoneId,
        override val startEarly: Duration = DEFAULT_START_EARLY,
        override val stopLate: Duration = DEFAULT_STOP_LATE,
    ) : RecordingRule() {
        init { require(!duration.isZero && !duration.isNegative) { "Rule $id needs a positive duration" } }
    }

    companion object {
        val DEFAULT_START_EARLY: Duration = Duration.ofMinutes(2)
        val DEFAULT_STOP_LATE: Duration = Duration.ofMinutes(5)
    }
}

/** One recording to make. [start] and [end] include padding. Same-channel overlaps from several rules are one job. */
data class RecordingJob(
    val id: String,
    val channelId: ChannelId,
    val title: String,
    val start: Instant,
    val end: Instant,
    val ruleIds: List<String>,
) {
    fun overlaps(other: RecordingJob): Boolean = start.isBefore(other.end) && other.start.isBefore(end)
}

/** [rejected] could not be scheduled because [blockedBy] already use every allowed connection. */
data class RecordingConflict(val rejected: RecordingJob, val blockedBy: List<RecordingJob>)

data class RecordingPlan(val jobs: List<RecordingJob>, val conflicts: List<RecordingConflict>)

object RecordingPlanner {
    private data class Candidate(val rule: RecordingRule, val channelId: ChannelId, val title: String, val start: Instant, val end: Instant)

    private data class Merged(val channelId: ChannelId, val title: String, val start: Instant, val end: Instant, val rules: List<RecordingRule>)

    /**
     * Jobs overlapping the half-open window [from, to), sorted by start. At most [maxConcurrent] jobs overlap at
     * any instant; rules are admitted in creation order and whatever does not fit is reported as a conflict.
     * Merged jobs take the priority of their earliest-created rule.
     */
    fun plan(
        rules: List<RecordingRule>,
        schedules: Map<ChannelId, List<Airing>>,
        from: Instant,
        to: Instant,
        maxConcurrent: Int,
    ): RecordingPlan {
        require(maxConcurrent > 0) { "maxConcurrent must be positive" }
        val padded = rules.flatMap { candidates(it, schedules, from, to) }
            .filter { padStart(it).isBefore(to) && padEnd(it).isAfter(from) }
        val merged = padded.groupBy { it.channelId }.flatMap { (channel, list) -> merge(channel, list) }

        val accepted = mutableListOf<Pair<RecordingJob, Instant>>()
        val conflicts = mutableListOf<RecordingConflict>()
        val byPriority = merged.map { m -> toJob(m) to m.rules.minOf { it.createdAt } }
            .sortedWith(compareBy({ it.second }, { it.first.start }, { it.first.id }))
        for ((job, _) in byPriority) {
            val clashing = accepted.map { it.first }.filter { it.overlaps(job) }
            if (peak(job, clashing) < maxConcurrent) accepted += job to job.start
            else conflicts += RecordingConflict(job, clashing.sortedBy { it.start })
        }
        return RecordingPlan(accepted.map { it.first }.sortedWith(compareBy({ it.start }, { it.id })), conflicts.sortedBy { it.rejected.start })
    }

    /** Highest number of [others] running together at any instant inside [job]. */
    private fun peak(job: RecordingJob, others: List<RecordingJob>): Int =
        (listOf(job.start) + others.map { it.start }.filter { !it.isBefore(job.start) }).maxOfOrNull { at ->
            others.count { !it.start.isAfter(at) && at.isBefore(it.end) }
        } ?: 0

    private fun padStart(c: Candidate) = c.start.minus(c.rule.startEarly)
    private fun padEnd(c: Candidate) = c.end.plus(c.rule.stopLate)

    private fun merge(channel: ChannelId, list: List<Candidate>): List<Merged> {
        val out = mutableListOf<Merged>()
        for (c in list.sortedBy { padStart(it) }) {
            val last = out.lastOrNull()
            if (last != null && padStart(c).isBefore(last.end)) {
                out[out.lastIndex] = last.copy(end = maxOf(last.end, padEnd(c)), rules = last.rules + c.rule)
            } else {
                out += Merged(channel, c.title, padStart(c), padEnd(c), listOf(c.rule))
            }
        }
        return out
    }

    private fun toJob(m: Merged): RecordingJob =
        RecordingJob(
            id = "rec:${m.channelId.value}@${m.start.epochSecond}",
            channelId = m.channelId,
            title = m.title,
            start = m.start,
            end = m.end,
            ruleIds = m.rules.sortedBy { it.createdAt }.map { it.id }.distinct(),
        )

    private fun candidates(rule: RecordingRule, schedules: Map<ChannelId, List<Airing>>, from: Instant, to: Instant): List<Candidate> =
        when (rule) {
            is RecordingRule.Once -> {
                val title = schedules[rule.channelId].orEmpty()
                    .filter { it.start.isBefore(rule.end) && rule.start.isBefore(it.end) }
                    .maxByOrNull { Duration.between(maxOf(it.start, rule.start), minOf(it.end, rule.end)) }?.title
                listOf(Candidate(rule, rule.channelId, title ?: "Recording", rule.start, rule.end))
            }
            is RecordingRule.ForAiring -> {
                val moved = schedules[rule.channelId].orEmpty()
                    .filter { it.title == rule.title && Duration.between(rule.start, it.start).abs() < Reminders.REANCHOR_LIMIT }
                    .minByOrNull { Duration.between(rule.start, it.start).abs() }
                listOf(Candidate(rule, rule.channelId, rule.title, moved?.start ?: rule.start, moved?.end ?: rule.end))
            }
            is RecordingRule.Series -> {
                val channels = if (rule.channelId != null) listOfNotNull(rule.channelId) else schedules.keys.sortedBy { it.value }
                channels.flatMap { ch ->
                    schedules[ch].orEmpty().filter { it.title.contains(rule.titleMatch, ignoreCase = true) }
                        .map { Candidate(rule, ch, it.title, it.start, it.end) }
                }
            }
            is RecordingRule.TimeSlot -> {
                val firstDay = from.atZone(rule.zone).toLocalDate().minusDays(1)
                val lastDay = to.atZone(rule.zone).toLocalDate().plusDays(1)
                generateSequence(firstDay) { it.plusDays(1) }.takeWhile { !it.isAfter(lastDay) }
                    .filter { it.dayOfWeek in rule.daysOfWeek }
                    .map { day ->
                        val start = day.atTime(rule.localTime).atZone(rule.zone).toInstant()
                        val title = schedules[rule.channelId].orEmpty().firstOrNull { it.covers(start) }?.title ?: "Recording ${rule.localTime}"
                        Candidate(rule, rule.channelId, title, start, start.plus(rule.duration))
                    }.toList()
            }
        }
}

enum class ReminderStatus { Scheduled, NoLongerListed }

data class Reminder(
    val airingId: String,
    val channelId: ChannelId,
    val title: String,
    val start: Instant,
    val leadTime: Duration = Duration.ofMinutes(1),
    val autoSwitch: Boolean = false,
    val status: ReminderStatus = ReminderStatus.Scheduled,
) {
    val fireAt: Instant get() = start.minus(leadTime)
}

object Reminders {
    /** A moved airing counts as the same one only when its start shifted by less than this. */
    val REANCHOR_LIMIT: Duration = Duration.ofHours(3)
}

object ReminderPlanner {
    /** Scheduled reminders whose lead time has begun and whose programme has not started, soonest first. */
    fun due(reminders: List<Reminder>, now: Instant): List<Reminder> =
        reminders.filter { it.status == ReminderStatus.Scheduled && !it.fireAt.isAfter(now) && now.isBefore(it.start) }
            .sortedBy { it.start }

    /** The scheduled reminder that fires soonest after [now]. */
    fun next(reminders: List<Reminder>, now: Instant): Reminder? =
        reminders.filter { it.status == ReminderStatus.Scheduled && it.fireAt.isAfter(now) }.minByOrNull { it.fireAt }

    /**
     * Follows schedule changes: the same airing id keeps its reminder with the new start; otherwise the same
     * title on the same channel starting within [Reminders.REANCHOR_LIMIT] of the old start takes over (nearest
     * wins). If neither exists the reminder stays, marked [ReminderStatus.NoLongerListed]; it recovers if the
     * airing reappears.
     */
    fun reanchor(reminders: List<Reminder>, schedules: Map<ChannelId, List<Airing>>): List<Reminder> =
        reminders.map { r ->
            val airings = schedules[r.channelId].orEmpty()
            val match = airings.firstOrNull { it.id == r.airingId }
                ?: airings.filter { it.title == r.title && Duration.between(r.start, it.start).abs() < Reminders.REANCHOR_LIMIT }
                    .minByOrNull { Duration.between(r.start, it.start).abs() }
            if (match == null) r.copy(status = ReminderStatus.NoLongerListed)
            else r.copy(airingId = match.id, title = match.title, start = match.start, status = ReminderStatus.Scheduled)
        }
}
