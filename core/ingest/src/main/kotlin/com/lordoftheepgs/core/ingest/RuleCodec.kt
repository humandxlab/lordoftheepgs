package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.ChannelId
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** JSON form of one saved [Rule], as stored in the rules table and in backups. */
object RuleCodec {
    const val VERSION = 1

    fun encode(rule: Rule): String = toJson(rule).toString()

    /** Returns null for malformed JSON, unknown rule or selector types, or missing fields. */
    fun decode(json: String): Rule? = try {
        (Json.parseToJsonElement(json) as? JsonObject)?.let(::ruleFrom)
    } catch (e: Exception) {
        null
    }

    internal fun toJson(rule: Rule): JsonObject = buildJsonObject {
        put("v", VERSION)
        when (rule) {
            is Rule.Rename -> { put("type", "rename"); put("selector", selector(rule.selector)); put("name", rule.name) }
            is Rule.CleanNames -> { put("type", "clean_names"); put("stripPrefixes", rule.stripPrefixes); put("stripQualityTags", rule.stripQualityTags)
                if (rule.prefixes.isNotEmpty()) put("prefixes", strings(rule.prefixes))
                if (rule.suffixes.isNotEmpty()) put("suffixes", strings(rule.suffixes))
            }
            is Rule.MoveToGroup -> { put("type", "move_to_group"); put("selector", selector(rule.selector)); put("group", rule.group) }
            is Rule.CrossList -> { put("type", "cross_list"); put("selector", selector(rule.selector)); put("group", rule.group) }
            is Rule.RenameGroup -> { put("type", "rename_group"); put("from", rule.from); put("to", rule.to) }
            is Rule.Hide -> { put("type", "hide"); put("selector", selector(rule.selector)); put("reason", rule.reason) }
            is Rule.ContentFilter -> { put("type", "content_filter"); put("keywords", strings(rule.keywords)); put("reason", rule.reason) }
            is Rule.GroupOrder -> { put("type", "group_order"); put("groups", strings(rule.groups)) }
            is Rule.ChannelOrder -> { put("type", "channel_order"); put("ids", strings(rule.ids.map { it.value })) }
        }
    }

    internal fun ruleFrom(o: JsonObject): Rule? {
        return when (o.str("type")) {
            "rename" -> Rule.Rename(selectorFrom(o.obj("selector")) ?: return null, o.str("name") ?: return null)
            "clean_names" -> Rule.CleanNames(o.bool("stripPrefixes") ?: true, o.bool("stripQualityTags") ?: true, o.strings("prefixes").orEmpty(), o.strings("suffixes").orEmpty())
            "move_to_group" -> Rule.MoveToGroup(selectorFrom(o.obj("selector")) ?: return null, o.str("group") ?: return null)
            "cross_list" -> Rule.CrossList(selectorFrom(o.obj("selector")) ?: return null, o.str("group") ?: return null)
            "rename_group" -> Rule.RenameGroup(o.str("from") ?: return null, o.str("to") ?: return null)
            "hide" -> Rule.Hide(selectorFrom(o.obj("selector")) ?: return null, o.str("reason") ?: return null)
            "content_filter" -> Rule.ContentFilter(o.strings("keywords") ?: return null, o.str("reason") ?: return null)
            "group_order" -> Rule.GroupOrder(o.strings("groups") ?: return null)
            "channel_order" -> try {
                Rule.ChannelOrder((o.strings("ids") ?: return null).map(::ChannelId))
            } catch (e: IllegalArgumentException) {
                null
            }
            else -> null
        }
    }

    private fun selector(s: Selector): JsonObject = buildJsonObject {
        when (s) {
            is Selector.Id -> { put("type", "id"); put("id", s.id.value) }
            is Selector.AnyOf -> { put("type", "ids"); put("ids", strings(s.ids.map { it.value })) }
            is Selector.InGroup -> { put("type", "in_group"); put("group", s.group) }
            is Selector.NameMatches -> { put("type", "name_matches"); put("pattern", s.pattern) }
            is Selector.GroupMatches -> { put("type", "group_matches"); put("pattern", s.pattern) }
        }
    }

    private fun selectorFrom(o: JsonObject?): Selector? {
        if (o == null) return null
        return try {
            when (o.str("type")) {
                "id" -> Selector.Id(ChannelId(o.str("id") ?: return null))
                "ids" -> Selector.AnyOf((o.strings("ids") ?: return null).map(::ChannelId).toSet())
                "in_group" -> Selector.InGroup(o.str("group") ?: return null)
                "name_matches" -> Selector.NameMatches(o.str("pattern") ?: return null)
                "group_matches" -> Selector.GroupMatches(o.str("pattern") ?: return null)
                else -> null
            }
        } catch (e: IllegalArgumentException) {
            null // bad channel id or invalid regex
        }
    }

    private fun strings(l: List<String>): JsonArray = buildJsonArray { l.forEach { add(JsonPrimitive(it)) } }
}

internal fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
internal fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull
internal fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
internal fun JsonObject.strings(key: String): List<String>? {
    val a = this[key] as? JsonArray ?: return null
    return a.map { e: JsonElement -> (e as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null }
}
