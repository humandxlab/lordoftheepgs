package com.lordoftheepgs.feature.dvr

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build

/** Intent actions and extras shared with the app. */
object DvrIntents {
    const val ACTION_START_RECORDING = "com.lordoftheepgs.feature.dvr.action.START_RECORDING"
    const val ACTION_STOP_RECORDING = "com.lordoftheepgs.feature.dvr.action.STOP_RECORDING"
    const val ACTION_REMINDER = "com.lordoftheepgs.feature.dvr.action.REMINDER"

    const val EXTRA_RECORDING_ID = "recording_id"
    const val EXTRA_AIRING_ID = "airing_id"
    const val EXTRA_CHANNEL_NAME = "channel_name"
    const val EXTRA_TITLE = "title"

    /** Set on the intent that opens the app from a reminder: the channel to tune to. */
    const val EXTRA_TUNE_CHANNEL_ID = "tune_channel_id"
}

object DvrNotifications {
    const val CHANNEL_RECORDING = "dvr_recording"
    const val CHANNEL_REMINDERS = "dvr_reminders"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_RECORDING, "Recordings", NotificationManager.IMPORTANCE_LOW)
                .apply { description = "Shown while a programme is being recorded" },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, "Reminders", NotificationManager.IMPORTANCE_HIGH)
                .apply { description = "Tells you when a programme you asked about is starting" },
        )
    }

    @Suppress("DEPRECATION")
    fun builder(context: Context, channelId: String): Notification.Builder =
        if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, channelId) else Notification.Builder(context)

    /** Opens the app, optionally on a channel. Works on TV launchers that only expose a leanback entry. */
    fun appIntent(context: Context, tuneChannelId: String?): Intent? {
        val pm = context.packageManager
        val base = pm.getLaunchIntentForPackage(context.packageName) ?: pm.getLeanbackLaunchIntentForPackage(context.packageName) ?: return null
        return base.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (tuneChannelId != null) putExtra(DvrIntents.EXTRA_TUNE_CHANNEL_ID, tuneChannelId)
        }
    }
}
