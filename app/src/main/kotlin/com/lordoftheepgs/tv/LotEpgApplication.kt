package com.lordoftheepgs.tv

import android.app.Application
import com.lordoftheepgs.core.data.DataGraph
import com.lordoftheepgs.core.data.SyncScheduler
import com.lordoftheepgs.core.ingest.SettingsCodec
import java.time.Duration

class LotEpgApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        com.lordoftheepgs.core.ingest.AppIdentity.userAgent = "MatriArchTV/${BuildConfig.VERSION_NAME}"
        com.lordoftheepgs.feature.player.PlayerNetwork.userAgent = "MatriArchTV/${BuildConfig.VERSION_NAME}"
        DataGraph.get(this).crashLog.install()
        val hours = getSharedPreferences("lot_settings", MODE_PRIVATE).getString(AppState.KEY_SETTINGS, null)
            ?.let(SettingsCodec::decode)?.refreshIntervalHours ?: 24
        SyncScheduler.schedule(this, interval = Duration.ofHours(hours.toLong()))
    }
}
