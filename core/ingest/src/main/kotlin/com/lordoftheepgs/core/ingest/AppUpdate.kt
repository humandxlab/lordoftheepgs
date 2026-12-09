package com.lordoftheepgs.core.ingest

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

data class UpdateInfo(val latestVersion: String, val downloadUrl: String?)

/** A published build, as described by the download site's version.json. */
data class AppVersion(val versionCode: Long, val versionName: String, val url: String?)

object AppUpdate {
    /** True when [candidate] is a newer version than [current]. Accepts "v1.2.3", "1.2", "1.2.3-beta" (older than 1.2.3). */
    fun isNewer(candidate: String, current: String): Boolean = compare(candidate, current) > 0

    fun compare(a: String, b: String): Int {
        val pa = parse(a)
        val pb = parse(b)
        for (i in 0 until maxOf(pa.first.size, pb.first.size)) {
            val c = (pa.first.getOrElse(i) { 0 }).compareTo(pb.first.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return when {
            pa.second == pb.second -> 0
            pa.second -> -1 // pre-release sorts before the release
            else -> 1
        }
    }

    private fun parse(v: String): Pair<List<Int>, Boolean> {
        val s = v.trim().removePrefix("v").removePrefix("V")
        val core = s.substringBefore('-').substringBefore('+')
        val nums = core.split('.').map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
        return nums to s.substringBefore('+').contains('-')
    }

    /** Reads {"app":{"latestVersion","downloadUrl"}} from the registry JSON. Returns null when absent or malformed. */
    fun fromRegistry(json: String?): UpdateInfo? {
        if (json.isNullOrBlank()) return null
        return try {
            val app = (Json.parseToJsonElement(json) as? JsonObject)?.obj("app") ?: return null
            val version = app.str("latestVersion")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            UpdateInfo(version, app.str("downloadUrl")?.takeIf { it.startsWith("https://") || it.startsWith("http://") })
        } catch (e: Exception) {
            null
        }
    }

    /** The info only when it is newer than [currentVersion]. */
    fun newerThan(json: String?, currentVersion: String): UpdateInfo? =
        fromRegistry(json)?.takeIf { isNewer(it.latestVersion, currentVersion) }

    /** Where every box learns about new builds. */
    const val VERSION_URL = "https://matriarch.humandx.ca/version.json"

    /** What the notice tells people to open on their TV. */
    const val DOWNLOAD_PAGE = "matriarch.humandx.ca/tv"

    /**
     * Reads {"versionCode": 123, "versionName": "0.1.23", "url": "https://..."}. Returns null when the
     * code is missing or not a positive whole number. A url that isn't https is dropped.
     */
    fun fromVersionJson(text: String?): AppVersion? {
        if (text.isNullOrBlank()) return null
        return try {
            val o = Json.parseToJsonElement(text) as? JsonObject ?: return null
            fun prim(key: String) = (o[key] as? JsonPrimitive)?.content?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
            val code = prim("versionCode")?.let { it.toLongOrNull() ?: it.toDoubleOrNull()?.takeIf { d -> d % 1.0 == 0.0 }?.toLong() } ?: return null
            if (code <= 0) return null
            AppVersion(code, prim("versionName") ?: code.toString(), prim("url")?.takeIf { it.startsWith("https://") })
        } catch (e: Exception) {
            null
        }
    }

    /** The published build only when it is newer than [installedCode] and the viewer hasn't dismissed it. */
    fun noticeFor(published: AppVersion?, installedCode: Long, dismissedCode: Long?): AppVersion? =
        published?.takeIf { it.versionCode > installedCode && it.versionCode != dismissedCode }
}
