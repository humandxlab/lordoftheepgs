package com.lordoftheepgs.core.data

import com.lordoftheepgs.core.ingest.AppUpdate
import com.lordoftheepgs.core.ingest.AppVersion
import com.lordoftheepgs.core.ingest.HttpFetcher
import com.lordoftheepgs.core.ingest.UpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.IOException

/** Looks for a newer app version in the source registry JSON kept in viewer_state. */
class UpdateChecker(private val db: GuideDatabase, private val fetcher: HttpFetcher) {
    /** The newer version's info, or null when the app is current or the registry has no app entry. */
    suspend fun check(currentVersion: String): UpdateInfo? =
        AppUpdate.newerThan(db.viewer().get(REGISTRY_KEY), currentVersion)

    /** Downloads the registry JSON (at most 256 KB) and stores it. Throws [IOException] if it is too large or not a JSON object. */
    suspend fun refreshRegistry(url: String) {
        val text = withContext(Dispatchers.IO) {
            val trimmed = url.trim()
            if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://")) throw IOException("The registry address is not valid.")
            fetcher.open(trimmed).use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > MAX_BYTES) throw IOException("The registry is too large.")
                }
                out.toString("UTF-8")
            }
        }
        val valid = try {
            Json.parseToJsonElement(text) is JsonObject
        } catch (e: Exception) {
            false
        }
        if (!valid) throw IOException("The registry is not valid.")
        db.viewer().put(ViewerStateEntity(REGISTRY_KEY, text))
    }

    /** Fetches the download site's version.json (at most 64 KB). Null when it can't be read or parsed. */
    suspend fun published(url: String = AppUpdate.VERSION_URL): AppVersion? = withContext(Dispatchers.IO) {
        runCatching {
            fetcher.open(url.trim()).use { input ->
                val bytes = input.readNBytesCompat(VERSION_MAX_BYTES + 1)
                if (bytes.size > VERSION_MAX_BYTES) null else AppUpdate.fromVersionJson(String(bytes, Charsets.UTF_8))
            }
        }.getOrNull()
    }

    /** True when the last automatic check was more than [intervalMs] ago (or never). */
    suspend fun due(nowMs: Long, intervalMs: Long = DAY_MS): Boolean {
        val last = db.viewer().get(CHECKED_KEY)?.toLongOrNull() ?: return true
        return nowMs - last >= intervalMs || nowMs < last
    }

    suspend fun markChecked(nowMs: Long) = db.viewer().put(ViewerStateEntity(CHECKED_KEY, nowMs.toString()))

    suspend fun dismissedCode(): Long? = db.viewer().get(DISMISSED_KEY)?.toLongOrNull()

    suspend fun dismiss(versionCode: Long) = db.viewer().put(ViewerStateEntity(DISMISSED_KEY, versionCode.toString()))

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (out.size() < limit) {
            val n = read(buf, 0, minOf(buf.size, limit - out.size()))
            if (n < 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private companion object {
        const val CHECKED_KEY = "update_checked_at"
        const val DISMISSED_KEY = "update_dismissed_code"
        const val VERSION_MAX_BYTES = 64 * 1024
        const val DAY_MS = 24L * 60 * 60 * 1000
        const val REGISTRY_KEY = "source_registry"
        const val MAX_BYTES = 256 * 1024
    }
}
