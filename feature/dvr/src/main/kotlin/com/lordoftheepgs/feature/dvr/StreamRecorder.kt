package com.lordoftheepgs.feature.dvr

import com.lordoftheepgs.core.ingest.HlsParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

sealed interface RecordOutcome {
    /** Recording ran to [endAt] (or the stream ended for good). */
    data class Completed(val bytes: Long) : RecordOutcome

    /** [code] is one of [RecordError]; [bytes] is what was written before it stopped. */
    data class Failed(val code: String, val bytes: Long) : RecordOutcome
}

object RecordError {
    const val DISK_FULL = "disk_full"
    const val STREAM_LOST = "stream_lost"
    const val UNSUPPORTED = "unsupported"
    const val WRITE_FAILED = "write_failed"
    const val NO_STREAM = "no_stream"
    const val CONNECTION_LIMIT = "connection_limit"
}

/**
 * Copies a live stream to a file until [endAt]. Plain streams are copied byte for byte; `.m3u8` playlists are
 * polled and their segments appended in order. A dropped connection is retried up to [maxRetries] times in a
 * row; a connection that then delivers data for [HEALTHY_AFTER_MS] resets the count. This class never logs:
 * stream URLs carry passwords.
 */
class StreamRecorder(
    private val now: () -> Instant = { Instant.now() },
    private val maxRetries: Int = 3,
    private val minFreeBytes: Long = 100L * 1024 * 1024,
) {
    private class SinkException(val code: String) : RuntimeException(code)

    private inner class Sink(val file: File, val onProgress: suspend (Long) -> Unit) {
        private val out = FileOutputStream(file, true)
        var bytes: Long = file.length()
            private set
        private var lastReport = 0L

        fun write(buf: ByteArray, len: Int) {
            try {
                out.write(buf, 0, len)
            } catch (e: IOException) {
                val full = e.message.orEmpty().let { it.contains("ENOSPC") || it.contains("No space", ignoreCase = true) } ||
                    file.parentFile?.usableSpace?.let { it < 1024 * 1024 } == true
                throw SinkException(if (full) RecordError.DISK_FULL else RecordError.WRITE_FAILED)
            }
            bytes += len
        }

        suspend fun report(force: Boolean = false) {
            val t = System.currentTimeMillis()
            if (force || t - lastReport >= PROGRESS_EVERY_MS) {
                lastReport = t
                runCatching { out.flush() }
                onProgress(bytes)
            }
        }

        fun close() = runCatching { out.close() }
    }

    suspend fun record(url: String, file: File, endAt: Instant, onProgress: suspend (Long) -> Unit): RecordOutcome =
        withContext(Dispatchers.IO) {
            val dir = file.parentFile
            if (dir != null && dir.usableSpace < minFreeBytes) return@withContext RecordOutcome.Failed(RecordError.DISK_FULL, file.length())
            val sink = try {
                Sink(file, onProgress)
            } catch (e: IOException) {
                return@withContext RecordOutcome.Failed(RecordError.WRITE_FAILED, 0)
            }
            try {
                val failure = if (HlsParser.isHlsUrl(url)) recordHls(url, sink, endAt) else recordRaw(url, sink, endAt)
                sink.report(force = true)
                failure?.let { RecordOutcome.Failed(it, sink.bytes) } ?: RecordOutcome.Completed(sink.bytes)
            } catch (e: SinkException) {
                sink.report(force = true)
                RecordOutcome.Failed(e.code, sink.bytes)
            } finally {
                sink.close()
            }
        }

    /** Returns null on success or a [RecordError] code. */
    private suspend fun recordRaw(url: String, sink: Sink, endAt: Instant): String? {
        var failures = 0
        while (now().isBefore(endAt)) {
            val started = System.currentTimeMillis()
            val before = sink.bytes
            try {
                copyOnce(url, sink, endAt)
            } catch (e: IOException) {
                // fall through to the retry logic below
            }
            currentCoroutineContext().ensureActive()
            if (!now().isBefore(endAt)) break
            val healthy = sink.bytes > before && System.currentTimeMillis() - started >= HEALTHY_AFTER_MS
            failures = if (healthy) 1 else failures + 1
            if (failures > maxRetries) return RecordError.STREAM_LOST
            delay(RETRY_DELAY_MS * failures)
        }
        return null
    }

    private suspend fun copyOnce(url: String, sink: Sink, endAt: Instant) {
        val conn = open(url)
        val handle = currentCoroutineContext().job.invokeOnCompletion { conn.disconnect() }
        try {
            conn.inputStream.use { input ->
                val buf = ByteArray(64 * 1024)
                while (now().isBefore(endAt)) {
                    currentCoroutineContext().ensureActive()
                    val n = input.read(buf)
                    if (n < 0) return
                    sink.write(buf, n)
                    sink.report()
                }
            }
        } finally {
            handle.dispose()
            conn.disconnect()
        }
    }

    private suspend fun recordHls(url: String, sink: Sink, endAt: Instant): String? {
        var mediaUrl = url
        var failures = 0
        var lastSeq = -1L
        var initWritten = false
        var masterHops = 0
        while (now().isBefore(endAt)) {
            currentCoroutineContext().ensureActive()
            var pollMs = 2000L
            try {
                val playlist = HlsParser.parse(fetchText(mediaUrl), mediaUrl)
                if (playlist.isMaster) {
                    val best = HlsParser.bestVariant(playlist)
                    if (best == null || ++masterHops > 3) return RecordError.UNSUPPORTED
                    mediaUrl = best.uri
                    continue
                }
                if (playlist.encrypted) return RecordError.UNSUPPORTED
                val initUri = playlist.initUri
                if (!initWritten && initUri != null) {
                    val init = fetchBytes(initUri)
                    sink.write(init, init.size)
                }
                initWritten = true
                val fresh = playlist.segments.filter { it.sequence > lastSeq }
                for (seg in fresh) {
                    if (!now().isBefore(endAt)) break
                    val bytes = fetchBytes(seg.uri)
                    sink.write(bytes, bytes.size)
                    sink.report()
                    lastSeq = seg.sequence
                }
                failures = 0
                if (playlist.ended) return null
                pollMs = (playlist.targetDurationSec * 500L).coerceIn(1000L, 5000L)
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                failures++
                if (failures > maxRetries) return RecordError.STREAM_LOST
                pollMs = RETRY_DELAY_MS * failures
            }
            delay(pollMs)
        }
        return null
    }

    private suspend fun fetchBytes(url: String): ByteArray {
        val conn = open(url)
        val handle = currentCoroutineContext().job.invokeOnCompletion { conn.disconnect() }
        try {
            return conn.inputStream.use { readAll(it) }
        } finally {
            handle.dispose()
            conn.disconnect()
        }
    }

    private suspend fun fetchText(url: String): String = String(fetchBytes(url), Charsets.UTF_8)

    private fun readAll(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(32 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    /** Opens [url], following redirects (including http to https). The message of a failure never contains the URL. */
    private fun open(url: String): HttpURLConnection {
        var current = url
        repeat(MAX_REDIRECTS + 1) {
            val c = URL(current).openConnection() as HttpURLConnection
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", com.lordoftheepgs.core.ingest.AppIdentity.userAgent)
            val code = c.responseCode
            when (code) {
                in 200..299 -> return c
                301, 302, 303, 307, 308 -> {
                    val loc = c.getHeaderField("Location")
                    c.disconnect()
                    if (loc.isNullOrBlank()) throw IOException("redirect without location")
                    current = URL(URL(current), loc).toString()
                }
                else -> {
                    c.disconnect()
                    throw IOException("http status $code")
                }
            }
        }
        throw IOException("too many redirects")
    }

    private companion object {
        const val PROGRESS_EVERY_MS = 5_000L
        const val HEALTHY_AFTER_MS = 30_000L
        const val RETRY_DELAY_MS = 2_000L
        const val MAX_REDIRECTS = 5
    }
}
