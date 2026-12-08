package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.CatchupCapability
import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ChannelId
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.IOException
import java.io.InputStream
import java.net.URLEncoder
import java.time.Instant

/** Like [HttpFetcher], but with request headers: Stalker portals need a cookie, a bearer token and a MAG user agent. */
fun interface HeaderHttpFetcher {
    fun open(url: String, headers: Map<String, String>): InputStream
}

/**
 * A Stalker / MAG portal login. The MAC identifies the device; it is a credential, so [toString] masks it.
 * [endpoint] is the resolved load.php URL.
 */
class StalkerAccount(portalUrl: String, mac: String, val deviceId: String? = null) {
    val mac: String = mac.trim().uppercase().also {
        require(MAC.matches(it)) { "MAC address must look like 00:1A:79:XX:XX:XX" }
    }
    val endpoint: String = normalise(portalUrl)

    override fun toString(): String = "StalkerAccount($endpoint, mac=${this.mac.take(8)}:**:**:**)"

    companion object {
        private val MAC = Regex("^[0-9A-F]{2}(:[0-9A-F]{2}){5}$")

        fun isValidMac(mac: String): Boolean = MAC.matches(mac.trim().uppercase())

        /**
         * http://host/c/ and http://host/stalker_portal/c/ map to .../server/load.php;
         * portal.php (or a bare host) maps to /portal.php; an explicit load.php is kept.
         */
        fun normalise(portalUrl: String): String {
            var s = portalUrl.trim()
            require(s.isNotEmpty()) { "Portal URL is empty" }
            if (!s.startsWith("http://", true) && !s.startsWith("https://", true)) s = "http://$s"
            s = s.substringBefore('?').substringBefore('#').trimEnd('/')
            val lower = s.lowercase()
            return when {
                lower.endsWith("/load.php") || lower.endsWith("/portal.php") -> s
                lower.endsWith("/c") -> s.dropLast(2) + "/server/load.php"
                lower.endsWith("/server") -> "$s/load.php"
                else -> "$s/portal.php".let { if (hasPath(s)) "$s/server/load.php" else it }
            }
        }

        private fun hasPath(s: String): Boolean = s.substringAfter("://").contains('/')
    }
}

data class StalkerGenre(val id: String, val title: String)

data class StalkerChannel(
    val id: String,
    val name: String,
    val number: String?,
    val cmd: String,
    val logo: String?,
    val genreId: String?,
    val xmltvId: String?,
    val archive: Boolean,
    val archiveHours: Int,
)

data class StalkerEpgEntry(val title: String, val description: String?, val start: Instant, val end: Instant)

data class StalkerProfile(val name: String?, val status: String?, val expires: String?, val raw: Map<String, String>)

/** Lenient readers for Stalker JSON: everything is wrapped in {"js": ...}, and numbers often arrive as strings. */
object StalkerJson {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun js(text: String): JsonElement {
        val root = json.parseToJsonElement(text)
        return (root as? JsonObject)?.get("js") ?: throw IOException("Unexpected portal response")
    }

    fun token(text: String): String =
        ((js(text) as? JsonObject)?.str("token"))?.takeIf { it.isNotBlank() } ?: throw IOException("Portal did not return a token")

    fun profile(text: String): StalkerProfile {
        val o = js(text) as? JsonObject ?: return StalkerProfile(null, null, null, emptyMap())
        val raw = o.entries.mapNotNull { (k, v) -> v.prim()?.let { k to it } }.toMap()
        return StalkerProfile(o.str("name") ?: o.str("login"), o.str("status"), o.str("end_date") ?: o.str("expire_billing_date"), raw)
    }

    fun genres(text: String): List<StalkerGenre> = list(js(text)).mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val id = o.str("id") ?: return@mapNotNull null
        StalkerGenre(id, o.str("title").orEmpty().trim())
    }

    fun channels(text: String): List<StalkerChannel> = list(js(text)).mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val id = o.str("id") ?: return@mapNotNull null
        val cmd = o.str("cmd")?.trim().orEmpty()
        StalkerChannel(
            id = id,
            name = o.str("name").orEmpty().trim(),
            number = o.str("number")?.takeIf { it.isNotBlank() && it != "0" },
            cmd = cmd,
            logo = o.str("logo")?.trim()?.ifEmpty { null },
            genreId = o.str("tv_genre_id")?.ifEmpty { null },
            xmltvId = o.str("xmltv_id")?.trim()?.ifEmpty { null },
            archive = o.str("tv_archive")?.let { it != "0" && it.isNotEmpty() } ?: false,
            archiveHours = o.str("tv_archive_duration")?.toDoubleOrNull()?.toInt() ?: 0,
        )
    }

    fun createLink(text: String): String {
        val cmd = (js(text) as? JsonObject)?.str("cmd") ?: throw IOException("Portal returned no stream link")
        return stripPrefix(cmd)
    }

    /** Portals prefix links with the player to use: "ffmpeg http://..." or "ffrt http://...". */
    fun stripPrefix(cmd: String): String {
        val t = cmd.trim()
        val first = t.substringBefore(' ')
        return if (' ' in t && !first.contains("://")) t.substringAfter(' ').trim() else t
    }

    fun shortEpg(text: String): List<StalkerEpgEntry> = list(js(text)).mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val start = o.str("start_timestamp")?.toLongOrNull() ?: return@mapNotNull null
        val end = o.str("stop_timestamp")?.toLongOrNull() ?: return@mapNotNull null
        if (end <= start) return@mapNotNull null
        val title = o.str("name")?.trim()?.ifEmpty { null } ?: return@mapNotNull null
        StalkerEpgEntry(title, o.str("descr")?.trim()?.ifEmpty { null }, Instant.ofEpochSecond(start), Instant.ofEpochSecond(end))
    }

    /** Lists arrive bare, or as {"total_items":..,"data":[..]}, or keyed by id. */
    private fun list(e: JsonElement): List<JsonElement> = when (e) {
        is JsonArray -> e
        is JsonObject -> (e["data"] as? JsonArray) ?: e.values.toList()
        else -> emptyList()
    }

    private fun JsonObject.str(key: String): String? = this[key]?.prim()
    private fun JsonElement.prim(): String? = if (this is JsonPrimitive && this !is JsonNull) contentOrNull else null
}

class StalkerClient(private val account: StalkerAccount, private val http: HeaderHttpFetcher) {
    private var token: String? = null

    private fun enc(v: String) = URLEncoder.encode(v, "UTF-8")

    private fun headers(): Map<String, String> = buildMap {
        put("Cookie", "mac=${account.mac}; stb_lang=en; timezone=UTC")
        put("User-Agent", USER_AGENT)
        put("X-User-Agent", X_USER_AGENT)
        put("Accept", "*/*")
        token?.let { put("Authorization", "Bearer $it") }
    }

    private fun url(type: String, action: String, vararg extra: Pair<String, String>) = buildString {
        append(account.endpoint).append("?type=").append(type).append("&action=").append(action)
        extra.forEach { (k, v) -> append('&').append(k).append('=').append(enc(v)) }
        append("&JsHttpRequest=1-xml")
    }

    private fun get(url: String): String = http.open(url, headers()).use { it.readBytes().toString(Charsets.UTF_8) }

    /** Fetches a token. Other calls handshake on demand if this has not run. */
    fun handshake(): Boolean {
        token = null
        token = StalkerJson.token(get(url("stb", "handshake", "token" to "")))
        return true
    }

    private fun authed(url: String): String {
        if (token == null) handshake()
        return get(url)
    }

    fun getProfile(): StalkerProfile = StalkerJson.profile(
        authed(url("stb", "get_profile", "hd" to "1", "stb_type" to "MAG250", "sn" to (account.deviceId ?: ""), "device_id" to (account.deviceId ?: ""))),
    )

    fun genres(): List<StalkerGenre> = StalkerJson.genres(authed(url("itv", "get_genres")))
    fun channels(): List<StalkerChannel> = StalkerJson.channels(authed(url("itv", "get_all_channels")))

    /** Resolves a channel's [cmd] into a playable URL. Links are short-lived, so call this at play time. */
    fun createLink(cmd: String): String = StalkerJson.createLink(authed(url("itv", "create_link", "cmd" to cmd)))

    fun shortEpg(channelId: String): List<StalkerEpgEntry> =
        StalkerJson.shortEpg(authed(url("itv", "get_short_epg", "ch_id" to channelId)))

    companion object {
        const val USER_AGENT = "Mozilla/5.0 (QtEmbedded; U; Linux; C) AppleWebKit/533.3 (KHTML, like Gecko) MAG200 stbapp ver: 2 rev: 250 Safari/533.3"
        const val X_USER_AGENT = "Model: MAG250; Link: WiFi"
    }
}

object StalkerMapper {
    fun toChannels(sourceId: String, channels: List<StalkerChannel>, genres: List<StalkerGenre>): List<Channel> {
        val names = genres.associate { it.id to it.title }
        return channels.map { c ->
            val days = if (c.archive && c.archiveHours > 0) (c.archiveHours + 23) / 24 else 0
            Channel(
                id = ChannelId("$sourceId:${c.id}"),
                name = c.name,
                displayNumber = c.number,
                groups = listOfNotNull(c.genreId?.let { names[it] }?.takeIf { it.isNotBlank() }),
                logoUrl = c.logo,
                epgChannelId = c.xmltvId,
                catchup = days.takeIf { it > 0 }?.let(::CatchupCapability),
            )
        }
    }
}
