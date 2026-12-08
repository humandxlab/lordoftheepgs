package com.lordoftheepgs.core.ingest

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** Everything the movie and series browsers need from one source. */
data class VodCatalog(
    val movieCategories: List<VodCategory>,
    val seriesCategories: List<VodCategory>,
    val movies: List<VodStream>,
    val series: List<Series>,
)

/** When a cached catalogue may still be served. */
object VodCachePolicy {
    const val TTL_MS = 6L * 60 * 60 * 1000

    /** Fresh when fetched no more than [ttlMs] ago. A clock that went backwards counts as stale. */
    fun isFresh(fetchedAtMs: Long, nowMs: Long, ttlMs: Long = TTL_MS): Boolean =
        nowMs >= fetchedAtMs && nowMs - fetchedAtMs <= ttlMs
}

/** JSON form of a [VodCatalog] for the on-disk cache. Holds no credentials. */
object VodCatalogCodec {
    const val VERSION = 1

    fun encode(catalog: VodCatalog, fetchedAtMs: Long): String = buildJsonObject {
        put("v", VERSION)
        put("fetchedAt", fetchedAtMs)
        put("mc", cats(catalog.movieCategories))
        put("sc", cats(catalog.seriesCategories))
        put("movies", buildJsonArray {
            catalog.movies.forEach { m ->
                add(buildJsonObject {
                    put("id", m.streamId); put("name", m.name)
                    m.icon?.let { put("icon", it) }
                    m.rating?.let { put("rating", it) }
                    m.added?.let { put("added", it) }
                    put("cats", strings(m.categoryIds))
                    m.containerExtension?.let { put("ext", it) }
                })
            }
        })
        put("series", buildJsonArray {
            catalog.series.forEach { s ->
                add(buildJsonObject {
                    put("id", s.seriesId); put("name", s.name)
                    s.cover?.let { put("cover", it) }
                    s.plot?.let { put("plot", it) }
                    s.genre?.let { put("genre", it) }
                    s.rating?.let { put("rating", it) }
                    s.lastModified?.let { put("mod", it) }
                    put("cats", strings(s.categoryIds))
                })
            }
        })
    }.toString()

    /** Returns the catalogue and its fetch time, or null for malformed or other-version data. */
    fun decode(text: String): Pair<VodCatalog, Long>? = try {
        val root = Json.parseToJsonElement(text) as? JsonObject
        if (root == null || root["v"].long() != VERSION.toLong()) null else {
            val at = root["fetchedAt"].long() ?: return null
            VodCatalog(
                movieCategories = readCats(root["mc"]),
                seriesCategories = readCats(root["sc"]),
                movies = objs(root["movies"]).mapNotNull { o ->
                    VodStream(
                        streamId = o["id"].long() ?: return@mapNotNull null,
                        name = o["name"].str().orEmpty(),
                        icon = o["icon"].str(),
                        rating = o["rating"].dbl(),
                        added = o["added"].long(),
                        categoryIds = readStrings(o["cats"]),
                        containerExtension = o["ext"].str(),
                    )
                },
                series = objs(root["series"]).mapNotNull { o ->
                    Series(
                        seriesId = o["id"].long() ?: return@mapNotNull null,
                        name = o["name"].str().orEmpty(),
                        cover = o["cover"].str(),
                        plot = o["plot"].str(),
                        genre = o["genre"].str(),
                        rating = o["rating"].dbl(),
                        lastModified = o["mod"].long(),
                        categoryIds = readStrings(o["cats"]),
                    )
                },
            ) to at
        }
    } catch (e: Exception) {
        null
    }

    private fun cats(list: List<VodCategory>): JsonArray = buildJsonArray {
        list.forEach { c -> add(buildJsonObject { put("id", c.id); put("name", c.name) }) }
    }

    private fun strings(list: List<String>): JsonArray = buildJsonArray { list.forEach { add(JsonPrimitive(it)) } }

    private fun readCats(e: JsonElement?): List<VodCategory> = objs(e).mapNotNull { o ->
        VodCategory(o["id"].str() ?: return@mapNotNull null, o["name"].str().orEmpty())
    }

    private fun readStrings(e: JsonElement?): List<String> =
        (e as? JsonArray)?.mapNotNull { it.str() }.orEmpty()

    private fun objs(e: JsonElement?): List<JsonObject> = (e as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()

    private fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
    private fun JsonElement?.long(): Long? = (this as? JsonPrimitive)?.longOrNull
    private fun JsonElement?.dbl(): Double? = (this as? JsonPrimitive)?.doubleOrNull
}

/** Mapping between stored progress rows and the browser's resume types. */
object VodProgress {
    fun entry(contentId: String, positionMs: Long, durationMs: Long, lastWatchedMs: Long): WatchEntry =
        WatchEntry(ResumePoint(contentId, positionMs.coerceAtLeast(0), durationMs.coerceAtLeast(0)), lastWatchedMs)

    /** "movie:12" -> 12, or null when [contentId] is not a movie id. */
    fun movieId(contentId: String): Long? =
        contentId.removePrefix("movie:").takeIf { contentId.startsWith("movie:") }?.toLongOrNull()

    fun episodeId(contentId: String): Long? =
        contentId.removePrefix("episode:").takeIf { contentId.startsWith("episode:") }?.toLongOrNull()
}
