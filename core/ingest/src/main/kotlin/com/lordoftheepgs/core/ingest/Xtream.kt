package com.lordoftheepgs.core.ingest

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeToSequence
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64

/** An Xtream Codes login. The password never appears in [toString] or logs. */
class XtreamAccount(server: String, val username: String, val password: String) {
    /** Scheme, host and port, with no trailing slash or player_api.php. */
    val baseUrl: String = normalise(server)

    override fun toString(): String = "XtreamAccount($baseUrl, user=$username, password=***)"

    private companion object {
        fun normalise(server: String): String {
            var s = server.trim()
            if (!s.startsWith("http://", true) && !s.startsWith("https://", true)) s = "http://$s"
            s = s.substringBefore("/player_api.php").substringBefore("/get.php").trimEnd('/')
            return s
        }
    }
}

/** Builds every Xtream URL in one place, so credentials are encoded consistently and never logged. */
class XtreamUrls(private val account: XtreamAccount) {
    private fun enc(v: String) = URLEncoder.encode(v, "UTF-8")
    private val auth get() = "username=${enc(account.username)}&password=${enc(account.password)}"
    private val path get() = "${enc(account.username)}/${enc(account.password)}"

    fun playerApi(action: String? = null, vararg extra: Pair<String, String>): String = buildString {
        append(account.baseUrl).append("/player_api.php?").append(auth)
        if (action != null) append("&action=").append(enc(action))
        extra.forEach { (k, v) -> append('&').append(enc(k)).append('=').append(enc(v)) }
    }

    fun xmltv(): String = "${account.baseUrl}/xmltv.php?$auth"

    fun live(streamId: Long, extension: String = "ts"): String = "${account.baseUrl}/live/$path/$streamId.$extension"

    fun movie(streamId: Long, extension: String): String = "${account.baseUrl}/movie/$path/$streamId.$extension"

    fun episode(episodeId: Long, extension: String): String = "${account.baseUrl}/series/$path/$episodeId.$extension"

    /** Catch-up: the server reads the start in its own time zone, as `yyyy-MM-dd:HH-mm`. */
    fun timeshift(streamId: Long, start: Instant, durationMinutes: Long, serverZone: ZoneId, extension: String = "ts"): String {
        val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd:HH-mm").withZone(serverZone).format(start)
        return "${account.baseUrl}/timeshift/$path/$durationMinutes/$stamp/$streamId.$extension"
    }
}

data class XtreamAccountInfo(
    val authenticated: Boolean,
    val status: String?,
    val expiresAt: Instant?,
    val maxConnections: Int?,
    val activeConnections: Int?,
    val allowedFormats: List<String>,
    val serverTimezone: ZoneId?,
)

data class XtreamCategory(val id: String, val name: String)

data class XtreamLiveStream(
    val streamId: Long,
    val number: String?,
    val name: String,
    val icon: String?,
    val epgChannelId: String?,
    val categoryIds: List<String>,
    val archiveDays: Int,
)

data class XtreamShortEpg(val title: String, val description: String?, val start: Instant, val end: Instant)

/** Lenient readers for Xtream JSON, where numbers often arrive as strings and fields go missing. */
object XtreamJson {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun accountInfo(text: String): XtreamAccountInfo {
        val root = json.parseToJsonElement(text) as? JsonObject ?: throw IOException("Unexpected login response")
        val user = root["user_info"] as? JsonObject ?: JsonObject(emptyMap())
        val server = root["server_info"] as? JsonObject ?: JsonObject(emptyMap())
        return XtreamAccountInfo(
            authenticated = user.str("auth") == "1",
            status = user.str("status"),
            expiresAt = user.str("exp_date")?.toLongOrNull()?.let(Instant::ofEpochSecond),
            maxConnections = user.str("max_connections")?.toIntOrNull(),
            activeConnections = user.str("active_cons")?.toIntOrNull(),
            allowedFormats = (user["allowed_output_formats"] as? JsonArray)?.mapNotNull { it.prim() }.orEmpty(),
            serverTimezone = server.str("timezone")?.let { runCatching { ZoneId.of(it) }.getOrNull() },
        )
    }

    fun categories(text: String): List<XtreamCategory> = array(text).mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val id = o.str("category_id") ?: return@mapNotNull null
        XtreamCategory(id, o.str("category_name").orEmpty().trim())
    }

    fun liveStreams(text: String): List<XtreamLiveStream> = array(text).mapNotNull(::liveStream)

    /**
     * Reads `get_live_streams` straight from the network, one channel at a time. Big providers send
     * tens of megabytes here, and holding it all as one string and one tree ran low-memory boxes
     * out of memory while a playlist was being added.
     */
    @OptIn(ExperimentalSerializationApi::class)
    fun liveStreams(stream: InputStream): List<XtreamLiveStream> {
        val input = BufferedInputStream(stream, 64 * 1024)
        input.mark(64 * 1024)
        var first = input.read()
        while (first != -1 && first.toChar().isWhitespace()) first = input.read()
        input.reset()
        if (first != '['.code) return liveStreams(input.readBytes().toString(Charsets.UTF_8)) // object keyed by id
        val out = ArrayList<XtreamLiveStream>()
        json.decodeToSequence<JsonElement>(input, DecodeSequenceMode.ARRAY_WRAPPED).forEach { e -> liveStream(e)?.let(out::add) }
        return out
    }

    private fun liveStream(e: JsonElement): XtreamLiveStream? {
        val o = e as? JsonObject ?: return null
        val id = o.str("stream_id")?.toLongOrNull() ?: return null
        val categoryIds = ((o["category_ids"] as? JsonArray)?.mapNotNull { it.prim() }.orEmpty() + listOfNotNull(o.str("category_id"))).distinct()
        val archive = if (o.str("tv_archive") == "1") o.str("tv_archive_duration")?.toIntOrNull() ?: 0 else 0
        return XtreamLiveStream(
            streamId = id,
            number = o.str("num")?.takeIf { it != "0" },
            name = o.str("name").orEmpty().trim(),
            icon = o.str("stream_icon")?.trim()?.ifEmpty { null },
            epgChannelId = o.str("epg_channel_id")?.trim()?.ifEmpty { null },
            categoryIds = categoryIds,
            archiveDays = archive,
        )
    }

    /** `get_short_epg` / `get_simple_data_table`: titles and descriptions are Base64. */
    fun shortEpg(text: String): List<XtreamShortEpg> {
        val root = json.parseToJsonElement(text) as? JsonObject ?: return emptyList()
        val listings = root["epg_listings"] as? JsonArray ?: return emptyList()
        return listings.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val start = o.str("start_timestamp")?.toLongOrNull() ?: return@mapNotNull null
            val stop = o.str("stop_timestamp")?.toLongOrNull() ?: return@mapNotNull null
            if (stop <= start) return@mapNotNull null
            XtreamShortEpg(b64(o.str("title")) ?: return@mapNotNull null, b64(o.str("description")), Instant.ofEpochSecond(start), Instant.ofEpochSecond(stop))
        }
    }

    private fun array(text: String): JsonArray = when (val e = json.parseToJsonElement(text)) {
        is JsonArray -> e
        is JsonObject -> JsonArray(e.values.toList()) // some panels return an object keyed by id
        else -> JsonArray(emptyList())
    }

    private fun b64(v: String?): String? = v?.let {
        runCatching { String(Base64.getDecoder().decode(it), Charsets.UTF_8) }.getOrDefault(it)
    }?.trim()?.ifEmpty { null }

    private fun JsonObject.str(key: String): String? = this[key]?.prim()
    private fun JsonElement.prim(): String? = if (this is JsonPrimitive && this !is JsonNull) contentOrNull else null
}

/** The one network seam: fetch a URL as a stream. Production uses HttpURLConnection or OkHttp; tests use a map. */
fun interface HttpFetcher {
    fun open(url: String): InputStream
}

class XtreamClient(account: XtreamAccount, private val http: HttpFetcher) {
    val urls = XtreamUrls(account)

    private fun text(url: String) = http.open(url).use { it.readBytes().toString(Charsets.UTF_8) }

    fun login(): XtreamAccountInfo = XtreamJson.accountInfo(text(urls.playerApi()))
    fun liveCategories(): List<XtreamCategory> = XtreamJson.categories(text(urls.playerApi("get_live_categories")))
    fun liveStreams(): List<XtreamLiveStream> = http.open(urls.playerApi("get_live_streams")).use { XtreamJson.liveStreams(it) }
    fun shortEpg(streamId: Long, limit: Int = 4): List<XtreamShortEpg> =
        XtreamJson.shortEpg(text(urls.playerApi("get_short_epg", "stream_id" to "$streamId", "limit" to "$limit")))

    /** Streams the provider's full guide into [sink]. */
    fun guide(sink: XmltvSink): XmltvStats = http.open(urls.xmltv()).use { XmltvParser.parse(it, sink) }
}
