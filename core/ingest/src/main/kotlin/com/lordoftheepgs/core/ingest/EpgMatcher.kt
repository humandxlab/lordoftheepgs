package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ChannelId

// Compiled once (each Regex holds native ICU memory freed only by a GC finaliser; these run per item).
private val EPGMATCHER_RX0 = Regex("[^a-z0-9 ]")

/** Why a guide channel was suggested for a playlist channel. Shown to the user, never applied silently. */
enum class MatchEvidence { SameName, SimilarName }

data class MatchSuggestion(val channelId: ChannelId, val xmltvId: String, val xmltvName: String, val evidence: MatchEvidence, val score: Double)

data class MatchReport(
    /** Joined by exact ID (`tvg-id` or `epg_channel_id` equals the XMLTV channel id, ignoring case). */
    val exact: Map<ChannelId, String>,
    /** Ranked candidates for channels with no exact join. */
    val suggestions: Map<ChannelId, List<MatchSuggestion>>,
    val unmatched: List<ChannelId>,
)

/**
 * Exact-ID joins first; everything else becomes ranked suggestions with evidence for the user to confirm.
 * Name normalisation strips quality tags and country prefixes but keeps East/West, city names and +1.
 */
object EpgMatcher {
    private val quality = Regex("""\b(uhd|fhd|hd|sd|4k|8k|hevc|h\.?265|h\.?264|50fps|60fps|backup|raw)\b""", RegexOption.IGNORE_CASE)
    private val prefix = Regex("""^\s*[a-z]{2,3}\s*[|:\-]\s*""", RegexOption.IGNORE_CASE)
    private val brackets = Regex("""[\[(][^\])]*[\])]""")

    fun normalise(name: String): String = name
        .replace(prefix, "")
        .replace(brackets, " ")
        .replace(quality, " ")
        .replace("+1", " plus1 ")
        .lowercase()
        .replace(EPGMATCHER_RX0, " ")
        .split(' ').filter { it.isNotBlank() }
        .joinToString(" ")

    fun match(channels: List<Channel>, guide: List<XmltvChannel>, maxSuggestions: Int = 3): MatchReport {
        val ids = guide.associateBy { it.id.lowercase() }
        val exact = LinkedHashMap<ChannelId, String>()
        val rest = mutableListOf<Channel>()
        for (c in channels) {
            val hit = c.epgChannelId?.lowercase()?.let(ids::get)
            if (hit != null) exact[c.id] = hit.id else rest += c
        }
        val index = guide.flatMap { g -> g.displayNames.ifEmpty { listOf(g.id) }.map { n -> Triple(g, n, normalise(n)) } }
        val suggestions = LinkedHashMap<ChannelId, List<MatchSuggestion>>()
        val unmatched = mutableListOf<ChannelId>()
        for (c in rest) {
            val key = normalise(c.name)
            val tokens = key.split(' ').toSet()
            val ranked = index.mapNotNull { (g, name, norm) ->
                when {
                    norm == key && key.isNotEmpty() -> MatchSuggestion(c.id, g.id, name, MatchEvidence.SameName, 1.0)
                    else -> {
                        val other = norm.split(' ').toSet()
                        val score = jaccard(tokens, other)
                        if (score >= 0.5) MatchSuggestion(c.id, g.id, name, MatchEvidence.SimilarName, score) else null
                    }
                }
            }.sortedByDescending { it.score }.distinctBy { it.xmltvId }.take(maxSuggestions)
            if (ranked.isEmpty()) unmatched += c.id else suggestions[c.id] = ranked
        }
        return MatchReport(exact, suggestions, unmatched)
    }

    private fun jaccard(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        return a.intersect(b).size.toDouble() / a.union(b).size
    }
}
