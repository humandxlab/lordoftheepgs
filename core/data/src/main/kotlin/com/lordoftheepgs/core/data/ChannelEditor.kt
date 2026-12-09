package com.lordoftheepgs.core.data

import androidx.room.withTransaction
import com.lordoftheepgs.core.ingest.Rule
import com.lordoftheepgs.core.ingest.RuleCodec
import com.lordoftheepgs.core.ingest.Selector
import com.lordoftheepgs.core.model.ChannelId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** One channel as the channel manager shows it. Hidden channels carry the provider's names and groups until the next sync. */
data class EditableChannel(
    val id: ChannelId,
    val sourceId: String,
    val name: String,
    val providerName: String,
    val number: String?,
    val groups: List<String>,
    val hidden: Boolean,
    val hiddenReason: String?,
    val epgChannelId: String?,
    val logoUrl: String?,
)

/** A group of the managed lineup. [hidden] is true when every channel in it is hidden. */
data class EditableGroup(val name: String, val hidden: Boolean, val channelCount: Int)

/** [channels] are in lineup order; [groups] in the order they first appear in it. */
data class EditableLineup(val groups: List<EditableGroup>, val channels: List<EditableChannel>) {
    fun channelsIn(group: String): List<EditableChannel> =
        if (group == ChannelEditor.UNGROUPED) channels.filter { it.groups.isEmpty() } else channels.filter { c -> c.groups.any { it.equals(group, true) } }
}

enum class GroupSort(val label: String) {
    Number("Number"),
    Name("Name"),
    /** Drops the manual order for the group, so the provider's order returns. */
    ProviderOrder("Provider order"),
}

/**
 * Edits the lineup by writing [Rule]s that every sync replays, so changes survive refreshes. Each edit also
 * updates the stored lineup straight away, then a debounced sync of the affected playlists makes the rules the truth.
 * Hide, rename, move, order, sort, group, name cleanup and EPG mapping all go through here.
 */
class ChannelEditor(
    private val db: GuideDatabase,
    private val syncRunner: SyncRunner,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val dirty = LinkedHashSet<String>()
    private var job: Job? = null
    @Volatile private var draining = false
    private val _syncing = MutableStateFlow(false)

    /** True while edited playlists are being refreshed. */
    val syncing: StateFlow<Boolean> = _syncing

    fun observeEditableLineup(): Flow<EditableLineup> =
        combine(db.channels().observeAll(), db.channels().observeGroups()) { channels, groups ->
            val byChannel = groups.groupBy({ it.channelId }, { it }).mapValues { (_, g) -> g.sortedBy { it.position }.map { it.groupName } }
            val list = channels.map { c ->
                EditableChannel(
                    id = ChannelId(c.id), sourceId = c.sourceId, name = c.name, providerName = c.providerName, number = c.number,
                    groups = byChannel[c.id].orEmpty(), hidden = c.hiddenReason != null, hiddenReason = c.hiddenReason,
                    epgChannelId = c.epgChannelId, logoUrl = c.logoUrl,
                )
            }
            val members = LinkedHashMap<String, Pair<String, MutableList<EditableChannel>>>()
            for (c in list) {
                val names = c.groups.ifEmpty { listOf(UNGROUPED) }
                for (g in names) members.getOrPut(g.lowercase()) { g to mutableListOf() }.second += c
            }
            EditableLineup(
                groups = members.values.map { (name, chs) -> EditableGroup(name, chs.all { it.hidden }, chs.size) },
                channels = list,
            )
        }

    // Channels

    suspend fun hideChannel(id: ChannelId) = hideChannels(listOf(id))

    suspend fun hideChannels(ids: List<ChannelId>) {
        for ((src, group) in ids.groupBy { sourceOf(it) }) {
            edit(add = listOf(NewRule(src, Rule.Hide(Selector.AnyOf(group.toSet()), HIDDEN_BY_YOU))))
            group.map { it.value }.chunked(CHUNK).forEach { db.channels().setHiddenReason(it, HIDDEN_BY_YOU) }
            markDirty(src)
        }
    }

    suspend fun unhideChannel(id: ChannelId) = unhideChannels(listOf(id))

    /** Channels hidden by a hidden group or a content filter stay hidden: show the group, or turn the filter off. */
    suspend fun unhideChannels(ids: List<ChannelId>) {
        for ((src, group) in ids.groupBy { sourceOf(it) }) {
            val set = group.toSet()
            val touched = savedRules().filter { s -> (s.rule as? Rule.Hide)?.selector.let { sel -> (sel is Selector.Id && sel.id in set) || (sel is Selector.AnyOf && sel.ids.any { it in set }) } }
            val keep = touched.mapNotNull { s ->
                val hide = s.rule as Rule.Hide
                val sel = hide.selector as? Selector.AnyOf ?: return@mapNotNull null
                val rest = sel.ids - set
                if (rest.isEmpty()) null else NewRule(s.entity.sourceId, hide.copy(selector = Selector.AnyOf(rest)))
            }
            val touchedIds = touched.map { it.entity.id }.toSet()
            edit(remove = { s -> s.entity.id in touchedIds }, add = keep)
            val raw = set.map { it.value }.toSet()
            val stored = db.channels().all().filter { it.id in raw && it.hiddenReason == HIDDEN_BY_YOU }
            stored.map { it.id }.chunked(CHUNK).forEach { db.channels().setHiddenReason(it, null) }
            markDirty(src)
        }
    }

    /** A blank [name] puts the provider's name back. */
    suspend fun renameChannel(id: ChannelId, name: String) {
        val clean = name.trim()
        edit(
            remove = { (it.rule as? Rule.Rename)?.selector == Selector.Id(id) },
            add = if (clean.isEmpty()) emptyList() else listOf(NewRule(sourceOf(id), Rule.Rename(Selector.Id(id), clean))),
        )
        val shown = clean.ifEmpty { db.channels().get(id.value)?.providerName }
        if (shown != null) db.channels().setName(id.value, shown)
        markDirty(sourceOf(id))
    }

    /** Replaces the channel's groups with [group]. */
    suspend fun moveChannelToGroup(id: ChannelId, group: String) {
        val g = group.trim()
        require(g.isNotEmpty()) { "Group name is missing" }
        edit(
            remove = { (it.rule as? Rule.MoveToGroup)?.selector == Selector.Id(id) },
            add = listOf(NewRule(sourceOf(id), Rule.MoveToGroup(Selector.Id(id), g))),
        )
        db.withTransaction {
            db.channels().deleteGroupsOfChannel(id.value)
            db.channels().insertGroups(listOf(ChannelGroupEntity(id.value, g, 0)))
        }
        markDirty(sourceOf(id))
    }

    /** The listed channels take the lineup slots they occupy now, in this order. Pass a whole group to reorder it. */
    suspend fun setChannelOrder(ids: List<ChannelId>) {
        for ((src, group) in ids.distinct().groupBy { sourceOf(it) }) {
            val set = group.toSet()
            edit(
                remove = { s -> (s.rule as? Rule.ChannelOrder)?.ids?.any { it in set } == true },
                add = listOf(NewRule(src, Rule.ChannelOrder(group))),
            )
            val all = db.channels().all().filter { it.sourceId == src }
            val rank = group.withIndex().associate { (i, id) -> id.value to i }
            val slots = all.indices.filter { all[it].id in rank }
            val sorted = slots.map { all[it] }.sortedBy { rank.getValue(it.id) }
            db.withTransaction {
                slots.forEachIndexed { i, slot ->
                    if (sorted[i].id != all[slot].id) db.channels().setPosition(sorted[i].id, all[slot].position)
                }
            }
            markDirty(src)
        }
    }

    /** Sorts a group's channels by number or name, or drops its manual order. */
    suspend fun sortGroup(group: String, by: GroupSort) {
        val members = membersOf(group)
        if (members.isEmpty()) return
        when (by) {
            GroupSort.ProviderOrder -> {
                val ids = members.map { ChannelId(it.id) }.toSet()
                edit(remove = { s -> (s.rule as? Rule.ChannelOrder)?.ids?.any { it in ids } == true })
                members.map { it.sourceId }.distinct().forEach { markDirty(it) }
            }
            GroupSort.Number -> setChannelOrder(
                members.sortedWith(compareBy({ it.number?.toDoubleOrNull() ?: Double.MAX_VALUE }, { it.name.lowercase() })).map { ChannelId(it.id) },
            )
            GroupSort.Name -> setChannelOrder(members.sortedBy { it.name.lowercase() }.map { ChannelId(it.id) })
        }
    }

    // Groups

    suspend fun hideGroup(group: String) {
        edit(
            remove = { s -> (s.rule as? Rule.Hide)?.selector.let { it is Selector.InGroup && it.group.equals(group, true) } },
            add = listOf(NewRule(null, Rule.Hide(Selector.InGroup(group), HIDDEN_GROUP))),
        )
        val members = membersOf(group)
        members.filter { it.hiddenReason == null }.map { it.id }.chunked(CHUNK).forEach { db.channels().setHiddenReason(it, HIDDEN_GROUP) }
        members.map { it.sourceId }.distinct().forEach { markDirty(it) }
    }

    suspend fun showGroup(group: String) {
        edit(remove = { s -> (s.rule as? Rule.Hide)?.selector.let { it is Selector.InGroup && it.group.equals(group, true) } })
        val sources = membersOf(group).map { it.sourceId }.distinct()
        db.channels().unhideGroup(group, HIDDEN_GROUP)
        sources.forEach { markDirty(it) }
    }

    suspend fun renameGroup(from: String, to: String) {
        val target = to.trim()
        if (target.isEmpty() || target == from) return
        val sources = membersOf(from).map { it.sourceId }.distinct()
        val chained = savedRules().filter { (it.rule as? Rule.RenameGroup)?.to.equals(from, true) }
        val orders = savedRules().filter { s -> (s.rule as? Rule.GroupOrder)?.groups?.any { it.equals(from, true) } == true }
        val doomed = (chained + orders).map { it.entity.id }.toSet()
        edit(
            remove = { it.entity.id in doomed },
            add = (if (chained.isEmpty()) listOf(NewRule(null, Rule.RenameGroup(from, target)))
            else chained.map { NewRule(it.entity.sourceId, Rule.RenameGroup((it.rule as Rule.RenameGroup).from, target)) }) +
                orders.map { s ->
                    NewRule(s.entity.sourceId, Rule.GroupOrder((s.rule as Rule.GroupOrder).groups.map { if (it.equals(from, true)) target else it }))
                },
        )
        db.channels().renameGroup(from, target)
        sources.forEach { markDirty(it) }
    }

    /** Lists every group in the order they should appear. */
    suspend fun setGroupOrder(groups: List<String>) {
        edit(remove = { it.rule is Rule.GroupOrder }, add = listOf(NewRule(null, Rule.GroupOrder(groups))))
        val rank = groups.withIndex().associate { (i, g) -> g.lowercase() to i }
        val byChannel = db.channels().allGroups().groupBy { it.channelId }
        val all = db.channels().all()
        db.withTransaction {
            for ((src, chs) in all.groupBy { it.sourceId }) {
                val ordered = chs.withIndex().sortedWith(
                    compareBy({ (_, c) -> byChannel[c.id].orEmpty().minOfOrNull { rank[it.groupName.lowercase()] ?: Int.MAX_VALUE } ?: Int.MAX_VALUE }, { it.index }),
                ).map { it.value }
                ordered.forEachIndexed { i, c -> if (c.id != chs[i].id) db.channels().setPosition(c.id, chs[i].position) }
                markDirty(src)
            }
        }
    }

    /** A new group holding [ids] while they stay in their own groups too. */
    suspend fun createCustomGroup(name: String, ids: List<ChannelId>) {
        val g = name.trim()
        require(g.isNotEmpty()) { "Group name is missing" }
        for ((src, group) in ids.distinct().groupBy { sourceOf(it) }) {
            edit(add = listOf(NewRule(src, Rule.CrossList(Selector.AnyOf(group.toSet()), g))))
            db.channels().insertGroups(group.map { ChannelGroupEntity(it.value, g, CUSTOM_GROUP_POSITION) })
            markDirty(src)
        }
    }

    // Names

    /** Cuts the given text from the start and end of channel names. Empty lists remove the cleanup. [sourceId] null covers every playlist. */
    suspend fun stripNames(prefixes: List<String>, suffixes: List<String>, sourceId: String? = null) {
        val p = prefixes.map { it.trim() }.filter { it.isNotEmpty() }
        val s = suffixes.map { it.trim() }.filter { it.isNotEmpty() }
        edit(
            remove = { r -> r.entity.sourceId == sourceId && (r.rule as? Rule.CleanNames)?.let { it.prefixes.isNotEmpty() || it.suffixes.isNotEmpty() } == true },
            add = if (p.isEmpty() && s.isEmpty()) emptyList() else listOf(NewRule(sourceId, Rule.CleanNames(false, false, p, s))),
        )
        if (sourceId != null) markDirty(sourceId) else db.sources().all().forEach { markDirty(it.id) }
    }

    /** The prefixes and suffixes saved by [stripNames]. */
    suspend fun currentStripNames(sourceId: String? = null): Pair<List<String>, List<String>> {
        val rules = savedRules().filter { it.entity.sourceId == sourceId }.mapNotNull { it.rule as? Rule.CleanNames }
            .filter { it.prefixes.isNotEmpty() || it.suffixes.isNotEmpty() }
        return rules.flatMap { it.prefixes }.distinct() to rules.flatMap { it.suffixes }.distinct()
    }

    // EPG

    suspend fun setEpgMapping(id: ChannelId, xmltvId: String) {
        db.viewer().putEpgOverride(EpgOverrideEntity(id.value, xmltvId))
        db.channels().setEpgChannelId(id.value, xmltvId)
        markDirty(sourceOf(id))
    }

    /** Removes the manual match; the channel goes back to the provider's own guide id after the next sync. */
    suspend fun clearEpgMapping(id: ChannelId) {
        val current = db.viewer().epgOverrides().firstOrNull { it.channelId == id.value }
        db.viewer().deleteEpgOverride(id.value)
        if (current != null && db.channels().get(id.value)?.epgChannelId == current.epgChannelId) db.channels().setEpgChannelId(id.value, null)
        markDirty(sourceOf(id))
    }

    /** The guide's channels for one playlist as (XMLTV id, display name), filled during sync. Empty until a guide has been read. */
    suspend fun guideChannels(sourceId: String): List<Pair<String, String>> =
        db.xmltvChannels().forSource(sourceId).map { it.id to it.name }

    // Applying

    /** Queues a refresh of one playlist, for edits made elsewhere (time shift, catch-up options, login). */
    fun scheduleSync(sourceId: String) = markDirty(sourceId)

    /** Refreshes the edited playlists now instead of waiting for the short delay. */
    suspend fun applyNow() {
        if (draining) { job?.join(); return }
        job?.cancel()
        drain()
    }

    private fun sourceOf(id: ChannelId): String = id.value.substringBefore(':')

    private suspend fun membersOf(group: String): List<ChannelEntity> {
        val ids = db.channels().allGroups().filter { it.groupName.equals(group, true) }.map { it.channelId }.toSet()
        return db.channels().all().filter { it.id in ids }
    }

    private class Saved(val entity: RuleEntity, val rule: Rule)
    private class NewRule(val sourceId: String?, val rule: Rule)

    private suspend fun savedRules(): List<Saved> =
        db.viewer().allRules().mapNotNull { e -> RuleCodec.decode(e.json)?.let { Saved(e, it) } }

    private suspend fun edit(remove: (Saved) -> Boolean = { false }, add: List<NewRule> = emptyList()) {
        db.withTransaction {
            savedRules().filter(remove).forEach { db.viewer().deleteRule(it.entity.id) }
            var position = db.viewer().nextRulePosition()
            for (r in add) db.viewer().addRule(RuleEntity(sourceId = r.sourceId, position = position++, json = RuleCodec.encode(r.rule)))
        }
    }

    @Synchronized
    private fun markDirty(sourceId: String) {
        dirty += sourceId
        if (draining) return // the running drain loops again for it
        job?.cancel()
        job = scope.launch {
            delay(DEBOUNCE_MS)
            drain()
        }
    }

    @Synchronized
    private fun takeDirty(): List<String> {
        val ids = dirty.toList()
        dirty.clear()
        if (ids.isEmpty()) draining = false // decided together with the emptiness check, so no edit slips between
        return ids
    }

    @Synchronized
    private fun beginDrain() { draining = true }

    private suspend fun drain() {
        beginDrain()
        _syncing.value = true
        try {
            while (true) {
                val ids = takeDirty()
                if (ids.isEmpty()) break
                for (id in ids) {
                    try {
                        syncRunner.syncSource(id)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // The rules are saved; the next scheduled sync applies them.
                    }
                }
            }
        } finally {
            draining = false
            _syncing.value = false
        }
    }

    companion object {
        const val UNGROUPED = "Ungrouped"
        const val HIDDEN_BY_YOU = "Hidden by you"
        const val HIDDEN_GROUP = "Hidden group"
        private const val DEBOUNCE_MS = 2_000L
        private const val CHUNK = 500
        private const val CUSTOM_GROUP_POSITION = 100
    }
}
