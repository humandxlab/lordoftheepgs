package com.lordoftheepgs.core.ingest

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

data class VodCategory(val id: String, val name: String)

data class VodStream(
    val streamId: Long,
    val name: String,
    val icon: String?,
    val rating: Double?,
    /** Epoch seconds the provider added the title, if known. */
    val added: Long?,
    val categoryIds: List<String>,
    val containerExtension: String?,
)

data class VodInfo(
    val plot: String?,
    val cast: String?,
    val director: String?,
    val genre: String?,
    val releaseDate: String?,
    val durationSecs: Long?,
    val backdrop: String?,
    val trailer: String?,
    val containerExtension: String?,
)

data class Series(
    val seriesId: Long,
    val name: String,
    val cover: String?,
    val plot: String?,
    val genre: String?,
    val rating: Double?,
    val lastModified: Long?,
    val categoryIds: List<String>,
)

data class Season(val number: Int, val name: String?, val cover: String?)

data class Episode(
    val id: Long,
    val season: Int,
    val number: Int,
    val title: String,
    val containerExtension: String?,
    val plot: String?,
    val durationSecs: Long?,
    val image: String?,
)

data class SeriesInfo(val seasons: List<Season>, val episodes: Map<Int, List<Episode>>)

/** Where the viewer stopped in a movie or episode. */
data class ResumePoint(val contentId: String, val positionMs: Long, val durationMs: Long) {
    /** Offer to resume only when well past the start and not near the end. */
    fun shouldResume(): Boolean = positionMs > RESUME_MARGIN_MS && durationMs - positionMs > RESUME_MARGIN_MS

    fun isWatched(): Boolean = durationMs > 0 && positionMs * 100 >= durationMs * 92

    private companion object {
        const val RESUME_MARGIN_MS = 2 * 60 * 1000L
    }
}

/** Lenient readers for the Xtream VOD and series endpoints. */
object XtreamVodJson {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun categories(text: String): List<VodCategory> = array(text).mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val id = o.str("category_id") ?: return@mapNotNull null
        VodCategory(id, o.str("category_name").orEmpty().trim())
    }

    fun vodStreams(text: String): List<VodStream> = array(text).mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val id = o.long("stream_id") ?: return@mapNotNull null
        VodStream(
            streamId = id,
            name = o.str("name").orEmpty().trim(),
            icon = o.str("stream_icon"),
            rating = o.double("rating") ?: o.double("rating_5based"),
            added = o.long("added"),
            categoryIds = categoryIds(o),
            containerExtension = o.str("container_extension"),
        )
    }

    fun vodInfo(text: String): VodInfo? {
        val root = parse(text) as? JsonObject ?: return null
        val info = root["info"] as? JsonObject ?: return null
        val data = root["movie_data"] as? JsonObject
        return VodInfo(
            plot = info.str("plot") ?: info.str("description"),
            cast = info.str("cast") ?: info.str("actors"),
            director = info.str("director"),
            genre = info.str("genre"),
            releaseDate = info.str("releasedate") ?: info.str("release_date"),
            durationSecs = info.long("duration_secs") ?: clock(info.str("duration")),
            backdrop = first(info["backdrop_path"]) ?: info.str("backdrop"),
            trailer = info.str("youtube_trailer") ?: info.str("trailer"),
            containerExtension = data?.str("container_extension") ?: info.str("container_extension"),
        )
    }

    fun series(text: String): List<Series> = array(text).mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val id = o.long("series_id") ?: return@mapNotNull null
        Series(
            seriesId = id,
            name = o.str("name").orEmpty().trim(),
            cover = o.str("cover"),
            plot = o.str("plot"),
            genre = o.str("genre"),
            rating = o.double("rating") ?: o.double("rating_5based"),
            lastModified = o.long("last_modified"),
            categoryIds = categoryIds(o),
        )
    }

    fun seriesInfo(text: String): SeriesInfo? {
        val root = parse(text) as? JsonObject ?: return null
        val seasons = (asList(root["seasons"])).mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val n = o.int("season_number") ?: return@mapNotNull null
            Season(n, o.str("name"), o.str("cover"))
        }.sortedBy { it.number }

        val episodes = sortedMapOf<Int, List<Episode>>()
        val raw = root["episodes"]
        val groups: List<Pair<Int?, JsonElement>> = when (raw) {
            is JsonObject -> raw.entries.map { (k, v) -> k.trim().toIntOrNull() to v }
            is JsonArray -> raw.map { null to it }
            else -> emptyList()
        }
        for ((keySeason, group) in groups) {
            val items = if (group is JsonObject && group["id"] == null) group.values.toList() else asList(group)
            for (e in items) {
                val ep = (e as? JsonObject)?.let { episode(it, keySeason) } ?: continue
                episodes[ep.season] = (episodes[ep.season].orEmpty() + ep)
            }
        }
        val sorted = episodes.mapValues { (_, v) -> v.sortedBy { it.number } }
        // Seasons present only as episode groups still get an entry.
        val known = seasons.map { it.number }.toSet()
        val allSeasons = (seasons + sorted.keys.filter { it !in known }.map { Season(it, null, null) }).sortedBy { it.number }
        return SeriesInfo(allSeasons, sorted)
    }

    private fun episode(o: JsonObject, keySeason: Int?): Episode? {
        val id = o.long("id") ?: return null
        val info = o["info"] as? JsonObject
        return Episode(
            id = id,
            season = o.int("season") ?: keySeason ?: 0,
            number = o.int("episode_num") ?: 0,
            title = o.str("title").orEmpty().trim(),
            containerExtension = o.str("container_extension"),
            plot = info?.str("plot"),
            durationSecs = info?.long("duration_secs") ?: clock(info?.str("duration")),
            image = info?.str("movie_image") ?: info?.str("cover_big"),
        )
    }

    private fun parse(text: String): JsonElement? = runCatching { json.parseToJsonElement(text) }.getOrNull()

    private fun array(text: String): JsonArray = asList(parse(text)).let(::JsonArray)

    /** Arrays pass through; objects keyed by id become their values; anything else is empty. */
    private fun asList(e: JsonElement?): List<JsonElement> = when (e) {
        is JsonArray -> e.toList()
        is JsonObject -> e.values.toList()
        else -> emptyList()
    }

    private fun categoryIds(o: JsonObject): List<String> =
        (asList(o["category_ids"]).mapNotNull { it.prim() } + listOfNotNull(o.str("category_id"))).distinct()

    private fun first(e: JsonElement?): String? = when (e) {
        is JsonArray -> e.firstNotNullOfOrNull { it.prim() }
        else -> e?.prim()
    }

    /** `HH:MM:SS` or `MM:SS` to seconds. */
    private fun clock(v: String?): Long? {
        val parts = v?.split(':')?.map { it.trim().toLongOrNull() ?: return null } ?: return null
        if (parts.size !in 2..3) return null
        return parts.fold(0L) { acc, p -> acc * 60 + p }
    }

    private fun JsonObject.str(key: String): String? = this[key]?.prim()?.trim()?.ifEmpty { null }
    private fun JsonObject.long(key: String): Long? = str(key)?.let { it.toLongOrNull() ?: it.toDoubleOrNull()?.toLong() }
    private fun JsonObject.int(key: String): Int? = long(key)?.toInt()
    private fun JsonObject.double(key: String): Double? = str(key)?.toDoubleOrNull()
    private fun JsonElement.prim(): String? = if (this is JsonPrimitive && this !is JsonNull) contentOrNull else null
}

/** Fetches VOD and series listings for one account. */
class XtreamVodClient(account: XtreamAccount, private val http: HttpFetcher) {
    val urls = XtreamUrls(account)

    private fun text(url: String) = http.open(url).use { it.readBytes().toString(Charsets.UTF_8) }

    fun vodCategories(): List<VodCategory> = XtreamVodJson.categories(text(urls.playerApi("get_vod_categories")))

    fun vodStreams(categoryId: String? = null): List<VodStream> = XtreamVodJson.vodStreams(
        text(if (categoryId == null) urls.playerApi("get_vod_streams") else urls.playerApi("get_vod_streams", "category_id" to categoryId)),
    )

    fun vodInfo(vodId: Long): VodInfo? = XtreamVodJson.vodInfo(text(urls.playerApi("get_vod_info", "vod_id" to "$vodId")))

    fun seriesCategories(): List<VodCategory> = XtreamVodJson.categories(text(urls.playerApi("get_series_categories")))

    fun series(categoryId: String? = null): List<Series> = XtreamVodJson.series(
        text(if (categoryId == null) urls.playerApi("get_series") else urls.playerApi("get_series", "category_id" to categoryId)),
    )

    fun seriesInfo(seriesId: Long): SeriesInfo? = XtreamVodJson.seriesInfo(text(urls.playerApi("get_series_info", "series_id" to "$seriesId")))
}
