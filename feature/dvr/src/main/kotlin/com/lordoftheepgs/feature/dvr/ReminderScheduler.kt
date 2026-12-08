package com.lordoftheepgs.feature.dvr

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.lordoftheepgs.core.data.DataGraph
import com.lordoftheepgs.core.model.ChannelId
import com.lordoftheepgs.core.model.Reminder
import com.lordoftheepgs.core.model.ReminderPlanner
import com.lordoftheepgs.core.model.ReminderStatus
import java.time.Instant

/** Alarms for reminders. Each fires [ReminderReceiver], which posts "Starting now on <channel>". */
object ReminderScheduler {
    private const val PREFS = "dvr_reminders"
    private const val KEY_FIRED = "fired"

    /** Follows guide changes, then sets an alarm per upcoming reminder. Due ones that never fired are posted now. */
    suspend fun rescheduleAll(context: Context, now: Instant = Instant.now()) {
        val app = context.applicationContext
        val repo = DataGraph.get(app).dvrRepository
        val reminders = repo.reanchorReminders(now)
        val names = repo.reminders().let { rows ->
            rows.associate { it.airingId to (repo.channelName(it.channelId) ?: "") }
        }
        val fired = firedIds(app)
        for (r in reminders) {
            if (r.status != ReminderStatus.Scheduled) { cancel(app, r.airingId); continue }
            val name = names[r.airingId].orEmpty().ifEmpty { "this channel" }
            if (r.fireAt.isAfter(now)) {
                fired.remove(r.airingId)
                setAlarm(app, r, name)
            } else if (r in ReminderPlanner.due(listOf(r), now) && r.airingId !in fired) {
                ReminderReceiver.post(app, r.airingId, r.channelId.value, name, r.title)
            }
        }
        saveFired(app, fired)
    }

    /** Sets the alarm for one reminder; call after [com.lordoftheepgs.core.data.DvrRepository.addReminder]. */
    fun schedule(context: Context, reminder: Reminder, channelName: String) = setAlarm(context.applicationContext, reminder, channelName)

    fun cancel(context: Context, airingId: String) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(pendingIntent(context, airingId, "", "", ""))
    }

    internal fun markFired(context: Context, airingId: String) {
        val set = firedIds(context)
        set += airingId
        saveFired(context, set)
    }

    private fun firedIds(context: Context): MutableSet<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(KEY_FIRED, emptySet()).orEmpty().toMutableSet()

    private fun saveFired(context: Context, set: Set<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet(KEY_FIRED, set.toSet()).apply()
    }

    private fun setAlarm(context: Context, r: Reminder, channelName: String) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = pendingIntent(context, r.airingId, r.channelId.value, channelName, r.title)
        val ms = r.fireAt.toEpochMilli()
        try {
            if (RecordingScheduler.canScheduleExact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        }
    }

    private fun pendingIntent(context: Context, airingId: String, channelId: String, channelName: String, title: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(DvrIntents.ACTION_REMINDER)
            .putExtra(DvrIntents.EXTRA_AIRING_ID, airingId)
            .putExtra(DvrIntents.EXTRA_TUNE_CHANNEL_ID, channelId)
            .putExtra(DvrIntents.EXTRA_CHANNEL_NAME, channelName)
            .putExtra(DvrIntents.EXTRA_TITLE, title)
        return PendingIntent.getBroadcast(context, airingId.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}

/** Posts the reminder notification. Tapping it, or the full-screen intent, opens the app with `tune_channel_id`. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DvrIntents.ACTION_REMINDER) return
        val airingId = intent.getStringExtra(DvrIntents.EXTRA_AIRING_ID) ?: return
        val channelId = intent.getStringExtra(DvrIntents.EXTRA_TUNE_CHANNEL_ID) ?: return
        val channelName = intent.getStringExtra(DvrIntents.EXTRA_CHANNEL_NAME).orEmpty().ifEmpty { "this channel" }
        val title = intent.getStringExtra(DvrIntents.EXTRA_TITLE).orEmpty()
        post(context.applicationContext, airingId, channelId, channelName, title)
    }

    companion object {
        internal fun post(context: Context, airingId: String, channelId: String, channelName: String, title: String) {
            DvrNotifications.ensureChannels(context)
            val open = DvrNotifications.appIntent(context, channelId)
            val pi = open?.let {
                PendingIntent.getActivity(context, airingId.hashCode(), it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            }
            val n = DvrNotifications.builder(context, DvrNotifications.CHANNEL_REMINDERS)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("Starting now on $channelName")
                .setContentText(title)
                .setAutoCancel(true)
                .apply {
                    if (pi != null) {
                        setContentIntent(pi)
                        setFullScreenIntent(pi, true)
                    }
                    if (Build.VERSION.SDK_INT < 26) setPriority(android.app.Notification.PRIORITY_HIGH)
                }
                .build()
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(airingId.hashCode(), n)
            ReminderScheduler.markFired(context, airingId)
        }
    }
}
