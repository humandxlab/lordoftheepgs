package com.lordoftheepgs.tv

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lordoftheepgs.core.ingest.SettingsCodec
import com.lordoftheepgs.feature.dvr.DvrBoot

/** Restores recording and reminder alarms after a restart, and opens the app when "Start on boot" is on. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != "android.intent.action.QUICKBOOT_POWERON") return
        DvrBoot.reschedule(context)
        val settings = context.getSharedPreferences("lot_settings", Context.MODE_PRIVATE)
            .getString(AppState.KEY_SETTINGS, null)?.let(SettingsCodec::decode)
        if (settings?.startOnBoot == true) {
            runCatching {
                context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
}
