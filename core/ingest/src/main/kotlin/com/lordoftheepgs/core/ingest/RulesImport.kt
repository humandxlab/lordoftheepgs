package com.lordoftheepgs.core.ingest

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/**
 * Reads the rules file the web tool produces:
 * `{"format":"lordoftheepgs-rules","version":1,"rules":[<RuleCodec objects>]}`.
 */
object RulesImport {
    const val FORMAT = "lordoftheepgs-rules"
    const val MAX_RULES = 200

    /**
     * The valid rules, in file order. Returns an empty list for malformed JSON, another format or a newer
     * version. Rules with unknown types or bad fields are skipped; at most [MAX_RULES] are read.
     */
    fun parse(json: String): List<Rule> {
        val root = try {
            Json.parseToJsonElement(json) as? JsonObject
        } catch (e: Exception) {
            null
        } ?: return emptyList()
        if (root.str("format") != FORMAT) return emptyList()
        val version = (root["version"] as? JsonPrimitive)?.intOrNull ?: return emptyList()
        if (version != 1) return emptyList()
        val rules = root["rules"] as? JsonArray ?: return emptyList()
        return rules.asSequence()
            .mapNotNull { it as? JsonObject }
            .mapNotNull { RuleCodec.ruleFrom(it) }
            .take(MAX_RULES)
            .toList()
    }
}
