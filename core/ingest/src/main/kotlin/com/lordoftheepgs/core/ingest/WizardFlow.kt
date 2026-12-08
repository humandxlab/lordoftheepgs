package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ChannelId
import java.time.Instant

/** Why a match row is shown. */
enum class EvidenceKind { SharedId, NormalisedName, SimilarName, Suggested }

enum class Decision { Pending, Accepted, Rejected }

/**
 * One proposed change, shown as a row the user accepts or rejects. Nothing is applied until accepted.
 * Rows sharing an [exclusiveKey] are alternatives: accepting one rejects the others.
 */
data class Proposal(
    val id: String,
    val step: WizardStep,
    val title: String,
    val detail: String,
    val rules: List<WizardRule> = emptyList(),
    /** Guide id overrides, for matching rows. */
    val overrides: Map<ChannelId, String> = emptyMap(),
    val evidence: EvidenceKind? = null,
    val evidenceText: String? = null,
    val confidence: Double? = null,
    val exclusiveKey: String? = null,
    /** False for information-only rows (gaps, already-joined summary). */
    val actionable: Boolean = true,
)

/** Pure wizard state: six steps, one at a time, with back and undo. Every method returns a new session. */
data class WizardSession(
    val proposals: List<Proposal>,
    val decisions: Map<String, Decision> = emptyMap(),
    val stepIndex: Int = 0,
    val finished: Boolean = false,
    private val history: List<Snapshot> = emptyList(),
) {
    data class Snapshot(val decisions: Map<String, Decision>, val stepIndex: Int, val finished: Boolean)

    val steps: List<WizardStep> get() = WizardStep.values().toList()
    val stepCount: Int get() = steps.size
    val step: WizardStep get() = steps[stepIndex]
    val canUndo: Boolean get() = history.isNotEmpty()
    val canGoBack: Boolean get() = finished || stepIndex > 0

    fun proposalsFor(s: WizardStep): List<Proposal> = proposals.filter { it.step == s }
    fun decisionOf(p: Proposal): Decision = decisions[p.id] ?: Decision.Pending
    fun pendingInStep(): Int = proposalsFor(step).count { it.actionable && decisionOf(it) == Decision.Pending }

    private fun pushed(newDecisions: Map<String, Decision> = decisions, index: Int = stepIndex, done: Boolean = finished) =
        copy(decisions = newDecisions, stepIndex = index, finished = done, history = history + Snapshot(decisions, stepIndex, finished))

    fun answer(proposalId: String, accept: Boolean): WizardSession {
        val p = proposals.firstOrNull { it.id == proposalId && it.actionable } ?: return this
        if (finished || p.step != step) return this
        val next = decisions.toMutableMap()
        next[p.id] = if (accept) Decision.Accepted else Decision.Rejected
        if (accept && p.exclusiveKey != null) {
            proposals.filter { it.exclusiveKey == p.exclusiveKey && it.id != p.id }.forEach { next[it.id] = Decision.Rejected }
        }
        return pushed(next)
    }

    /** Leaves unanswered rows of this step unchanged (not applied) and moves on; after the last step shows the summary. */
    fun skip(): WizardSession {
        if (finished) return this
        val rejected = decisions.toMutableMap()
        proposalsFor(step).filter { it.actionable && it.id !in rejected }.forEach { rejected[it.id] = Decision.Rejected }
        return if (stepIndex == stepCount - 1) pushed(rejected, stepIndex, true) else pushed(rejected, stepIndex + 1)
    }

    fun back(): WizardSession = when {
        finished -> copy(finished = false)
        stepIndex > 0 -> copy(stepIndex = stepIndex - 1)
        else -> this
    }

    fun undo(): WizardSession {
        val last = history.lastOrNull() ?: return this
        return copy(decisions = last.decisions, stepIndex = last.stepIndex, finished = last.finished, history = history.dropLast(1))
    }

    fun acceptedProposals(): List<Proposal> = proposals.filter { decisionOf(it) == Decision.Accepted }
    fun acceptedRules(): List<WizardRule> = acceptedProposals().flatMap { it.rules }
    fun acceptedOverrides(): Map<ChannelId, String> = acceptedProposals().fold(emptyMap()) { acc, p -> acc + p.overrides }
}

object WizardProposals {
    /** Maps the six steps of [Wizard] to rows. [helperSuggestions] are validated helper picks per channel, shown as "Suggested". */
    fun build(
        channels: List<Channel>,
        keepRegions: List<String>,
        guide: List<XmltvChannel>,
        withGuide: Set<ChannelId>,
        coverageEnd: Map<ChannelId, Instant>,
        now: Instant,
        contentFilter: Boolean,
        helperSuggestions: Map<ChannelId, List<HelperSuggestion>> = emptyMap(),
    ): WizardSession {
        val out = mutableListOf<Proposal>()
        val byId = channels.associateBy { it.id }

        // 1. Lineup: one row per hidden region, plus the group order.
        val lineup = Wizard.lineup(channels, keepRegions)
        lineup.hidden.groupBy { it.region }.forEach { (region, hidden) ->
            val ids = hidden.map { it.channelId }.toSet()
            val rules = lineup.rules.filter { (it.rule as? Rule.Hide)?.selector.let { s -> s is Selector.Id && s.id in ids } }
            out += Proposal("lineup:hide:$region", WizardStep.LINEUP, "Hide ${hidden.size} channel(s) from $region",
                "Sports channels stay. Hidden channels can be restored.", rules)
        }
        lineup.rules.filter { it.rule is Rule.GroupOrder }.takeIf { it.isNotEmpty() }?.let {
            out += Proposal("lineup:order", WizardStep.LINEUP, "Put ${lineup.keep.joinToString(", ")} groups first", "Reorders groups only.", it)
        }

        // 2. Groups
        Wizard.groups(channels).crossLists.forEach {
            out += Proposal("groups:${it.group}", WizardStep.GROUPS, "List ${it.channels.size} channel(s) in ${it.group} too", it.reason, it.rules)
        }

        // 3. Names and logos
        val names = Wizard.names(channels, withGuide)
        if (names.cleanRules.isNotEmpty()) {
            val e = names.previews.first()
            out += Proposal("names:clean", WizardStep.NAMES, "Clean ${names.previews.size} channel name(s)",
                "For example '${e.before}' becomes '${e.after}'. Originals are kept.", names.cleanRules)
        }
        names.duplicates.forEachIndexed { i, d ->
            out += Proposal("names:dup:$i", WizardStep.NAMES, "Hide ${d.hide.size} duplicate(s) of ${d.cleanName}", d.reason, d.rules)
        }

        // 4. Matching
        val review = Wizard.matching(channels, guide)
        if (review.alreadyJoined.isNotEmpty()) {
            out += Proposal("match:shared", WizardStep.MATCHING, "${review.alreadyJoined.size} channel(s) already share a guide id",
                "Nothing to do here.", evidence = EvidenceKind.SharedId, evidenceText = "Playlist id equals guide id", actionable = false)
        }
        for (item in review.items) {
            val key = "match:${item.channelId}"
            item.candidates.forEach { c ->
                out += Proposal("$key:${c.xmltvId}", WizardStep.MATCHING, "${item.channelName} → ${c.xmltvName}", item.reason,
                    overrides = mapOf(item.channelId to c.xmltvId),
                    evidence = if (c.evidence == MatchEvidence.SameName) EvidenceKind.NormalisedName else EvidenceKind.SimilarName,
                    evidenceText = c.evidenceText, exclusiveKey = key)
            }
            val allowed = item.candidates.associateBy { it.xmltvId }
            helperSuggestions[item.channelId].orEmpty().filter { it.id in allowed }.forEach { s ->
                val c = allowed.getValue(s.id)
                out += Proposal("$key:${c.xmltvId}:suggested", WizardStep.MATCHING, "${item.channelName} → ${c.xmltvName}",
                    "Check this before accepting.", overrides = mapOf(item.channelId to c.xmltvId),
                    evidence = EvidenceKind.Suggested, evidenceText = s.label, confidence = s.confidence, exclusiveKey = key)
            }
        }

        // 5. Gaps (information only)
        val guideIds = guide.map { it.id }.toSet()
        Wizard.gaps(channels, guideIds, coverageEnd, now).forEach { g ->
            out += Proposal("gap:${g.channelId}", WizardStep.GAPS, byId[g.channelId]?.name ?: g.channelId.value, g.explanation, actionable = false)
        }

        // 6. Content filter
        val cf = Wizard.contentFilter(channels, contentFilter)
        if (cf.exclusions.isNotEmpty()) {
            out += Proposal("filter:hide", WizardStep.CONTENT_FILTER, "Hide ${cf.exclusions.size} explicit channel(s)",
                "Each can be restored on its own.", cf.rules)
            cf.ongoingRule?.let {
                out += Proposal("filter:ongoing", WizardStep.CONTENT_FILTER, "Keep filtering new channels", "Also catches channels added later; cannot be restored per channel.", listOf(it))
            }
        }
        return WizardSession(out)
    }
}
