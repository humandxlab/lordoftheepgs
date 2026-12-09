package com.lordoftheepgs.feature.dvr

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.lordoftheepgs.core.data.DataGraph
import com.lordoftheepgs.core.data.DvrRepository
import com.lordoftheepgs.core.ingest.RecordingNames
import com.lordoftheepgs.core.model.Recording
import com.lordoftheepgs.core.model.RecordingStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

/**
 * Foreground service (type dataSync) that records scheduled programmes. Start it with [startIntent]; ask one
 * recording to stop with [stopIntent]. At most `DvrSettings.maxConcurrent` recordings run at once; extras
 * are marked Failed with "connection_limit".
 */
class RecordingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val titles = ConcurrentHashMap<String, String>()
    private val stoppedByUser = ConcurrentHashMap.newKeySet<String>()
    private val repo: DvrRepository by lazy { DataGraph.get(applicationContext).dvrRepository }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        DvrNotifications.ensureChannels(this)
        // A foreground service must call startForeground promptly, whatever the intent says.
        enterForeground(buildNotification())
        val id = intent?.getStringExtra(DvrIntents.EXTRA_RECORDING_ID)
        when (intent?.action) {
            DvrIntents.ACTION_STOP_RECORDING -> id?.let { stop(it) }
            DvrIntents.ACTION_START_RECORDING -> if (id != null && !jobs.containsKey(id)) start(id)
        }
        finishIfIdle()
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15 caps dataSync services; the replan on next boot or sync resumes what is still due.
        scope.cancel()
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        active.clear()
        super.onDestroy()
    }

    private fun start(id: String) {
        active[id] = true
        val job = scope.launch { runRecording(id) }
        jobs[id] = job
        job.invokeOnCompletion {
            jobs.remove(id)
            active.remove(id)
            titles.remove(id)
            refreshNotification()
            finishIfIdle()
        }
    }

    private fun stop(id: String) {
        stoppedByUser += id
        jobs[id]?.cancel()
    }

    private suspend fun runRecording(id: String) {
        val rec = repo.recording(id) ?: return
        if (rec.status != RecordingStatus.Scheduled && rec.status != RecordingStatus.Recording) return
        val settings = repo.settings()
        if (active.size > settings.maxConcurrent) {
            repo.markFinished(id, RecordingStatus.Failed, RecordError.CONNECTION_LIMIT, 0)
            return
        }
        val url = repo.streamUrl(rec.channelId)
        if (url == null) {
            repo.markFinished(id, RecordingStatus.Failed, RecordError.NO_STREAM, 0)
            return
        }
        val file = targetFile(rec, settings.storageRoot)
        repo.markStarted(id, file.path)
        titles[id] = rec.title
        refreshNotification()
        try {
            val outcome = StreamRecorder().record(url, file, rec.end) { bytes -> repo.updateSize(id, bytes) }
            when (outcome) {
                is RecordOutcome.Completed -> repo.markFinished(id, RecordingStatus.Done, null, outcome.bytes)
                is RecordOutcome.Failed -> repo.markFinished(id, RecordingStatus.Failed, outcome.code, outcome.bytes)
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                val size = file.length()
                if (id in stoppedByUser) {
                    stoppedByUser -= id
                    if (size > 0) repo.markFinished(id, RecordingStatus.Done, null, size)
                    else repo.markFinished(id, RecordingStatus.Cancelled, null, 0)
                } else {
                    // The service was torn down mid-recording: keep the file; the next replan resumes it.
                    repo.updateSize(id, size)
                }
            }
            throw e
        }
    }

    private fun targetFile(rec: Recording, storageRoot: String?): File {
        rec.filePath?.let { path -> File(path).takeIf { it.parentFile?.exists() == true }?.let { return it } }
        val dir = DvrStorage.resolve(this, storageRoot).dir
        val name = RecordingNames.fileName(rec.title, rec.channelName, rec.start, ZoneId.systemDefault(), "ts")
        return File(dir, RecordingNames.unique(name) { File(dir, it).exists() })
    }

    private fun finishIfIdle() {
        if (jobs.isEmpty()) {
            removeForeground()
            stopSelf()
        }
    }

    @Suppress("DEPRECATION")
    private fun removeForeground() {
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else stopForeground(true)
    }

    private fun refreshNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        if (jobs.isNotEmpty()) nm.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun enterForeground(n: Notification) {
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(NOTIFICATION_ID, n)
    }

    private fun buildNotification(): Notification {
        val names = titles.values.toList()
        val text = when (names.size) {
            0 -> "Getting ready"
            1 -> names[0]
            else -> "${names.size} programmes"
        }
        val open = DvrNotifications.appIntent(this, null)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        return DvrNotifications.builder(this, DvrNotifications.CHANNEL_RECORDING)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Recording")
            .setContentText(text)
            .setOngoing(true)
            .apply { if (open != null) setContentIntent(open) }
            .build()
    }

    companion object {
        private const val NOTIFICATION_ID = 7101
        private val active = ConcurrentHashMap<String, Boolean>()

        /** Recording ids this process is writing right now. */
        val activeIds: Set<String> get() = active.keys.toSet()

        fun startIntent(context: Context, recordingId: String): Intent =
            Intent(context, RecordingService::class.java)
                .setAction(DvrIntents.ACTION_START_RECORDING)
                .putExtra(DvrIntents.EXTRA_RECORDING_ID, recordingId)

        fun stopIntent(context: Context, recordingId: String): Intent =
            Intent(context, RecordingService::class.java)
                .setAction(DvrIntents.ACTION_STOP_RECORDING)
                .putExtra(DvrIntents.EXTRA_RECORDING_ID, recordingId)
    }
}
