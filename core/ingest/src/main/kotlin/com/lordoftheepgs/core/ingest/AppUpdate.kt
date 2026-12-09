package com.lordoftheepgs.core.ingest

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

data class UpdateInfo(val latestVersion: String, val downloadUrl: String?)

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
}
