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
        if (BuildConfig.DEBUG) MainThreadWatchdog.start()
        val hours = getSharedPreferences("lot_settings", MODE_PRIVATE).getString(AppState.KEY_SETTINGS, null)
            ?.let(SettingsCodec::decode)?.refreshIntervalHours ?: 24
        SyncScheduler.schedule(this, interval = Duration.ofHours(hours.toLong()))
    }
}

/**
 * Debug builds only: StrictMode reports disk and network work on the main thread, and a watchdog logs the main
 * thread's stack whenever it stops answering for more than [LIMIT_MS], so the emulator check and logcat show
 * what blocked it.
 */
internal object MainThreadWatchdog {
    private const val LIMIT_MS = 400L
    private const val TAG = "MainThreadWatchdog"

    fun start() {
        android.os.StrictMode.setThreadPolicy(
            android.os.StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites().detectNetwork().penaltyLog().build(),
        )
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        Thread({
            while (true) {
                val answered = java.util.concurrent.atomic.AtomicBoolean(false)
                val sent = android.os.SystemClock.uptimeMillis()
                main.post { answered.set(true) }
                Thread.sleep(LIMIT_MS)
                if (!answered.get()) {
                    val stack = android.os.Looper.getMainLooper().thread.stackTrace.take(25).joinToString("\n  at ")
                    while (!answered.get()) Thread.sleep(50)
                    android.util.Log.w(TAG, "Main thread blocked ${android.os.SystemClock.uptimeMillis() - sent} ms at:\n  at $stack")
                }
                Thread.sleep(200)
            }
        }, TAG).apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
    }
}
