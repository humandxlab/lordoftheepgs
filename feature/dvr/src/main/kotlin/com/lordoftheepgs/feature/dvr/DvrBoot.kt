package com.lordoftheepgs.feature.dvr

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lordoftheepgs.core.data.DataGraph
import com.lordoftheepgs.core.data.DvrPlanResult
import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.FollowMode
import com.lordoftheepgs.core.model.RecordingStatus
import java.time.Duration

/** Entry points for the app: call [reschedule] from the boot receiver and after each guide sync. */
object DvrBoot {
    private const val WORK_NAME = "dvr-reschedule"

    /** Queues a re-plan of recordings and reminders. Safe to call often; runs off the calling thread. */
    fun reschedule(context: Context) {
        val request = OneTimeWorkRequestBuilder<DvrRescheduleWorker>().build()
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    /** Same, but suspends until done and returns the plan so callers can show conflicts. */
    suspend fun rescheduleNow(context: Context): DvrPlanResult {
        runCatching { DataGraph.get(context).dvrRepository.syncFollows() }
        val result = RecordingScheduler.reschedule(context)
        ReminderScheduler.rescheduleAll(context)
        return result
    }
}

class DvrRescheduleWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        DvrBoot.rescheduleNow(applicationContext)
        Result.success()
    } catch (e: Exception) {
        if (runAttemptCount < 3) Result.retry() else Result.failure()
    }
}

/** What the UI calls: each action changes the data and then keeps alarms in step. */
object DvrActions {
    suspend fun recordOnce(context: Context, airing: Airing) {
        DataGraph.get(context).dvrRepository.recordAiring(airing)
        RecordingScheduler.reschedule(context)
    }

    suspend fun recordSeries(context: Context, airing: Airing) {
        DataGraph.get(context).dvrRepository.recordSeries(airing)
        RecordingScheduler.reschedule(context)
    }

    suspend fun deleteRule(context: Context, ruleId: String) {
        DataGraph.get(context).dvrRepository.deleteRule(ruleId)
        RecordingScheduler.reschedule(context)
    }

    suspend fun cancelScheduled(context: Context, recordingId: String) {
        DataGraph.get(context).dvrRepository.cancelScheduled(recordingId)
        RecordingScheduler.cancelAlarm(context, recordingId)
    }

    /** Stops a recording in progress, keeping what was written. */
    fun stopRecording(context: Context, recordingId: String) {
        context.startService(RecordingService.stopIntent(context, recordingId))
    }

    /** Moves the recording to the trash for 7 days (the file is kept). Stops it first if it is still recording. */
    suspend fun deleteRecording(context: Context, recordingId: String) {
        val repo = DataGraph.get(context).dvrRepository
        if (repo.recording(recordingId)?.status == RecordingStatus.Recording) stopRecording(context, recordingId)
        repo.trashRecording(recordingId)
    }

    /** Brings a recording back from the trash. */
    suspend fun restoreRecording(context: Context, recordingId: String) {
        DataGraph.get(context).dvrRepository.restoreRecording(recordingId)
    }

    /** Removes one trashed recording and its file for good. */
    suspend fun deleteRecordingForever(context: Context, recordingId: String) {
        DataGraph.get(context).dvrRepository.deleteRecording(recordingId)
    }

    /** Removes everything in the trash for good. */
    suspend fun emptyTrash(context: Context) {
        DataGraph.get(context).dvrRepository.emptyTrash()
    }

    /** Removes trash older than 7 days. Called by the re-plan; safe to call any time. */
    suspend fun purgeTrash(context: Context) {
        DataGraph.get(context).dvrRepository.purgeTrash()
    }

    /** Follows the show of [airing]. Remind and Record follows take effect straight away. */
    suspend fun followShow(context: Context, airing: Airing, anyChannel: Boolean = true, mode: FollowMode = FollowMode.Flag) {
        DataGraph.get(context).dvrRepository.follow(airing, anyChannel, mode)
        applyFollows(context)
    }

    suspend fun setFollowMode(context: Context, key: String, mode: FollowMode) {
        DataGraph.get(context).dvrRepository.setFollowMode(key, mode)
        applyFollows(context)
    }

    suspend fun unfollowShow(context: Context, key: String) {
        DataGraph.get(context).dvrRepository.unfollow(key)
        RecordingScheduler.reschedule(context)
    }

    /** Re-applies follow options to the current guide: series rules for Record, reminders for Remind. */
    suspend fun applyFollows(context: Context) {
        val repo = DataGraph.get(context).dvrRepository
        val added = repo.syncFollows()
        added.forEach { r -> ReminderScheduler.schedule(context, r, repo.channelName(r.channelId).orEmpty()) }
        RecordingScheduler.reschedule(context)
    }

    suspend fun addFavoriteTeam(context: Context, name: String) = DataGraph.get(context).dvrRepository.addFavoriteTeam(name)

    suspend fun removeFavoriteTeam(context: Context, name: String) = DataGraph.get(context).dvrRepository.removeFavoriteTeam(name)

    suspend fun addReminder(context: Context, airing: Airing, channelName: String, leadTime: Duration = Duration.ofMinutes(1)) {
        val repo = DataGraph.get(context).dvrRepository
        repo.addReminder(airing, channelName, leadTime)
        val r = repo.reminders().firstOrNull { it.airingId == airing.id } ?: return
        ReminderScheduler.schedule(context, r, channelName)
    }

    suspend fun deleteReminder(context: Context, airingId: String) {
        DataGraph.get(context).dvrRepository.deleteReminder(airingId)
        ReminderScheduler.cancel(context, airingId)
    }

}
