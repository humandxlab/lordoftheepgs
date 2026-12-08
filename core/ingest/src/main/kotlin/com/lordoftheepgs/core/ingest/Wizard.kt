package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ChannelId
import java.time.Duration
import java.time.Instant

/**
 * Pure logic behind the EPG Wizard. Each step looks at the lineup and returns suggestions with a reason,
 * plus the [Rule]s that accepting them produces. Nothing is applied here: originals are kept, hidden
 * channels stay recoverable, and every change can be explained and undone.
 */
enum class WizardStep { LINEUP, GROUPS, NAMES, MATCHING, GAPS, CONTENT_FILTER }

/** A rule tagged with the wizard step that added it, so a step can be undone on its own. */
data class WizardRule(val step: WizardStep, val rule: Rule)

object Wizard {

    // ---------------------------------------------------------------- 1. Lineup

    data class RegionSummary(val code: String, val channels: Int, val sportsChannels: Int)

    data class RegionScan(val regions: List<RegionSummary>, val unlabelled: Int)

    data class HiddenByRegion(val channelId: ChannelId, val region: String, val reason: String)

    data class LineupSuggestion(
        val keep: List<String>,
        val hidden: List<HiddenByRegion>,
        /** Channels from other regions that stay because they are sports. */
        val keptSports: List<ChannelId>,
        val reason: String,
        val rules: List<WizardRule>,
    )

    private val knownCodes = setOf(
        "US", "CA", "UK", "GB", "IE", "AU", "NZ", "FR", "DE", "ES", "IT", "PT", "NL", "BE", "CH", "AT", "SE", "NO", "DK",
        "FI", "PL", "CZ", "RO", "HU", "GR", "TR", "RU", "UA", "IN", "PK", "BD", "AR", "BR", "MX", "CO", "CL", "AE", "SA",
        "EG", "IL", "JP", "KR", "CN", "PH", "EN", "LAT", "ARA", "ALB", "EX",
    )
    private val separated = Regex("""^\s*\|?\s*([A-Za-z]{2,3})\s*(?:[|:\-]|\s\|)""")
    private val bracketed = Regex("""^\s*\[([A-Za-z]{2,3})]""")
    private val sportsWords = Regex(
        """\b(?:sport\w*|nhl|nba|mlb|mls|nfl|f1|formula|soccer|football|hockey|basketball|baseball|golf|tennis|ufc|boxing|wrestling|racing|motorsport|cricket|rugby|espn|eurosport|bein|dazn|premier league|champions league|olympics?)\b""",
        RegexOption.IGNORE_CASE,
    )

    private fun regionOf(text: String): String? {
        val code = (bracketed.find(text) ?: separated.find(text))?.groupValues?.get(1)?.uppercase() ?: return null
        if (code !in knownCodes) return null
        return if (code == "GB") "UK" else code
    }

    /** Region of a channel: its name prefix first, then the first group that carries a prefix. */
    fun regionOf(c: Channel): String? = regionOf(c.name) ?: c.groups.firstNotNullOfOrNull { regionOf(it) }

    fun isSports(c: Channel): Boolean = sportsWords.containsMatchIn(c.name) || c.groups.any { sportsWords.containsMatchIn(it) }

    fun scanRegions(channels: List<Channel>): RegionScan {
        val byRegion = channels.groupBy { regionOf(it) }
        val regions = byRegion.filterKeys { it != null }.map { (code, list) ->
            RegionSummary(code!!, list.size, list.count(::isSports))
        }.sortedWith(compareByDescending<RegionSummary> { it.channels }.thenBy { it.code })
        return RegionScan(regions, byRegion[null]?.size ?: 0)
    }

    /**
     * Hide channels from regions the user did not choose, except sports. Channels with no detectable region
     * are never hidden. Chosen regions' groups are ordered first, in the order the user picked.
     */
    fun lineup(channels: List<Channel>, keepRegions: List<String>): LineupSuggestion {
        val keep = keepRegions.map { it.trim().uppercase().let { c -> if (c == "GB") "UK" else c } }.filter { it.isNotEmpty() }.distinct()
        if (keep.isEmpty()) return LineupSuggestion(keep, emptyList(), emptyList(), "No regions chosen, nothing changes.", emptyList())
        val label = keep.joinToString(", ")
        val hidden = mutableListOf<HiddenByRegion>()
        val keptSports = mutableListOf<ChannelId>()
        val rules = mutableListOf<WizardRule>()
        for (c in channels) {
            val region = regionOf(c) ?: continue
            if (region in keep) continue
            if (isSports(c)) { keptSports += c.id; continue }
            val reason = "Region $region is not in your chosen regions ($label)"
            hidden += HiddenByRegion(c.id, region, reason)
            rules += WizardRule(WizardStep.LINEUP, Rule.Hide(Selector.Id(c.id), reason))
        }
        val order = keep.flatMap { region -> channels.filter { regionOf(it) == region }.flatMap { it.groups } }.distinct()
        if (order.isNotEmpty()) rules += WizardRule(WizardStep.LINEUP, Rule.GroupOrder(order))
        val reason = "Keeping $label; ${hidden.size} channel(s) from other regions hidden, ${keptSports.size} sports channel(s) kept. " +
            "Hidden channels stay in your provider lineup and can be restored."
        return LineupSuggestion(keep, hidden, keptSports, reason, rules)
    }

    // ---------------------------------------------------------------- 2. Groups

    data class CrossListSuggestion(
        val group: String,
        val channels: List<ChannelId>,
        /** Per channel: the word that matched and where ("name" or "group"). */
        val evidence: Map<ChannelId, String>,
        val seasonal: Boolean,
        val reason: String,
        val rules: List<WizardRule>,
    )

    data class SmallGroupSuggestion(val group: String, val count: Int, val channels: List<ChannelId>, val reason: String) {
        /** Merging is the user's choice: rename this group into [target]. Keeping needs no rule. */
        fun mergeInto(target: String): List<WizardRule> = listOf(WizardRule(WizardStep.GROUPS, Rule.RenameGroup(group, target)))
    }

    data class GroupSuggestions(val crossLists: List<CrossListSuggestion>, val smallGroups: List<SmallGroupSuggestion>)

    private data class Topic(val group: String, val keywords: List<String>, val seasonal: Boolean = false)

    private val topics = listOf(
        Topic("NHL", listOf("nhl", "hockey", "bruins", "canucks", "maple leafs", "canadiens", "oilers", "blackhawks", "red wings", "golden knights")),
        Topic("NBA", listOf("nba", "basketball", "lakers", "celtics", "raptors", "knicks", "76ers", "trail blazers")),
        Topic("MLB", listOf("mlb", "baseball", "blue jays", "yankees", "red sox", "dodgers")),
        Topic("MLS", listOf("mls", "major league soccer", "inter miami", "toronto fc", "la galaxy")),
        Topic("NFL", listOf("nfl", "redzone", "super bowl", "american football")),
        Topic("F1", listOf("f1", "formula 1", "formula one", "grand prix")),
        Topic("Soccer", listOf("soccer", "premier league", "la liga", "laliga", "bundesliga", "serie a", "ligue 1", "uefa", "champions league", "europa league", "fa cup")),
        Topic("Holiday", listOf("christmas", "holiday", "xmas"), seasonal = true),
    )

    private fun regexOf(words: List<String>) = "\\b(?:" + words.joinToString("|") { Regex.escape(it) } + ")\\b"

    private fun firstHit(text: String, words: List<String>): String? =
        words.firstOrNull { Regex("\\b" + Regex.escape(it) + "\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) }

    fun groups(channels: List<Channel>, smallGroupLimit: Int = 5): GroupSuggestions {
        val crossLists = mutableListOf<CrossListSuggestion>()
        for (t in topics) {
            val evidence = LinkedHashMap<ChannelId, String>()
            var nameHits = 0
            var groupHits = 0
            for (c in channels) {
                if (c.groups.any { it.equals(t.group, true) }) continue
                val byName = firstHit(c.name, t.keywords)
                if (byName != null) { evidence[c.id] = "'$byName' in name"; nameHits++; continue }
                val byGroup = c.groups.firstNotNullOfOrNull { g -> firstHit(g, t.keywords)?.let { w -> "'$w' in group '$g'" } }
                if (byGroup != null) { evidence[c.id] = byGroup; groupHits++ }
            }
            if (evidence.isEmpty()) continue
            val rules = mutableListOf<WizardRule>()
            val pattern = regexOf(t.keywords)
            if (nameHits > 0) rules += WizardRule(WizardStep.GROUPS, Rule.CrossList(Selector.NameMatches(pattern), t.group))
            if (groupHits > 0) rules += WizardRule(WizardStep.GROUPS, Rule.CrossList(Selector.GroupMatches(pattern), t.group))
            val reason = "${evidence.size} channel(s) match ${t.group} keywords; they are listed in ${t.group} as well as their provider group." +
                if (t.seasonal) " Seasonal: you may want to hide this group out of season." else ""
            crossLists += CrossListSuggestion(t.group, evidence.keys.toList(), evidence, t.seasonal, reason, rules)
        }
        val small = channels.flatMap { c -> c.groups.map { it to c.id } }
            .groupBy({ it.first.lowercase() }, { it })
            .values
            .filter { it.size < smallGroupLimit }
            .map { pairs ->
                val g = pairs.first().first
                SmallGroupSuggestion(g, pairs.size, pairs.map { it.second }, "Group '$g' has only ${pairs.size} channel(s); merge it into a bigger group or keep it as is. Not applied automatically.")
            }
        return GroupSuggestions(crossLists, small)
    }

    // ---------------------------------------------------------------- 3. Names

    data class NamePreview(val channelId: ChannelId, val before: String, val after: String)

    data class DuplicateSet(
        val cleanName: String,
        val epgId: String,
        val keep: ChannelId,
        val hide: List<ChannelId>,
        val reason: String,
        val rules: List<WizardRule>,
    )

    data class NameSuggestions(val previews: List<NamePreview>, val cleanRules: List<WizardRule>, val duplicates: List<DuplicateSet>)

    private val qualityRank = listOf(
        Regex("""\b8K\b""", RegexOption.IGNORE_CASE) to 5 to "8K",
        Regex("""\b(?:4K|UHD)\b""", RegexOption.IGNORE_CASE) to 4 to "4K",
        Regex("""\bFHD\b""", RegexOption.IGNORE_CASE) to 3 to "FHD",
        Regex("""\bHD\b""", RegexOption.IGNORE_CASE) to 2 to "HD",
        Regex("""\bSD\b""", RegexOption.IGNORE_CASE) to 0 to "SD",
    )

    /** Quality of a channel from its name: 5 = 8K ... 2 = HD, 1 = untagged, 0 = SD. */
    fun qualityOf(name: String): Pair<Int, String> {
        val hit = qualityRank.firstOrNull { it.first.first.containsMatchIn(name) }
        return if (hit == null) 1 to "untagged" else hit.first.second to hit.second
    }

    /**
     * Cleaned-name preview plus duplicate detection. Duplicates share a cleaned name AND an EPG id (channels
     * without an EPG id are never treated as duplicates). The keeper has guide data, then the higher quality
     * tag, then comes first in the lineup. The others are hidden, not removed.
     */
    fun names(channels: List<Channel>, withGuide: Set<ChannelId> = emptySet()): NameSuggestions {
        val previews = channels.mapNotNull { c ->
            val after = RuleEngine.cleanName(c.name)
            if (after != c.name) NamePreview(c.id, c.name, after) else null
        }
        val cleanRules = if (previews.isEmpty()) emptyList() else listOf(WizardRule(WizardStep.NAMES, Rule.CleanNames()))
        val duplicates = channels
            .filter { !it.epgChannelId.isNullOrBlank() }
            .groupBy { RuleEngine.cleanName(it.name).lowercase() to it.epgChannelId!!.trim().lowercase() }
            .filter { it.value.size > 1 }
            .map { (key, list) ->
                val ranked = list.withIndex().sortedWith(
                    compareByDescending<IndexedValue<Channel>> { it.value.id in withGuide }
                        .thenByDescending { qualityOf(it.value.name).first }
                        .thenBy { it.index },
                ).map { it.value }
                val keep = ranked.first()
                val others = ranked.drop(1)
                val why = when {
                    keep.id in withGuide && others.none { it.id in withGuide } -> "it has guide data"
                    qualityOf(keep.name).first > others.maxOf { qualityOf(it.name).first } -> "higher quality (${qualityOf(keep.name).second})"
                    else -> "it comes first in your lineup"
                }
                val clean = RuleEngine.cleanName(keep.name)
                val rules = others.map {
                    WizardRule(WizardStep.NAMES, Rule.Hide(Selector.Id(it.id), "Duplicate of '${keep.name}' (same name and guide id; kept because $why)"))
                }
                DuplicateSet(clean, key.second, keep.id, others.map { it.id }, "Same cleaned name '$clean' and guide id '${key.second}'. Keeping '${keep.name}' because $why.", rules)
            }
        return NameSuggestions(previews, cleanRules, duplicates)
    }

    // ---------------------------------------------------------------- 4. Matching

    data class MatchCandidate(val xmltvId: String, val xmltvName: String, val evidence: MatchEvidence, val score: Double, val evidenceText: String)

    data class MatchReviewItem(
        val channelId: ChannelId,
        val channelName: String,
        val candidates: List<MatchCandidate>,
        /** Withheld: several equally plausible guide channels. The user must pick. */
        val ambiguous: Boolean,
        /** Only set for a single exact-name candidate. Everything else needs the user's choice. */
        val recommended: MatchCandidate?,
        val reason: String,
    )

    data class MatchReview(val alreadyJoined: Map<ChannelId, String>, val items: List<MatchReviewItem>, val unmatched: List<ChannelId>) {
        /** Overrides for exactly the recommended candidates. */
        fun acceptRecommended(): Map<ChannelId, String> =
            items.mapNotNull { i -> i.recommended?.let { i.channelId to it.xmltvId } }.toMap()

        /** Overrides for the user's explicit choices; a choice that is not one of the candidates is ignored. */
        fun accept(choices: Map<ChannelId, String>): Map<ChannelId, String> {
            val byId = items.associateBy { it.channelId }
            return choices.filter { (ch, xml) -> byId[ch]?.candidates?.any { it.xmltvId == xml } == true }
        }
    }

    fun matching(channels: List<Channel>, guide: List<XmltvChannel>): MatchReview {
        val report = EpgMatcher.match(channels, guide)
        val names = channels.associate { it.id to it.name }
        val items = report.suggestions.map { (id, list) ->
            val cands = list.map {
                val text = when (it.evidence) {
                    MatchEvidence.SameName -> "Name '${names[id]}' equals guide channel '${it.xmltvName}' after cleaning"
                    MatchEvidence.SimilarName -> "Name '${names[id]}' is similar to guide channel '${it.xmltvName}' (${(it.score * 100).toInt()}% of words)"
                }
                MatchCandidate(it.xmltvId, it.xmltvName, it.evidence, it.score, text)
            }
            val exactNames = cands.filter { it.evidence == MatchEvidence.SameName }
            val ambiguous = when {
                exactNames.size > 1 -> true
                exactNames.size == 1 -> false
                else -> cands.size > 1 && cands[0].score - cands[1].score < 0.1
            }
            val recommended = if (!ambiguous && exactNames.size == 1) exactNames.first() else null
            val reason = when {
                ambiguous -> "Several guide channels fit equally well, so none is chosen for you."
                recommended != null -> "Single exact name match; accepting it overrides the guide id."
                else -> "Only a similar name was found; check it before accepting."
            }
            MatchReviewItem(id, names.getValue(id), cands, ambiguous, recommended, reason)
        }
        return MatchReview(report.exact, items, report.unmatched)
    }

    // ---------------------------------------------------------------- 5. Gaps

    enum class GapReason { NoGuideId, IdNotInGuide, GuideEndsSoon, Stale, EmptyFeed }

    data class Gap(val channelId: ChannelId, val reason: GapReason, val explanation: String)

    /**
     * Why a channel has no or old listings. [guideChannelIds] are the channel ids seen in the guide feed;
     * [coverageEnd] is when each channel's listings stop. Healthy channels are not listed, and nothing is hidden.
     */
    fun gaps(
        channels: List<Channel>,
        guideChannelIds: Set<String>,
        coverageEnd: Map<ChannelId, Instant>,
        now: Instant,
    ): List<Gap> {
        val seen = guideChannelIds.map { it.lowercase() }.toSet()
        return channels.mapNotNull { c ->
            val id = c.epgChannelId?.trim().orEmpty()
            val end = coverageEnd[c.id]
            when {
                id.isEmpty() -> Gap(c.id, GapReason.NoGuideId, "No guide id on this channel; try the matching step.")
                seen.isEmpty() -> Gap(c.id, GapReason.EmptyFeed, "The guide feed contained no channels at all.")
                id.lowercase() !in seen -> Gap(c.id, GapReason.IdNotInGuide, "Guide id '$id' does not exist in the guide feed.")
                end == null -> Gap(c.id, GapReason.EmptyFeed, "Guide id '$id' is in the feed but has no listings.")
                end.isBefore(now) -> Gap(c.id, GapReason.Stale, "Listings ended $end, before now.")
                end.isBefore(now.plus(Duration.ofHours(24))) -> Gap(c.id, GapReason.GuideEndsSoon, "Listings end $end, within 24 hours.")
                else -> null
            }
        }
    }

    // ---------------------------------------------------------------- 6. Content filter

    /** Explicit-adult words only. Not "mature", not ratings like TV-MA or 18+, not "adult" (Adult Swim). */
    val explicitKeywords = listOf("xxx", "porn", "porno", "erotica", "hentai", "fetish", "brazzers", "playboy")

    data class ContentExclusion(val channelId: ChannelId, val matchedWord: String, val where: String, val reason: String)

    data class ContentFilterSuggestion(
        val exclusions: List<ContentExclusion>,
        /** One hide rule per channel, so each can be restored on its own. */
        val rules: List<WizardRule>,
        /** Optional: also catches channels added later, but cannot be restored per channel. */
        val ongoingRule: WizardRule?,
    )

    /** Off by default: with [enabled] false nothing is suggested. */
    fun contentFilter(channels: List<Channel>, enabled: Boolean = false): ContentFilterSuggestion {
        if (!enabled) return ContentFilterSuggestion(emptyList(), emptyList(), null)
        val exclusions = channels.mapNotNull { c ->
            val inName = firstHit(c.name, explicitKeywords)
            val hit = if (inName != null) inName to "name" else
                c.groups.firstNotNullOfOrNull { g -> firstHit(g, explicitKeywords)?.let { it to "group '$g'" } }
            hit?.let { (w, where) -> ContentExclusion(c.id, w, where, "Content filter: matched '$w' in $where") }
        }
        val rules = exclusions.map { WizardRule(WizardStep.CONTENT_FILTER, Rule.Hide(Selector.Id(it.channelId), it.reason)) }
        val ongoing = if (exclusions.isEmpty()) null else WizardRule(WizardStep.CONTENT_FILTER, Rule.ContentFilter(explicitKeywords, "Content filter"))
        return ContentFilterSuggestion(exclusions, rules, ongoing)
    }
}

// -------------------------------------------------------------------- Change report and undo

enum class ChangeKind { Renamed, GroupsChanged, Hidden, Restored }

data class ReportEntry(val channelId: ChannelId, val kind: ChangeKind, val before: String, val after: String, val explanation: String)

data class StepChanges(val count: Int, val entries: List<ReportEntry>)

data class ChangeReport(
    /** Null key: changes made by rules that did not come from the wizard. */
    val byStep: Map<WizardStep?, StepChanges>,
) {
    val total: Int get() = byStep.values.sumOf { it.count }

    companion object {
        /** Everything [after] did differently from [before], attributed to the wizard step whose rule caused it. */
        fun build(before: RuleResult, after: RuleResult, wizardRules: List<WizardRule>): ChangeReport {
            val entries = mutableListOf<Pair<WizardStep?, ReportEntry>>()
            val seenBefore = before.changes.toSet()
            fun stepOf(rule: Rule): WizardStep? = wizardRules.firstOrNull { it.rule == rule }?.step

            for (ch in after.changes) {
                if (ch in seenBefore) continue
                val kind = if (ch.rule is Rule.Rename || ch.rule is Rule.CleanNames) ChangeKind.Renamed else ChangeKind.GroupsChanged
                val what = if (kind == ChangeKind.Renamed) "Renamed" else "Groups changed"
                entries += stepOf(ch.rule) to ReportEntry(ch.channelId, kind, ch.before, ch.after, "$what from '${ch.before}' to '${ch.after}'")
            }
            fun hideStep(reason: String): WizardStep? = wizardRules.firstOrNull {
                val r = it.rule
                (r is Rule.Hide && r.reason == reason) || (r is Rule.ContentFilter && reason.startsWith("${r.reason}:"))
            }?.step
            for ((id, reason) in after.hidden) {
                if (id in before.hidden) continue
                entries += hideStep(reason) to ReportEntry(id, ChangeKind.Hidden, "visible", "hidden", reason)
            }
            for ((id, reason) in before.hidden) {
                if (id in after.hidden) continue
                entries += hideStep(reason) to ReportEntry(id, ChangeKind.Restored, "hidden", "visible", "No longer hidden (was: $reason)")
            }
            val grouped = entries.groupBy({ it.first }, { it.second })
            return ChangeReport(grouped.mapValues { StepChanges(it.value.size, it.value) })
        }
    }
}

/** Removes the rules a step added; everything else is kept in order. */
fun undo(rules: List<WizardRule>, step: WizardStep): List<WizardRule> = rules.filterNot { it.step == step }

/** The plain rules to save and apply. */
fun List<WizardRule>.toRules(): List<Rule> = map { it.rule }
