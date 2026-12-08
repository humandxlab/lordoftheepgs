package com.lordoftheepgs.core.ingest

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

data class BackupSource(
    val id: String,
    val kind: String,
    val name: String,
    val serverUrl: String,
    val username: String? = null,
    val epgUrls: List<String> = emptyList(),
    /** Written to the file only when secrets are included. */
    val password: String? = null,
)

data class BackupRule(val rule: Rule, val sourceId: String? = null, val position: Int = 0)

data class Backup(
    val sources: List<BackupSource> = emptyList(),
    val rules: List<BackupRule> = emptyList(),
    /** Channel ids, in the user's order. */
    val favourites: List<String> = emptyList(),
    /** channelId to epgChannelId. */
    val epgOverrides: Map<String, String> = emptyMap(),
    val settings: Map<String, String> = emptyMap(),
)

object BackupCodec {
    const val FORMAT = "lotepg-backup"
    const val VERSION = 1
    const val PASSWORD_FIELD = "passwordPlaintext"

    fun encode(backup: Backup, includeSecrets: Boolean): String = buildJsonObject {
        put("format", FORMAT)
        put("version", VERSION)
        put("includesSecrets", includeSecrets)
        put("sources", buildJsonArray {
            for (s in backup.sources) add(buildJsonObject {
                put("id", s.id); put("kind", s.kind); put("name", s.name); put("serverUrl", s.serverUrl)
                s.username?.let { put("username", it) }
                put("epgUrls", buildJsonArray { s.epgUrls.forEach { add(JsonPrimitive(it)) } })
                if (includeSecrets) s.password?.let { put(PASSWORD_FIELD, it) }
            })
        })
        put("rules", buildJsonArray {
            for (r in backup.rules) add(buildJsonObject {
                put("rule", RuleCodec.toJson(r.rule))
                r.sourceId?.let { put("sourceId", it) }
                put("position", r.position)
            })
        })
        put("favourites", buildJsonArray { backup.favourites.forEach { add(JsonPrimitive(it)) } })
        put("epgOverrides", buildJsonObject { backup.epgOverrides.forEach { (k, v) -> put(k, v) } })
        put("settings", buildJsonObject { backup.settings.forEach { (k, v) -> put(k, v) } })
    }.toString()

    fun decode(text: String): Result<Backup> = try {
        Result.success(parse(text))
    } catch (e: BackupFormatException) {
        Result.failure(e)
    } catch (e: Exception) {
        Result.failure(BackupFormatException("This file is not a readable backup."))
    }

    private fun parse(text: String): Backup {
        val root = Json.parseToJsonElement(text) as? JsonObject ?: throw BackupFormatException("This file is not a backup.")
        if (root.str("format") != FORMAT) throw BackupFormatException("This file is not a $FORMAT file.")
        val version = (root["version"] as? JsonPrimitive)?.intOrNull ?: throw BackupFormatException("The backup has no version number.")
        if (version > VERSION) throw BackupFormatException("This backup was made by a newer version of the app (backup version $version, this app reads up to $VERSION). Update the app to restore it.")
        if (version < 1) throw BackupFormatException("Unsupported backup version $version.")

        fun arr(key: String): List<JsonElement> = (root[key] as? JsonArray)?.toList() ?: emptyList()
        fun missing(what: String): Nothing = throw BackupFormatException("The backup is damaged: $what is missing a required field.")

        val sources = arr("sources").map { e ->
            val o = e as? JsonObject ?: missing("a source")
            BackupSource(
                id = o.str("id") ?: missing("a source"),
                kind = o.str("kind") ?: missing("a source"),
                name = o.str("name") ?: missing("a source"),
                serverUrl = o.str("serverUrl") ?: missing("a source"),
                username = o.str("username"),
                epgUrls = o.strings("epgUrls") ?: emptyList(),
                password = o.str(PASSWORD_FIELD),
            )
        }
        val rules = arr("rules").mapNotNull { e ->
            val o = e as? JsonObject ?: missing("a rule")
            val rule = RuleCodec.ruleFrom(o.obj("rule") ?: missing("a rule")) ?: return@mapNotNull null // skip rules this app does not know
            BackupRule(rule, o.str("sourceId"), (o["position"] as? JsonPrimitive)?.intOrNull ?: 0)
        }
        val favourites = arr("favourites").map { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content ?: missing("the favourites list") }
        fun strMap(key: String): Map<String, String> =
            (root[key] as? JsonObject)?.mapValues { (_, v) -> (v as? JsonPrimitive)?.takeIf { it.isString }?.content ?: missing(key) } ?: emptyMap()
        return Backup(sources, rules, favourites, strMap("epgOverrides"), strMap("settings"))
    }
}

class BackupFormatException(message: String) : Exception(message)
