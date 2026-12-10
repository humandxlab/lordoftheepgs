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
        MainThreadWatchdog.start(strict = BuildConfig.DEBUG)
        val hours = getSharedPreferences("lot_settings", MODE_PRIVATE).getString(AppState.KEY_SETTINGS, null)
            ?.let(SettingsCodec::decode)?.refreshIntervalHours ?: 24
        SyncScheduler.schedule(this, interval = Duration.ofHours(hours.toLong()))
    }
}

/**
 * Logs the main thread's stack whenever it stops answering for more than [LIMIT_MS], in every build, so a
 * stall on a real box shows up in logcat (tag MatriArchJank) with what it was doing: one stack when it is
 * first seen, another if it is still stuck, and the total once it frees up. Costs one message every 300 ms.
 * Debug builds also turn on StrictMode for disk and network work on the main thread.
 */
internal object MainThreadWatchdog {
    private const val LIMIT_MS = 150L
    private const val TAG = "MatriArchJank"

    fun start(strict: Boolean) {
        if (strict) {
            android.os.StrictMode.setThreadPolicy(
                android.os.StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites().detectNetwork().penaltyLog().build(),
            )
        }
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val mainThread = android.os.Looper.getMainLooper().thread
        fun stack() = mainThread.stackTrace.take(30).joinToString("\n  at ")
        Thread({
            while (true) {
                val answered = java.util.concurrent.atomic.AtomicBoolean(false)
                val sent = android.os.SystemClock.uptimeMillis()
                main.post { answered.set(true) }
                Thread.sleep(LIMIT_MS)
                if (!answered.get()) {
                    val first = stack()
                    Thread.sleep(LIMIT_MS)
                    val second = if (!answered.get()) stack() else null
                    while (!answered.get()) Thread.sleep(20)
                    val ms = android.os.SystemClock.uptimeMillis() - sent
                    android.util.Log.w(TAG, "Main thread blocked $ms ms. At ${LIMIT_MS} ms:\n  at $first" +
                        (second?.let { "\nAt ${LIMIT_MS * 2} ms:\n  at $it" } ?: ""))
                }
                Thread.sleep(150)
            }
        }, TAG).apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
    }
}
