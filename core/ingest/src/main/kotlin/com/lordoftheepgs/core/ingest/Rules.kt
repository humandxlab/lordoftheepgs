package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ChannelId

/** Picks channels a rule applies to. */
sealed interface Selector {
    fun matches(c: Channel): Boolean

    data class Id(val id: ChannelId) : Selector { override fun matches(c: Channel) = c.id == id }
    data class InGroup(val group: String) : Selector { override fun matches(c: Channel) = c.groups.any { it.equals(group, true) } }
    data class NameMatches(val pattern: String) : Selector {
        private val regex = Regex(pattern, RegexOption.IGNORE_CASE)
        override fun matches(c: Channel) = regex.containsMatchIn(c.name)
    }
    data class GroupMatches(val pattern: String) : Selector {
        private val regex = Regex(pattern, RegexOption.IGNORE_CASE)
        override fun matches(c: Channel) = c.groups.any { regex.containsMatchIn(it) }
    }
}

/**
 * User-editable cleaning rules, saved and reapplied on every refresh, in list order.
 * The EPG Wizard writes its answers as these rules.
 */
sealed interface Rule {
    /** Gives one channel a new name. */
    data class Rename(val selector: Selector, val name: String) : Rule

    /** Removes quality tags and country prefixes from names; keeps East/West, city names and +1. */
    data class CleanNames(val stripPrefixes: Boolean = true, val stripQualityTags: Boolean = true) : Rule

    /** Moves channels into a group, replacing their groups. */
    data class MoveToGroup(val selector: Selector, val group: String) : Rule

    /** Adds a group while keeping the existing ones: a sports channel in its provider group and in "NHL". */
    data class CrossList(val selector: Selector, val group: String) : Rule

    data class RenameGroup(val from: String, val to: String) : Rule

    data class Hide(val selector: Selector, val reason: String = "Hidden by you") : Rule

    /** Hides channels whose name or group contains a keyword. Off unless the user turns it on. */
    data class ContentFilter(val keywords: List<String>, val reason: String = "Content filter") : Rule

    /** Channel order inside the lineup: listed groups first, in this order, the rest after. */
    data class GroupOrder(val groups: List<String>) : Rule
}

/** One change a rule made, for the change report and undo. */
data class RuleChange(val channelId: ChannelId, val rule: Rule, val before: String, val after: String)

data class RuleResult(
    val visible: List<Channel>,
    /** Hidden channels and why, so nothing disappears without a reason the user can see and undo. */
    val hidden: Map<ChannelId, String>,
    val changes: List<RuleChange>,
)

object RuleEngine {
    private val prefix = Regex("""^\s*[A-Z]{2,3}\s*[|:]\s*""")
    private val quality = Regex("""\s*[\[(]?\b(UHD|FHD|HD|SD|4K|8K|HEVC|H\.?265|50FPS|60FPS)\b[\])]?""", RegexOption.IGNORE_CASE)

    fun cleanName(name: String, stripPrefixes: Boolean = true, stripQualityTags: Boolean = true): String {
        var n = name
        if (stripPrefixes) n = n.replace(prefix, "")
        if (stripQualityTags) n = n.replace(quality, "")
        return n.replace(Regex("\\s{2,}"), " ").trim().ifEmpty { name.trim() }
    }

    fun apply(channels: List<Channel>, rules: List<Rule>): RuleResult {
        var list = channels
        val hidden = LinkedHashMap<ChannelId, String>()
        val changes = mutableListOf<RuleChange>()

        fun mapEach(rule: Rule, describe: (Channel) -> String, f: (Channel) -> Channel) {
            list = list.map { c ->
                val n = f(c)
                if (n != c) changes += RuleChange(c.id, rule, describe(c), describe(n))
                n
            }
        }

        for (rule in rules) when (rule) {
            is Rule.Rename -> mapEach(rule, { it.name }) { if (rule.selector.matches(it)) it.copy(name = rule.name) else it }
            is Rule.CleanNames -> mapEach(rule, { it.name }) { it.copy(name = cleanName(it.name, rule.stripPrefixes, rule.stripQualityTags)) }
            is Rule.MoveToGroup -> mapEach(rule, { it.groups.joinToString() }) { if (rule.selector.matches(it)) it.copy(groups = listOf(rule.group)) else it }
            is Rule.CrossList -> mapEach(rule, { it.groups.joinToString() }) {
                if (rule.selector.matches(it) && it.groups.none { g -> g.equals(rule.group, true) }) it.copy(groups = it.groups + rule.group) else it
            }
            is Rule.RenameGroup -> mapEach(rule, { it.groups.joinToString() }) {
                it.copy(groups = it.groups.map { g -> if (g.equals(rule.from, true)) rule.to else g }.distinct())
            }
            is Rule.Hide -> list.filter { rule.selector.matches(it) }.forEach { hidden.putIfAbsent(it.id, rule.reason) }
            is Rule.ContentFilter -> {
                val words = rule.keywords.map { it.trim() }.filter { it.isNotEmpty() }
                list.filter { c -> words.any { w -> c.name.contains(w, true) || c.groups.any { it.contains(w, true) } } }
                    .forEach { c -> hidden.putIfAbsent(c.id, "${rule.reason}: ${words.first { w -> c.name.contains(w, true) || c.groups.any { it.contains(w, true) } }}") }
            }
            is Rule.GroupOrder -> {
                val rank = rule.groups.withIndex().associate { (i, g) -> g.lowercase() to i }
                list = list.withIndex().sortedWith(compareBy({ (_, c) -> c.groups.minOfOrNull { rank[it.lowercase()] ?: Int.MAX_VALUE } ?: Int.MAX_VALUE }, { it.index })).map { it.value }
            }
        }
        return RuleResult(list.filter { it.id !in hidden }, hidden, changes)
    }
}
