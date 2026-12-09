package com.lordoftheepgs.core.data

import com.lordoftheepgs.core.ingest.RuleCodec
import com.lordoftheepgs.core.ingest.RulesImport
import com.lordoftheepgs.core.ingest.WizardDiff
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Cleanup rules saved from outside the wizard, such as the web tool's rules file. */
class RulesRepository(private val db: GuideDatabase) {
    /**
     * Validates a rules file ([RulesImport]) and appends the rules it holds to [sourceId]'s rules, or to the
     * rules for every source when null. Rules already saved are skipped. Returns how many were added;
     * the next sync applies them. Throws [IllegalArgumentException] when the file holds no usable rules.
     */
    suspend fun importRules(json: String, sourceId: String?): Int = withContext(Dispatchers.IO) {
        val rules = RulesImport.parse(json)
        require(rules.isNotEmpty()) { "This isn't a rules file from the EPG tool." }
        if (sourceId != null) require(db.sources().get(sourceId) != null) { "Unknown source" }
        val viewer = db.viewer()
        val existing = viewer.rules(sourceId.orEmpty())
        val fresh = WizardDiff.newRules(rules, existing.map { it.json })
        var position = (existing.maxOfOrNull { it.position } ?: -1) + 1
        fresh.forEach { encoded ->
            // Stored form is always what RuleCodec writes, so the sync can read it back.
            check(RuleCodec.decode(encoded) != null)
            viewer.addRule(RuleEntity(sourceId = sourceId, position = position++, json = encoded))
        }
        fresh.size
    }
}
