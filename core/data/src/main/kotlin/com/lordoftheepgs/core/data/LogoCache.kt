package com.lordoftheepgs.core.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import com.lordoftheepgs.core.model.CachedLogo
import com.lordoftheepgs.core.model.LogoAnalysis
import com.lordoftheepgs.core.model.LogoCachePolicy
import com.lordoftheepgs.core.model.LogoContrast
import com.lordoftheepgs.core.model.LogoSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** A decoded logo and how to draw it on the dark tile. */
class LogoImage(val bitmap: Bitmap, val analysis: LogoAnalysis)

/**
 * Downloads channel logos into `cacheDir/logos` and decodes them to at most [MAX_DECODE_PX] on the
 * long side. Files are keyed by a hash of the URL; they are re-fetched after
 * [LogoCachePolicy.REFRESH_AFTER_MS] (a stale file still serves when the refresh fails) and the
 * least recently used files are dropped past [maxEntries] or [maxBytes]. URLs are never logged.
 */
class LogoCache(
    context: Context,
    private val maxEntries: Int = 600,
    private val maxBytes: Long = 24L * 1024 * 1024,
    private val allowInvert: Boolean = false,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val dir = File(context.cacheDir, "logos").also { it.mkdirs() }
    private val memory = LruCache<String, LogoImage>(64)
    private val lock = Any()

    /** Null when the URL gives nothing usable (download failed, too large, not an image, blank). */
    suspend fun load(url: String): LogoImage? = withContext(Dispatchers.IO) {
        val clean = url.trim()
        if (clean.isEmpty()) return@withContext null
        val key = LogoCachePolicy.cacheKey(clean, LogoSize(0, 0))
        val bytes = if (clean.startsWith("data:", ignoreCase = true)) {
            decodeDataUri(clean)
        } else {
            memory.get(key)?.let { hit ->
                // Fresh enough while it sits in memory; the file's age decides across restarts.
                if (!isStale(key)) return@withContext hit
            }
            bytesFor(key, clean)
        } ?: return@withContext null
        val image = decode(bytes) ?: return@withContext null
        if (!clean.startsWith("data:", ignoreCase = true)) memory.put(key, image)
        image
    }

    /** Removes every cached logo. */
    fun clear() {
        memory.evictAll()
        synchronized(lock) { dir.listFiles()?.forEach { it.delete() } }
    }

    private fun bytesFor(key: String, url: String): ByteArray? {
        val cached = synchronized(lock) { find(key) }
        val now = clock()
        if (cached != null) {
            val fetchedAt = fetchedAt(cached)
            if (!LogoCachePolicy.needsRefresh(fetchedAt, now)) {
                synchronized(lock) { cached.setLastModified(now) }
                return runCatching { cached.readBytes() }.getOrNull()
            }
        }
        val fresh = download(url)
        if (fresh == null) {
            // Offline or provider down: an old logo beats none.
            return cached?.let { runCatching { it.readBytes() }.getOrNull() }
        }
        synchronized(lock) {
            cached?.delete()
            val file = File(dir, "$key.$now.img")
            val tmp = File(dir, "$key.tmp")
            try {
                tmp.writeBytes(fresh)
                if (tmp.renameTo(file)) file.setLastModified(now) else tmp.delete()
            } catch (_: Exception) {
                tmp.delete()
            }
            evict()
        }
        return fresh
    }

    private fun isStale(key: String): Boolean = synchronized(lock) {
        val f = find(key) ?: return true
        LogoCachePolicy.needsRefresh(fetchedAt(f), clock())
    }

    private fun find(key: String): File? =
        dir.listFiles { f -> f.name.startsWith("$key.") && f.name.endsWith(".img") }?.maxByOrNull { it.lastModified() }

    private fun fetchedAt(file: File): Long =
        file.name.removeSuffix(".img").substringAfterLast('.').toLongOrNull() ?: file.lastModified()

    private fun evict() {
        val files = dir.listFiles { f -> f.name.endsWith(".img") } ?: return
        val entries = files.map { CachedLogo(it.name, it.length(), it.lastModified(), fetchedAt(it)) }
        val drop = LinkedHashSet(LogoCachePolicy.evictionOrder(entries, maxBytes))
        val remaining = entries.filter { it.key !in drop }.sortedBy { it.lastUsedMs }
        if (remaining.size > maxEntries) remaining.take(remaining.size - maxEntries).forEach { drop += it.key }
        drop.forEach { File(dir, it).delete() }
    }

    private fun download(url: String): ByteArray? {
        var target = url
        try {
            repeat(MAX_REDIRECTS + 1) {
                if (!target.startsWith("http://", true) && !target.startsWith("https://", true)) return null
                val conn = URL(target).openConnection() as HttpURLConnection
                try {
                    conn.connectTimeout = CONNECT_TIMEOUT_MS
                    conn.readTimeout = READ_TIMEOUT_MS
                    conn.instanceFollowRedirects = false
                    conn.setRequestProperty("Accept", "image/*")
                    conn.setRequestProperty("User-Agent", com.lordoftheepgs.core.ingest.AppIdentity.userAgent)
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val loc = conn.getHeaderField("Location") ?: return null
                        target = URL(URL(target), loc).toString()
                        return@repeat
                    }
                    if (code != HttpURLConnection.HTTP_OK) return null
                    if (conn.contentLength.toLong() > MAX_BYTES) return null
                    return conn.inputStream.use { input ->
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(8 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            if (out.size() > MAX_BYTES) return null
                        }
                        out.toByteArray().takeIf { it.isNotEmpty() }
                    }
                } finally {
                    conn.disconnect()
                }
            }
        } catch (_: Exception) {
            return null
        }
        return null
    }

    private fun decodeDataUri(uri: String): ByteArray? {
        val comma = uri.indexOf(',')
        if (comma < 0 || !uri.substring(0, comma).contains(";base64", ignoreCase = true)) return null
        return try { Base64.decode(uri.substring(comma + 1), Base64.DEFAULT) } catch (_: IllegalArgumentException) { null }
    }

    private fun decode(bytes: ByteArray): LogoImage? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) return null
        var sample = 1
        while (maxOf(w, h) / (sample * 2) >= MAX_DECODE_PX) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        val longSide = maxOf(bmp.width, bmp.height)
        if (longSide > MAX_DECODE_PX) {
            val scale = MAX_DECODE_PX.toFloat() / longSide
            val scaled = Bitmap.createScaledBitmap(
                bmp, maxOf(1, (bmp.width * scale).toInt()), maxOf(1, (bmp.height * scale).toInt()), true,
            )
            if (scaled !== bmp) bmp.recycle()
            bmp = scaled
        }
        val pixels = IntArray(bmp.width * bmp.height)
        bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        val analysis = LogoContrast.analyze(pixels, bmp.width, bmp.height, allowInvert)
        // A blank or nearly empty image is as good as no logo; the caller draws initials.
        if (analysis.mostlyEmpty) return null
        val box = analysis.bounds
        if (box != null && (box.width < bmp.width || box.height < bmp.height)) {
            val cropped = Bitmap.createBitmap(bmp, box.left, box.top, box.width, box.height)
            if (cropped !== bmp) bmp.recycle()
            bmp = cropped
        }
        return LogoImage(bmp, analysis)
    }

    companion object {
        const val MAX_BYTES = 512 * 1024
        const val MAX_DECODE_PX = 256
        private const val CONNECT_TIMEOUT_MS = 5_000
        private const val READ_TIMEOUT_MS = 8_000
        private const val MAX_REDIRECTS = 3
    }
}
