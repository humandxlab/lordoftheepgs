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
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL

/**
 * Where the optional helper lives. The user's key, if any, never appears in [toString].
 * Loaded from a source registry: `{"helper":{"endpoint":"https://...","model":"..."}}`.
 */
class GuideHelperConfig(
    val endpoint: String = DEFAULT_ENDPOINT,
    val apiKey: String? = null,
    val model: String? = null,
) {
    override fun toString(): String = "GuideHelperConfig(endpoint=$endpoint, model=$model, key=${if (apiKey.isNullOrBlank()) "none" else "***"})"

    companion object {
        const val DEFAULT_ENDPOINT = "https://text.pollinations.ai/openai"
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        /** Unreadable or incomplete registry text falls back to the default endpoint. */
        fun fromRegistry(registry: String, apiKey: String? = null): GuideHelperConfig {
            val helper = try {
                (json.parseToJsonElement(registry) as? JsonObject)?.get("helper") as? JsonObject
            } catch (e: Exception) {
                null
            }
            val endpoint = (helper?.get("endpoint") as? JsonPrimitive)?.contentOrNull?.trim()
                ?.takeIf { it.startsWith("https://") || it.startsWith("http://") } ?: DEFAULT_ENDPOINT
            val model = (helper?.get("model") as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
            return GuideHelperConfig(endpoint, apiKey?.trim()?.takeIf { it.isNotEmpty() }, model)
        }
    }
}

/** A POST that is about to be sent. Headers can carry a key, so they are not part of [toString]. */
class HelperRequest(val url: String, val headers: Map<String, String>, val body: String, val timeoutMs: Int) {
    override fun toString(): String = "HelperRequest(${body.length} bytes)"
}

data class HelperResponse(val status: Int, val body: String)

/** The network seam for the helper. Throws on timeouts and connection errors. */
fun interface PostFetcher {
    fun post(request: HelperRequest): HelperResponse
}

/** Production fetcher. */
class HttpUrlPostFetcher : PostFetcher {
    override fun post(request: HelperRequest): HelperResponse {
        val conn = URL(request.url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = request.timeoutMs
            conn.readTimeout = request.timeoutMs
            conn.doOutput = true
            request.headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            conn.outputStream.use { it.write(request.body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            return HelperResponse(code, text)
        } finally {
            conn.disconnect()
        }
    }
}

/** An option the helper may choose from. Only ids supplied by the caller can ever come back. */
data class HelperCandidate(val id: String, val label: String)

enum class Confidence { Low, Medium, High }

/** Always shown to the user as "Suggested", never applied on its own. */
data class HelperSuggestion(val id: String, val confidence: Double) {
    val level: Confidence get() = when {
        confidence >= 0.8 -> Confidence.High
        confidence >= 0.5 -> Confidence.Medium
        else -> Confidence.Low
    }
    val label: String get() = "Suggested (${level.name.lowercase()} confidence, ${(confidence * 100).toInt()}%)"
}

sealed interface HelperResult {
    /** Validated suggestions, best first. May be empty when nothing usable came back. */
    data class Suggested(val suggestions: List<HelperSuggestion>) : HelperResult

    /** The helper could not be used; matching carries on without it. */
    data class Unavailable(val reason: String) : HelperResult
}

class GuideHelper(
    private val config: GuideHelperConfig,
    private val fetcher: PostFetcher,
    private val timeoutMs: Int = 8_000,
    private val maxSuggestions: Int = 3,
) {
    /** Which guide channel fits [channelName]? Only ids in [candidates] are accepted. */
    fun matchChannel(channelName: String, candidates: List<HelperCandidate>): HelperResult =
        ask(
            "Which candidate is the TV guide channel for the channel named \"${clean(channelName)}\"?",
            candidates,
        )

    /** Which existing group should these channels go in? Only groups in [groups] are accepted. */
    fun suggestGroup(channelNames: List<String>, groups: List<String>): HelperResult =
        ask(
            "Which group fits these channels: ${channelNames.take(20).joinToString("; ") { "\"${clean(it)}\"" }}?",
            groups.map { HelperCandidate(it, it) },
        )

    private fun clean(s: String) = s.replace('"', '\'').replace('\n', ' ').take(120)

    private fun ask(question: String, candidates: List<HelperCandidate>): HelperResult {
        if (candidates.isEmpty()) return HelperResult.Suggested(emptyList())
        val key = config.apiKey?.takeIf { it.isNotBlank() }
        if (key != null && !config.endpoint.startsWith("https://")) return HelperResult.Unavailable("Key is only sent over https")
        val headers = buildMap {
            put("Content-Type", "application/json")
            put("Accept", "application/json")
            if (key != null) put("Authorization", "Bearer $key")
        }
        val response = try {
            fetcher.post(HelperRequest(config.endpoint, headers, requestBody(question, candidates), timeoutMs))
        } catch (e: java.net.SocketTimeoutException) {
            return HelperResult.Unavailable("Timed out")
        } catch (e: Exception) {
            return HelperResult.Unavailable("Could not connect (${e.javaClass.simpleName})")
        }
        if (response.status != 200) return HelperResult.Unavailable("Helper answered ${response.status}")
        return parse(response.body, candidates.map { it.id }.toSet())
    }

    private fun requestBody(question: String, candidates: List<HelperCandidate>): String = buildJsonObject {
        config.model?.let { put("model", it) }
        put("temperature", 0)
        put("messages", buildJsonArray {
            add(buildJsonObject {
                put("role", "system")
                put(
                    "content",
                    "You help match TV channels to guide data. Answer with JSON only: " +
                        "{\"suggestions\":[{\"id\":\"<candidate id>\",\"confidence\":<0 to 1>}]}. " +
                        "Use only ids from the candidate list. Return an empty list if none fit.",
                )
            })
            add(buildJsonObject {
                put("role", "user")
                put(
                    "content",
                    question + "\nCandidates:\n" + candidates.joinToString("\n") { "- id=${it.id} | ${clean(it.label)}" },
                )
            })
        })
    }.toString()

    private fun parse(body: String, allowed: Set<String>): HelperResult {
        val parser = Json { ignoreUnknownKeys = true; isLenient = false }
        return try {
            val root = parser.parseToJsonElement(body) as? JsonObject ?: return bad()
            val content = (((root["choices"] as? JsonArray)?.firstOrNull() as? JsonObject)
                ?.get("message") as? JsonObject)?.get("content")?.let { it as? JsonPrimitive }?.contentOrNull ?: return bad()
            val start = content.indexOf('{')
            val end = content.lastIndexOf('}')
            if (start < 0 || end < start) return bad()
            val answer = parser.parseToJsonElement(content.substring(start, end + 1)) as? JsonObject ?: return bad()
            val list = answer["suggestions"] as? JsonArray ?: return bad()
            val seen = HashSet<String>()
            val out = list.mapNotNull { suggestion(it, allowed) }
                .filter { seen.add(it.id) }
                .sortedByDescending { it.confidence }
                .take(maxSuggestions)
            HelperResult.Suggested(out)
        } catch (e: Exception) {
            bad()
        }
    }

    private fun bad() = HelperResult.Unavailable("Unreadable answer")

    private fun suggestion(e: JsonElement, allowed: Set<String>): HelperSuggestion? {
        val o = e as? JsonObject ?: return null
        val id = (o["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
        if (id !in allowed) return null
        val conf = ((o["confidence"] as? JsonPrimitive)?.doubleOrNull ?: 0.0).coerceIn(0.0, 1.0)
        return HelperSuggestion(id, conf)
    }
}
