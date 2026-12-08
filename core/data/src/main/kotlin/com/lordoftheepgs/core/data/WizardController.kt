package com.lordoftheepgs.core.data

import com.lordoftheepgs.core.ingest.ChangeReport
import com.lordoftheepgs.core.ingest.GuideHelper
import com.lordoftheepgs.core.ingest.GuideHelperConfig
import com.lordoftheepgs.core.ingest.HelperCandidate
import com.lordoftheepgs.core.ingest.HelperResult
import com.lordoftheepgs.core.ingest.HelperSuggestion
import com.lordoftheepgs.core.ingest.HttpUrlPostFetcher
import com.lordoftheepgs.core.ingest.PostFetcher
import com.lordoftheepgs.core.ingest.RuleCodec
import com.lordoftheepgs.core.ingest.RuleEngine
import com.lordoftheepgs.core.ingest.Wizard
import com.lordoftheepgs.core.ingest.WizardDiff
import com.lordoftheepgs.core.ingest.WizardProposals
import com.lordoftheepgs.core.ingest.WizardSaveCodec
import com.lordoftheepgs.core.ingest.WizardSaved
import com.lordoftheepgs.core.ingest.WizardSession
import com.lordoftheepgs.core.ingest.XmltvChannel
import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ChannelId
import com.lordoftheepgs.core.model.CatchupCapability
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.time.Instant

/** What [WizardController.finish] saved. Carries no URLs or keys. */
data class WizardFinishResult(
    val rulesAdded: Int,
    val overridesSet: Int,
    /** What the saved rules changed in the lineup, by wizard step. */
    val report: ChangeReport,
    /** Null when nothing was saved, so no refresh ran. */
    val sync: SyncSummary?,
)

/** What [WizardController.undoLastWizard] took back. */
data class WizardUndoResult(val rulesRemoved: Int, val overridesReverted: Int, val sync: SyncSummary?)

/**
 * Runs the EPG Wizard against the stored lineup: builds the proposals, holds the session for the screen,
 * and on finish writes the accepted rules and guide ids, then refreshes so they take effect.
 */
class WizardController(
    private val db: GuideDatabase,
    private val syncRunner: SyncRunner,
    private val postFetcher: PostFetcher = HttpUrlPostFetcher(),
    private val now: () -> Instant = Instant::now,
) {
    private val _session = MutableStateFlow<WizardSession?>(null)
    val session: StateFlow<WizardSession?> = _session.asStateFlow()

    private var scopeSourceId: String? = null
    private var channels: List<Channel> = emptyList()

    /**
     * Builds a session for one source or all. [helperKey] is only used for this call and never stored.
     * Helper trouble never stops the wizard.
     */
    suspend fun start(
        sourceId: String?,
        useHelper: Boolean,
        helperKey: String?,
        keepRegions: List<String> = emptyList(),
        contentFilter: Boolean = false,
    ): WizardSession {
        val all = db.channels().all().filter { it.hiddenReason == null }
        val scoped = if (sourceId == null) all else all.filter { it.sourceId == sourceId }
        val groups = db.channels().observeGroups().first().groupBy({ it.channelId }, { it }).mapValues { (_, g) -> g.sortedBy { it.position }.map { it.groupName } }
        val model = scoped.map { c ->
            Channel(
                id = ChannelId(c.id), name = c.name, displayNumber = c.number, groups = groups[c.id].orEmpty(),
                logoUrl = c.logoUrl, epgChannelId = c.epgChannelId, catchup = c.catchupDays?.takeIf { it > 0 }?.let(::CatchupCapability),
            )
        }
        val coverage = db.airings().observeCoverage().first()
        val withGuide = coverage.map { ChannelId(it.channelId) }.toSet()
        val coverageEnd = coverage.associate { ChannelId(it.channelId) to Instant.ofEpochSecond(it.coveredUntilEpochSec) }

        // Guide channels are not kept as a catalogue; the ids the lineups already carry stand in for it.
        val guide = all.filter { !it.epgChannelId.isNullOrBlank() }
            .groupBy { it.epgChannelId!! }
            .map { (id, list) -> XmltvChannel(id, list.map { it.name }.distinct(), null) }

        val helper = if (useHelper) helperSuggestions(model, guide, helperKey) else emptyMap()
        val built = WizardProposals.build(
            channels = model, keepRegions = keepRegions, guide = guide, withGuide = withGuide,
            coverageEnd = coverageEnd, now = now(), contentFilter = contentFilter, helperSuggestions = helper,
        )
        scopeSourceId = sourceId
        channels = model
        _session.value = built
        return built
    }

    fun answer(rowId: String, accepted: Boolean) = _session.update { it?.answer(rowId, accepted) }
    fun skip() = _session.update { it?.skip() }
    fun back() = _session.update { it?.back() }
    fun undo() = _session.update { it?.undo() }

    /** Drops the session without saving anything. */
    fun cancel() { _session.value = null }

    suspend fun finish(): WizardFinishResult {
        val s = _session.value ?: return WizardFinishResult(0, 0, ChangeReport(emptyMap()), null)
        val wizardRules = s.acceptedRules()
        val viewer = db.viewer()

        val existing = viewer.rules(scopeSourceId.orEmpty())
        val existingRules = existing.mapNotNull { RuleCodec.decode(it.json) }
        val fresh = WizardDiff.newRules(wizardRules.map { it.rule }, existing.map { it.json })
        val overrides = WizardDiff.overrideChanges(s.acceptedOverrides(), viewer.epgOverrides().associate { it.channelId to it.epgChannelId })

        val report = ChangeReport.build(
            RuleEngine.apply(channels, existingRules),
            RuleEngine.apply(channels, existingRules + wizardRules.map { it.rule }),
            wizardRules,
        )
        if (fresh.isEmpty() && overrides.isEmpty()) return WizardFinishResult(0, 0, report, null)

        var position = (existing.maxOfOrNull { it.position } ?: -1) + 1
        val ids = fresh.map { json -> viewer.addRule(RuleEntity(sourceId = scopeSourceId, position = position++, json = json)) }
        overrides.forEach { viewer.putEpgOverride(EpgOverrideEntity(it.channelId, it.epgChannelId)) }
        viewer.put(ViewerStateEntity(SAVED_KEY, WizardSaveCodec.encode(WizardSaved(ids, overrides))))

        return WizardFinishResult(ids.size, overrides.size, report, syncRunner.syncAll())
    }

    /** True when a finished run can still be taken back. */
    suspend fun canUndoLastWizard(): Boolean = WizardSaveCodec.decode(db.viewer().get(SAVED_KEY))?.isEmpty == false

    suspend fun undoLastWizard(): WizardUndoResult {
        val viewer = db.viewer()
        val saved = WizardSaveCodec.decode(viewer.get(SAVED_KEY))?.takeUnless { it.isEmpty } ?: return WizardUndoResult(0, 0, null)
        saved.ruleIds.forEach { viewer.deleteRule(it) }
        val undo = WizardDiff.undoOverrides(saved.overrides, viewer.epgOverrides().associate { it.channelId to it.epgChannelId })
        undo.restore.forEach { (id, epg) -> viewer.putEpgOverride(EpgOverrideEntity(id, epg)) }
        deleteOverrides(undo.delete)
        viewer.put(ViewerStateEntity(SAVED_KEY, ""))
        return WizardUndoResult(saved.ruleIds.size, undo.restore.size + undo.delete.size, syncRunner.syncAll())
    }

    private suspend fun deleteOverrides(ids: List<String>) {
        if (ids.isEmpty()) return
        withContext(Dispatchers.IO) {
            val sql = db.openHelper.writableDatabase
            ids.forEach { sql.execSQL("DELETE FROM epg_overrides WHERE channelId = ?", arrayOf<Any>(it)) }
        }
    }

    /** Asks the helper about channels whose match is not clear. Any failure just means fewer suggestions. */
    private suspend fun helperSuggestions(model: List<Channel>, guide: List<XmltvChannel>, key: String?): Map<ChannelId, List<HelperSuggestion>> = try {
        val registry = db.viewer().get(REGISTRY_KEY)
        val config = if (registry.isNullOrBlank()) GuideHelperConfig(apiKey = key?.trim()?.takeIf { it.isNotEmpty() })
        else GuideHelperConfig.fromRegistry(registry, key)
        val helper = GuideHelper(config, postFetcher)
        val review = Wizard.matching(model, guide)
        withContext(Dispatchers.IO) {
            val out = mutableMapOf<ChannelId, List<HelperSuggestion>>()
            for (item in review.items.filter { it.recommended == null }.take(MAX_HELPER_CHANNELS)) {
                val r = helper.matchChannel(item.channelName, item.candidates.map { HelperCandidate(it.xmltvId, it.xmltvName) })
                if (r is HelperResult.Suggested && r.suggestions.isNotEmpty()) out[item.channelId] = r.suggestions
            }
            out
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        emptyMap()
    }

    private companion object {
        const val SAVED_KEY = "wizard_last_saved"
        const val REGISTRY_KEY = "source_registry"
        const val MAX_HELPER_CHANNELS = 20
    }
}
