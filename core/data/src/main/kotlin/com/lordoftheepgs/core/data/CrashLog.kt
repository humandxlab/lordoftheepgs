package com.lordoftheepgs.core.data

import android.content.Context
import com.lordoftheepgs.core.ingest.CrashRedaction
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Keeps the last 64 KB of crash traces in filesDir/crash.log, with links removed. Nothing is sent anywhere. */
class CrashLog(context: Context) {
    private val file = File(context.applicationContext.filesDir, "crash.log")

    fun install() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                append(error)
            } catch (e: Throwable) {
                // never let logging hide the real crash
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** Keeps a problem the app recovered from, so Settings > Report a problem can show it. */
    fun record(error: Throwable) = runCatching { append(error) }.let { }

    fun read(): String? = synchronized(LOCK) { runCatching { file.takeIf { it.isFile }?.readText() }.getOrNull()?.takeIf { it.isNotBlank() } }

    fun clear() {
        synchronized(LOCK) { file.delete() }
    }

    private fun append(error: Throwable) {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date())
        val entry = CrashRedaction.redact("[$stamp]\n$trace\n")
        synchronized(LOCK) {
            val old = if (file.isFile) file.readText() else ""
            file.writeText(CrashRedaction.tail(old + entry, MAX_CHARS))
        }
    }

    private companion object {
        val LOCK = Any()
        const val MAX_CHARS = 64 * 1024
    }
}
