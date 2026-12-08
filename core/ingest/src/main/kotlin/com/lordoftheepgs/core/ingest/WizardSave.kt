package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.ChannelId
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** One guide id the wizard set, with what was there before so it can be put back. */
data class SavedOverride(val channelId: String, val epgChannelId: String, val previous: String?)

/** What one finished wizard run wrote: enough to take exactly that back. */
data class WizardSaved(val ruleIds: List<Long>, val overrides: List<SavedOverride>) {
    val isEmpty: Boolean get() = ruleIds.isEmpty() && overrides.isEmpty()
}

object WizardSaveCodec {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun encode(saved: WizardSaved): String = buildJsonObject {
        put("rules", buildJsonArray { saved.ruleIds.forEach { add(JsonPrimitive(it)) } })
        put("overrides", buildJsonArray {
            saved.overrides.forEach {
                add(buildJsonObject {
                    put("channel", it.channelId)
                    put("epg", it.epgChannelId)
                    it.previous?.let { p -> put("previous", p) }
                })
            }
        })
    }.toString()

    /** Null for empty or unreadable text. */
    fun decode(text: String?): WizardSaved? {
        if (text.isNullOrBlank()) return null
        return try {
            val o = json.parseToJsonElement(text) as? JsonObject ?: return null
            val ids = (o["rules"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.longOrNull }
            val overrides = (o["overrides"] as? JsonArray).orEmpty().mapNotNull { e ->
                val x = e as? JsonObject ?: return@mapNotNull null
                val channel = (x["channel"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return@mapNotNull null
                val epg = (x["epg"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return@mapNotNull null
                val prev = (x["previous"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                SavedOverride(channel, epg, prev)
            }
            WizardSaved(ids, overrides)
        } catch (e: Exception) {
            null
        }
    }
}

/** What undoing a saved run has to do to the overrides table. */
data class OverrideUndo(val restore: Map<String, String>, val delete: List<String>)

/** Pure planning for saving and undoing a wizard run. */
object WizardDiff {
    /** Encoded rules not already stored, in order and without repeats. Saving twice adds nothing. */
    fun newRules(accepted: List<Rule>, existingJson: Collection<String>): List<String> {
        val seen = existingJson.toMutableSet()
        return accepted.map { RuleCodec.encode(it) }.filter { seen.add(it) }
    }

    /** Overrides that would change something, remembering the value they replace. */
    fun overrideChanges(accepted: Map<ChannelId, String>, existing: Map<String, String>): List<SavedOverride> =
        accepted.mapNotNull { (id, epg) ->
            val prev = existing[id.value]
            if (prev == epg) null else SavedOverride(id.value, epg, prev)
        }

    /**
     * Puts previous values back. An override the user changed since (its current value is no longer the
     * one the wizard wrote) is left alone.
     */
    fun undoOverrides(saved: List<SavedOverride>, current: Map<String, String>): OverrideUndo {
        val restore = linkedMapOf<String, String>()
        val delete = mutableListOf<String>()
        for (s in saved) {
            if (current[s.channelId] != s.epgChannelId) continue
            if (s.previous == null) delete += s.channelId else restore[s.channelId] = s.previous
        }
        return OverrideUndo(restore, delete)
    }
}
