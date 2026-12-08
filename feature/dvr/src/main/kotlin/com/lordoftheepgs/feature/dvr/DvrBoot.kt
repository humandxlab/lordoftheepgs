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

    /** Deletes the entry and its file. Stops it first if it is still recording. */
    suspend fun deleteRecording(context: Context, recordingId: String) {
        val repo = DataGraph.get(context).dvrRepository
        if (repo.recording(recordingId)?.status == RecordingStatus.Recording) stopRecording(context, recordingId)
        repo.deleteRecording(recordingId)
    }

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
