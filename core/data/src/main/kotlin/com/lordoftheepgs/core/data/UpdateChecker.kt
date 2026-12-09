package com.lordoftheepgs.core.data

import com.lordoftheepgs.core.ingest.AppUpdate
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

    private companion object {
        const val REGISTRY_KEY = "source_registry"
        const val MAX_BYTES = 256 * 1024
    }
}
