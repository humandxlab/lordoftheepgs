package com.lordoftheepgs.core.data

import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.ChannelId
import com.lordoftheepgs.core.model.DvrSettings
import com.lordoftheepgs.core.model.FollowMode
import com.lordoftheepgs.core.model.FollowedShow
import com.lordoftheepgs.core.model.RecordingTrash
import com.lordoftheepgs.core.model.Watchlist
import com.lordoftheepgs.core.model.Recording
import com.lordoftheepgs.core.model.RecordingConflict
import com.lordoftheepgs.core.model.RecordingPlanner
import com.lordoftheepgs.core.model.RecordingRule
import com.lordoftheepgs.core.model.RecordingStatus
import com.lordoftheepgs.core.model.Reminder
import com.lordoftheepgs.core.model.ReminderPlanner
import com.lordoftheepgs.core.model.ReminderStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import java.io.File
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

/** Outcome of [DvrRepository.replan]: what is now scheduled, what was dropped, and what could not fit. */
data class DvrPlanResult(
    val scheduled: List<Recording>,
    val removedIds: List<String>,
    val conflicts: List<RecordingConflict>,
)

/** Recording rules, recordings and reminders on top of the guide database. */
class DvrRepository(private val db: GuideDatabase) {
    private val _conflicts = MutableStateFlow<List<RecordingConflict>>(emptyList())

    /** Conflicts found by the last [replan]; empty when everything fits. */
    val conflicts: StateFlow<List<RecordingConflict>> = _conflicts

    // --- Settings ---

    suspend fun settings(): DvrSettings {
        val v = db.viewer()
        val d = DvrSettings()
        return DvrSettings(
            startEarlyMinutes = v.get(KEY_EARLY)?.toIntOrNull() ?: d.startEarlyMinutes,
            stopLateMinutes = v.get(KEY_LATE)?.toIntOrNull() ?: d.stopLateMinutes,
            maxConcurrent = v.get(KEY_MAX)?.toIntOrNull() ?: d.maxConcurrent,
            storageRoot = v.get(KEY_ROOT),
        ).sanitised()
    }

    suspend fun setSettings(settings: DvrSettings) {
        val s = settings.sanitised()
        db.viewer().put(ViewerStateEntity(KEY_EARLY, s.startEarlyMinutes.toString()))
        db.viewer().put(ViewerStateEntity(KEY_LATE, s.stopLateMinutes.toString()))
        db.viewer().put(ViewerStateEntity(KEY_MAX, s.maxConcurrent.toString()))
        db.viewer().put(ViewerStateEntity(KEY_ROOT, s.storageRoot.orEmpty())) // blank = default storage
    }

    // --- Observing ---

    fun observeRules(): Flow<List<RecordingRule>> = db.recordingRules().observeAll().map { list -> list.mapNotNull(::toRule) }

    /** Recordings that exist or are in progress: Recording, Done and Failed, newest first. */
    fun observeRecordings(): Flow<List<Recording>> = db.recordings().observeAll().map { list ->
        list.filter { it.deletedAtSec == null }.filter { it.status == RecordingStatus.Recording.name || it.status == RecordingStatus.Done.name || it.status == RecordingStatus.Failed.name }
            .map(::toRecording)
    }

    /** Scheduled recordings, soonest first. */
    fun observeScheduled(): Flow<List<Recording>> = db.recordings().observeAll().map { list ->
        list.filter { it.deletedAtSec == null && it.status == RecordingStatus.Scheduled.name }.sortedBy { it.startEpochSec }.map(::toRecording)
    }

    fun observeReminders(): Flow<List<Reminder>> = db.reminders().observeAll().map { list -> list.map(::toReminder) }

    fun observeChannelNames(): Flow<Map<ChannelId, String>> =
        db.dvrGuide().observeChannels().map { rows -> rows.associate { ChannelId(it.id) to it.name } }

    /** Bytes used by finished and in-progress recordings. */
    fun observeUsedBytes(): Flow<Long> = db.recordings().observeUsedBytes()

    // --- Rules ---

    /** Records one programme. Returns the rule id. */
    suspend fun recordAiring(airing: Airing, now: Instant = Instant.now()): String {
        val s = settings()
        val rule = RecordingRule.ForAiring(newId(), now, airing.channelId, airing.title, airing.start, airing.end, s.startEarly, s.stopLate)
        saveRule(rule)
        return rule.id
    }

    /** Records every airing of this title, on this channel. */
    suspend fun recordSeries(airing: Airing, now: Instant = Instant.now()): String {
        val s = settings()
        val rule = RecordingRule.Series(newId(), now, airing.channelId, airing.title, s.startEarly, s.stopLate)
        saveRule(rule)
        return rule.id
    }

    suspend fun recordWindow(channelId: ChannelId, start: Instant, end: Instant, now: Instant = Instant.now()): String {
        val s = settings()
        val rule = RecordingRule.Once(newId(), now, channelId, start, end, s.startEarly, s.stopLate)
        saveRule(rule)
        return rule.id
    }

    suspend fun saveRule(rule: RecordingRule) = db.recordingRules().upsert(toEntity(rule))

    suspend fun deleteRule(id: String) = db.recordingRules().delete(id)

    // --- Recordings ---

    suspend fun recording(id: String): Recording? = db.recordings().get(id)?.let(::toRecording)

    /** The stream URL for a channel. It embeds credentials: never log it. */
    suspend fun streamUrl(channelId: ChannelId): String? = db.dvrGuide().channelStream(channelId.value)?.streamUrl

    suspend fun cancelScheduled(id: String) {
        val r = db.recordings().get(id) ?: return
        if (r.status == RecordingStatus.Scheduled.name) db.recordings().setStatus(id, RecordingStatus.Cancelled.name, null)
    }

    /** Recordings in the trash, most recently deleted first. Each has [Recording.deletedAt] set. */
    fun observeTrashed(): Flow<List<Recording>> = db.recordings().observeTrashed().map { list -> list.map(::toRecording) }

    /** Moves a recording to the trash. The file stays until [purgeTrash] or [emptyTrash]. */
    suspend fun trashRecording(id: String, now: Instant = Instant.now()) {
        if (db.recordings().get(id) == null) return
        db.recordings().setDeleted(id, now.epochSecond)
    }

    suspend fun restoreRecording(id: String) = db.recordings().setDeleted(id, null)

    /** Permanently removes everything in the trash. Returns how many entries went. */
    suspend fun emptyTrash(): Int {
        val rows = db.recordings().trashed()
        rows.forEach { deleteRecording(it.id) }
        return rows.size
    }

    /** Permanently removes trash older than [RecordingTrash.RETENTION]. Call from the scheduler or after a sync. */
    suspend fun purgeTrash(now: Instant = Instant.now()): Int {
        val old = db.recordings().trashed().filter { RecordingTrash.isExpired(Instant.ofEpochSecond(it.deletedAtSec ?: return@filter false), now) }
        old.forEach { deleteRecording(it.id) }
        return old.size
    }

    // --- Followed shows and favourite teams ---

    fun observeFollowed(): Flow<List<FollowedShow>> = db.followedShows().observeAll().map { list -> list.map(::toFollowed) }

    suspend fun followed(): List<FollowedShow> = db.followedShows().all().map(::toFollowed)

    /** Follows the show of [airing] on any channel, or on this channel only. Replaces an earlier follow with the same key. */
    suspend fun follow(airing: Airing, anyChannel: Boolean = true, mode: FollowMode = FollowMode.Flag, now: Instant = Instant.now()): FollowedShow {
        val f = Watchlist.follow(airing, anyChannel, mode)
        db.followedShows().upsert(FollowedShowEntity(f.key, f.title, f.channelId?.value, f.mode.name, now.epochSecond))
        return f
    }

    suspend fun setFollowMode(key: String, mode: FollowMode) {
        val e = db.followedShows().all().firstOrNull { it.key == key } ?: return
        db.followedShows().upsert(e.copy(mode = mode.name))
    }

    suspend fun unfollow(key: String) {
        db.followedShows().delete(key)
        db.recordingRules().delete(FOLLOW_RULE_PREFIX + key)
    }

    /**
     * Applies each follow's option to the guide: Record follows keep a series rule (channel-specific or any channel),
     * Remind follows get a reminder on every upcoming matching airing in the next [horizon]. Returns the reminders
     * added now, so the caller can set their alarms. Flag-only follows change nothing.
     */
    suspend fun syncFollows(now: Instant = Instant.now(), horizon: Duration = Duration.ofDays(7)): List<Reminder> {
        val follows = followed()
        val s = settings()
        val rules = db.recordingRules()
        val live = follows.filter { it.mode == FollowMode.Record }.map { FOLLOW_RULE_PREFIX + it.key }.toSet()
        rules.all().filter { it.id.startsWith(FOLLOW_RULE_PREFIX) && it.id !in live }.forEach { rules.delete(it.id) }
        for (f in follows.filter { it.mode == FollowMode.Record }) {
            val id = FOLLOW_RULE_PREFIX + f.key
            if (rules.all().none { it.id == id }) saveRule(RecordingRule.Series(id, now, f.channelId, f.title, s.startEarly, s.stopLate))
        }
        val remind = follows.filter { it.mode == FollowMode.Remind }
        if (remind.isEmpty()) return emptyList()
        val have = db.reminders().all().map { it.airingId }.toSet()
        val names = db.dvrGuide().channelStreams().associate { it.id to it.name }
        val added = ArrayList<Reminder>()
        for (row in db.dvrGuide().airingsInWindow(now.epochSecond, now.plus(horizon).epochSecond)) {
            if (row.id in have || row.startEpochSec <= now.epochSecond) continue
            val airing = Airing(row.id, ChannelId(row.channelId), row.title, Instant.ofEpochSecond(row.startEpochSec), Instant.ofEpochSecond(row.endEpochSec), row.description)
            if (Watchlist.match(remind, airing) == null) continue
            addReminder(airing, names[row.channelId] ?: row.channelId.substringAfter(':'))
            db.reminders().get(row.id)?.let { added += toReminder(it) }
        }
        return added
    }

    /** Unfollows whatever follow currently matches [airing]. */
    suspend fun unfollow(airing: Airing) {
        Watchlist.match(followed(), airing)?.let { unfollow(it.key) }
    }

    suspend fun isFollowed(airing: Airing): Boolean = Watchlist.isFollowed(followed(), airing)

    fun observeFavoriteTeams(): Flow<List<String>> = db.favoriteTeams().observeAll().map { list -> list.map { it.name } }

    suspend fun addFavoriteTeam(name: String) {
        val n = name.trim()
        val key = Watchlist.normalise(n)
        if (key.isNotEmpty()) db.favoriteTeams().upsert(FavoriteTeamEntity(key, n))
    }

    suspend fun removeFavoriteTeam(name: String) = db.favoriteTeams().delete(Watchlist.normalise(name))

    /** Removes the entry and its file. */
    suspend fun deleteRecording(id: String) {
        val r = db.recordings().get(id) ?: return
        r.filePath?.let { runCatching { File(it).delete() } }
        db.recordings().delete(id)
    }

    suspend fun markStarted(id: String, filePath: String) = db.recordings().setStarted(id, RecordingStatus.Recording.name, filePath)

    suspend fun updateSize(id: String, sizeBytes: Long) = db.recordings().setSize(id, sizeBytes)

    suspend fun markFinished(id: String, status: RecordingStatus, error: String?, sizeBytes: Long) {
        db.recordings().setSize(id, sizeBytes)
        db.recordings().setStatus(id, status.name, error)
    }

    // --- Planning ---

    /**
     * Re-plans from the saved rules and the current guide. New jobs become Scheduled recordings, Scheduled
     * ones that no longer fit or match are dropped (cancelled ones stay so they are not re-created), and
     * rows left Recording by a dead service are settled. [activeIds] are recordings a live service is writing.
     */
    suspend fun replan(
        now: Instant = Instant.now(),
        activeIds: Set<String> = emptySet(),
        horizon: Duration = Duration.ofHours(48),
    ): DvrPlanResult {
        val dao = db.recordings()
        val removed = mutableListOf<String>()

        for (r in dao.all()) {
            val ended = r.endEpochSec <= now.epochSecond
            when {
                r.status == RecordingStatus.Scheduled.name && ended ->
                    dao.setStatus(r.id, RecordingStatus.Failed.name, ERR_MISSED)
                r.status == RecordingStatus.Recording.name && r.id !in activeIds ->
                    if (ended) {
                        val size = r.filePath?.let { File(it).length() } ?: 0L
                        dao.setSize(r.id, size)
                        if (size > 0) dao.setStatus(r.id, RecordingStatus.Done.name, null)
                        else dao.setStatus(r.id, RecordingStatus.Failed.name, ERR_INTERRUPTED)
                    } else dao.setStatus(r.id, RecordingStatus.Scheduled.name, null)
            }
        }

        val rules = db.recordingRules().all().mapNotNull(::toRule)
        val settings = settings()
        val windowEnd = now.plus(horizon)
        val schedules = db.dvrGuide().airingsInWindow(now.epochSecond, windowEnd.epochSecond)
            .groupBy { ChannelId(it.channelId) }
            .mapValues { (id, list) ->
                list.map { Airing(it.id, id, it.title, Instant.ofEpochSecond(it.startEpochSec), Instant.ofEpochSecond(it.endEpochSec), it.description) }
            }
        val plan = RecordingPlanner.plan(rules, schedules, now, windowEnd, settings.maxConcurrent)
        val names = db.dvrGuide().channelStreams().associate { it.id to it.name }

        val existing = dao.all().associateBy { it.id }
        val keep = plan.jobs.map { it.id }.toSet()
        for (job in plan.jobs) {
            if (job.id in existing) continue
            dao.insertIfAbsent(
                RecordingEntity(
                    id = job.id,
                    channelId = job.channelId.value,
                    channelName = names[job.channelId.value] ?: job.channelId.value.substringAfter(':'),
                    title = job.title,
                    startEpochSec = job.start.epochSecond,
                    endEpochSec = job.end.epochSecond,
                    status = RecordingStatus.Scheduled.name,
                    filePath = null,
                    sizeBytes = 0,
                    ruleIds = job.ruleIds.joinToString(","),
                    error = null,
                ),
            )
        }
        for (r in existing.values) {
            if (r.status == RecordingStatus.Scheduled.name && r.id !in keep) {
                dao.delete(r.id)
                removed += r.id
            }
        }
        _conflicts.value = plan.conflicts
        val scheduled = dao.all().filter { it.status == RecordingStatus.Scheduled.name }.map(::toRecording)
        return DvrPlanResult(scheduled, removed, plan.conflicts)
    }

    // --- Reminders ---

    suspend fun addReminder(
        airing: Airing,
        channelName: String,
        leadTime: Duration = Duration.ofMinutes(1),
        autoSwitch: Boolean = false,
    ) {
        db.reminders().upsert(
            ReminderEntity(
                airing.id, airing.channelId.value, channelName, airing.title, airing.start.epochSecond,
                leadTime.seconds, autoSwitch, ReminderStatus.Scheduled.name,
            ),
        )
    }

    suspend fun deleteReminder(airingId: String) = db.reminders().delete(airingId)

    suspend fun reminders(): List<Reminder> = db.reminders().all().map(::toReminder)

    suspend fun channelName(channelId: ChannelId): String? = db.dvrGuide().channelStream(channelId.value)?.name

    /** Follows guide changes for saved reminders and stores the result. */
    suspend fun reanchorReminders(now: Instant = Instant.now()): List<Reminder> {
        val rows = db.reminders().all()
        if (rows.isEmpty()) return emptyList()
        val schedules = db.dvrGuide().airingsInWindow(now.epochSecond - 3600, now.epochSecond + 7 * 86_400L)
            .groupBy { ChannelId(it.channelId) }
            .mapValues { (id, list) ->
                list.map { Airing(it.id, id, it.title, Instant.ofEpochSecond(it.startEpochSec), Instant.ofEpochSecond(it.endEpochSec), it.description) }
            }
        val before = rows.map(::toReminder)
        val after = ReminderPlanner.reanchor(before, schedules)
        val byOld = rows.associateBy { it.airingId }
        for ((old, new) in before.zip(after)) {
            val row = byOld.getValue(old.airingId)
            if (new != old) {
                if (new.airingId != old.airingId) db.reminders().delete(old.airingId)
                db.reminders().upsert(row.copy(airingId = new.airingId, title = new.title, startEpochSec = new.start.epochSecond, status = new.status.name))
            }
        }
        return after
    }

    // --- Mapping ---

    private fun newId(): String = UUID.randomUUID().toString()

    private fun toRecording(e: RecordingEntity) = Recording(
        id = e.id,
        channelId = ChannelId(e.channelId),
        channelName = e.channelName,
        title = e.title,
        start = Instant.ofEpochSecond(e.startEpochSec),
        end = Instant.ofEpochSecond(e.endEpochSec),
        status = runCatching { RecordingStatus.valueOf(e.status) }.getOrDefault(RecordingStatus.Failed),
        filePath = e.filePath,
        sizeBytes = e.sizeBytes,
        error = e.error,
        deletedAt = e.deletedAtSec?.let(Instant::ofEpochSecond),
    )

    private fun toFollowed(e: FollowedShowEntity) = FollowedShow(
        e.key, e.title, e.channelId?.let(::ChannelId),
        runCatching { FollowMode.valueOf(e.mode) }.getOrDefault(FollowMode.Flag),
    )

    private fun toReminder(e: ReminderEntity) = Reminder(
        airingId = e.airingId,
        channelId = ChannelId(e.channelId),
        title = e.title,
        start = Instant.ofEpochSecond(e.startEpochSec),
        leadTime = Duration.ofSeconds(e.leadSec),
        autoSwitch = e.autoSwitch,
        status = runCatching { ReminderStatus.valueOf(e.status) }.getOrDefault(ReminderStatus.Scheduled),
    )

    private fun toEntity(r: RecordingRule): RecordingRuleEntity {
        val base = RecordingRuleEntity(
            id = r.id, kind = "", channelId = null, title = null, startEpochSec = null, endEpochSec = null,
            localTime = null, durationSec = null, days = null, zone = null,
            createdAtSec = r.createdAt.epochSecond, startEarlySec = r.startEarly.seconds, stopLateSec = r.stopLate.seconds,
        )
        return when (r) {
            is RecordingRule.Once -> base.copy(kind = "once", channelId = r.channelId.value, startEpochSec = r.start.epochSecond, endEpochSec = r.end.epochSecond)
            is RecordingRule.ForAiring -> base.copy(
                kind = "airing", channelId = r.channelId.value, title = r.title,
                startEpochSec = r.start.epochSecond, endEpochSec = r.end.epochSecond,
            )
            is RecordingRule.Series -> base.copy(kind = "series", channelId = r.channelId?.value, title = r.titleMatch)
            is RecordingRule.TimeSlot -> base.copy(
                kind = "timeslot", channelId = r.channelId.value, localTime = r.localTime.toString(),
                durationSec = r.duration.seconds, days = r.daysOfWeek.joinToString(",") { it.value.toString() }, zone = r.zone.id,
            )
        }
    }

    private fun toRule(e: RecordingRuleEntity): RecordingRule? = runCatching {
        val created = Instant.ofEpochSecond(e.createdAtSec)
        val early = Duration.ofSeconds(e.startEarlySec)
        val late = Duration.ofSeconds(e.stopLateSec)
        when (e.kind) {
            "once" -> RecordingRule.Once(e.id, created, ChannelId(e.channelId!!), Instant.ofEpochSecond(e.startEpochSec!!), Instant.ofEpochSecond(e.endEpochSec!!), early, late)
            "airing" -> RecordingRule.ForAiring(
                e.id, created, ChannelId(e.channelId!!), e.title!!,
                Instant.ofEpochSecond(e.startEpochSec!!), Instant.ofEpochSecond(e.endEpochSec!!), early, late,
            )
            "series" -> RecordingRule.Series(e.id, created, e.channelId?.let(::ChannelId), e.title!!, early, late)
            "timeslot" -> RecordingRule.TimeSlot(
                e.id, created, ChannelId(e.channelId!!), LocalTime.parse(e.localTime!!), Duration.ofSeconds(e.durationSec!!),
                e.days!!.split(',').filter { it.isNotBlank() }.map { DayOfWeek.of(it.trim().toInt()) }.toSet(),
                ZoneId.of(e.zone!!), early, late,
            )
            else -> null
        }
    }.getOrNull()

    companion object {
        private const val FOLLOW_RULE_PREFIX = "follow:"
        const val ERR_MISSED = "missed"
        const val ERR_INTERRUPTED = "interrupted"
        private const val KEY_EARLY = "dvr_start_early_min"
        private const val KEY_LATE = "dvr_stop_late_min"
        private const val KEY_MAX = "dvr_max_concurrent"
        private const val KEY_ROOT = "dvr_storage_root"
    }
}
