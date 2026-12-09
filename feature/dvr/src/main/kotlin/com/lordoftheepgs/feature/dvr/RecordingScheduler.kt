package com.lordoftheepgs.feature.dvr

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import com.lordoftheepgs.core.data.DataGraph
import com.lordoftheepgs.core.data.DvrPlanResult
import com.lordoftheepgs.core.model.RecordingTiming
import java.time.Instant

/** Plans recordings and sets one alarm per Scheduled recording that starts [RecordingService]. */
object RecordingScheduler {

    /** True when exact alarms may be set: always below API 31, else only if the user allowed it. */
    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        return am.canScheduleExactAlarms()
    }

    /** Settings screen where the user can allow exact alarms (API 31+), or null when none is needed. */
    fun exactAlarmSettingsIntent(context: Context): Intent? =
        if (Build.VERSION.SDK_INT >= 31 && !canScheduleExact(context)) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).setData(android.net.Uri.parse("package:${context.packageName}"))
        } else null

    /** Re-plans from rules and the current guide, then makes the alarms match. Conflicts come back in the result. */
    suspend fun reschedule(context: Context, now: Instant = Instant.now()): DvrPlanResult {
        val app = context.applicationContext
        val repo = DataGraph.get(app).dvrRepository
        runCatching { repo.purgeTrash(now) }
        val result = repo.replan(now, RecordingService.activeIds)
        result.removedIds.forEach { cancelAlarm(app, it) }
        for (r in result.scheduled) setAlarm(app, r.id, RecordingTiming.alarmAt(r.start, now))
        return result
    }

    fun cancelAlarm(context: Context, recordingId: String) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(pendingIntent(context, recordingId))
    }

    private fun setAlarm(context: Context, recordingId: String, at: Instant) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = pendingIntent(context, recordingId)
        val ms = at.toEpochMilli()
        try {
            if (canScheduleExact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        }
    }

    private fun pendingIntent(context: Context, recordingId: String): PendingIntent {
        val intent = RecordingService.startIntent(context, recordingId)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val code = recordingId.hashCode()
        return if (Build.VERSION.SDK_INT >= 26) PendingIntent.getForegroundService(context, code, intent, flags)
        else PendingIntent.getService(context, code, intent, flags)
    }
}
