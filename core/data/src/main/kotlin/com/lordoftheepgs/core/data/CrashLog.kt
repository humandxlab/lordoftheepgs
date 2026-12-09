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
    private val pendingMarker = File(context.applicationContext.filesDir, "crash.pending")

    fun install() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                append(error)
                pendingMarker.writeText("1")
            } catch (e: Throwable) {
                // never let logging hide the real crash
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** Keeps a problem the app recovered from, so Settings > Report a problem can show it. */
    fun record(error: Throwable) = runCatching { append(error) }.let { }

    fun read(): String? = synchronized(LOCK) { runCatching { file.takeIf { it.isFile }?.readText() }.getOrNull()?.takeIf { it.isNotBlank() } }

    /** True when the app closed on a crash since the viewer last saw the report. */
    fun pending(): Boolean = pendingMarker.isFile

    fun clearPending() { pendingMarker.delete() }

    /** The most recent entry only, links and logins already removed. */
    fun lastEntry(): String? = read()?.let { log -> log.substring(log.lastIndexOf("\n[").let { if (it < 0) 0 else it + 1 }).trim() }?.takeIf { it.isNotBlank() }

    /**
     * Sends [report] (a redacted stack trace plus app and Android versions, nothing else) to the download site's
     * /crash endpoint. Returns true when it was accepted.
     */
    fun send(report: String, userAgent: String, url: String = "https://matriarch.humandx.ca/crash"): Boolean = runCatching {
        val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "text/plain; charset=utf-8")
            c.setRequestProperty("User-Agent", userAgent)
            val body = CrashRedaction.redact(report).take(16 * 1024)
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            c.responseCode in 200..299
        } finally {
            c.disconnect()
        }
    }.getOrDefault(false)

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
