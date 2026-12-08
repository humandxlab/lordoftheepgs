package com.lordoftheepgs.core.data

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.Constraints
import com.lordoftheepgs.core.ingest.SyncPolicy
import java.time.Duration
import java.util.concurrent.TimeUnit

/**
 * Background refresh. Periodic runs sync only the sources that are due; a manual run ([SyncScheduler.syncNow])
 * syncs everything. Transient failures ask WorkManager to retry with its backoff; a rejected login or bad
 * setup is not retried, since waiting won't fix it.
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val runner = DataGraph.get(applicationContext).syncRunner
        val force = inputData.getBoolean(KEY_FORCE, false)
        val intervalHours = inputData.getLong(KEY_INTERVAL_HOURS, SyncPolicy.DEFAULT_INTERVAL.toHours())
        val summary = if (force) runner.syncAll() else runner.syncDue(Duration.ofHours(intervalHours))
        return if (summary.shouldRetry && runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.success()
    }

    companion object {
        const val KEY_FORCE = "force"
        const val KEY_INTERVAL_HOURS = "interval_hours"
        private const val MAX_ATTEMPTS = 5
    }
}

object SyncScheduler {
    const val PERIODIC_NAME = "guide-sync-periodic"
    const val NOW_NAME = "guide-sync-now"

    private val connected = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /**
     * Keeps one periodic refresh queued. The interval is rounded to the allowed 6, 12, 24 or 48 hours,
     * and the retry delay starts at the policy's first backoff step. Calling again updates the schedule.
     */
    fun schedule(context: Context, policy: SyncPolicy = SyncPolicy(), interval: Duration = SyncPolicy.DEFAULT_INTERVAL) {
        val every = SyncPolicy.intervalOf(interval.toHours().toInt())
        val backoffMs = policy.backoff(1).toMillis()
            .coerceIn(WORK_MIN_BACKOFF_MS, WORK_MAX_BACKOFF_MS)
        val request = PeriodicWorkRequestBuilder<SyncWorker>(every.toMillis(), TimeUnit.MILLISECONDS)
            .setConstraints(connected)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, backoffMs, TimeUnit.MILLISECONDS)
            .setInputData(Data.Builder().putLong(SyncWorker.KEY_INTERVAL_HOURS, every.toHours()).build())
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(PERIODIC_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(PERIODIC_NAME)
    }

    /** Refreshes every source now, as soon as there is a network. A second call while one is queued is ignored. */
    fun syncNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(connected)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, SyncPolicy.BACKOFF_START.toMillis(), TimeUnit.MILLISECONDS)
            .setInputData(Data.Builder().putBoolean(SyncWorker.KEY_FORCE, true).build())
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(NOW_NAME, ExistingWorkPolicy.KEEP, request)
    }

    private val WORK_MIN_BACKOFF_MS = 10_000L
    private val WORK_MAX_BACKOFF_MS = TimeUnit.HOURS.toMillis(5)
}
