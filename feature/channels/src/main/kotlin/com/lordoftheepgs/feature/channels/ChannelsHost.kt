package com.lordoftheepgs.feature.channels

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.lordoftheepgs.core.data.ChannelEditor
import com.lordoftheepgs.core.data.DataGraph
import com.lordoftheepgs.core.data.EditableChannel
import com.lordoftheepgs.core.data.EditableLineup
import com.lordoftheepgs.core.data.SourceDetails
import com.lordoftheepgs.core.data.SourceDraft
import com.lordoftheepgs.core.model.ChannelId
import kotlinx.coroutines.launch

private class EpgTarget(val channel: EditableChannel, val candidates: List<EpgCandidate>)

/** The channel manager wired to [DataGraph.channelEditor]: hide, rename, move, sort, custom groups, name cleanup and EPG mapping. */
@Composable
fun ChannelsHost(graph: DataGraph, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val editor = graph.channelEditor
    val scope = rememberCoroutineScope()
    val lineup by remember(editor) { editor.observeEditableLineup() }.collectAsState(initial = EditableLineup(emptyList(), emptyList()))
    val syncing by editor.syncing.collectAsState()
    var selected by remember { mutableStateOf<String?>(null) }
    var editingNames by remember { mutableStateOf(false) }
    var epg by remember { mutableStateOf<EpgTarget?>(null) }

    val group = lineup.groups.firstOrNull { it.name == selected }?.name ?: lineup.groups.firstOrNull()?.name
    val inGroup = if (group == null) emptyList() else lineup.channelsIn(group)

    fun channel(id: String): EditableChannel? = lineup.channels.firstOrNull { it.id.value == id }

    if (editingNames) {
        var strip by remember { mutableStateOf<Pair<List<String>, List<String>>?>(null) }
        LaunchedEffect(Unit) { strip = editor.currentStripNames() }
        val loaded = strip
        if (loaded != null) {
            val names = lineup.channels.map { it.name }
            val step = (names.size / SAMPLE_COUNT).coerceAtLeast(1)
            NamesEditorScreen(
                prefixes = loaded.first, suffixes = loaded.second,
                samples = names.filterIndexed { i, _ -> i % step == 0 }.take(SAMPLE_COUNT),
                onSave = { p, s -> scope.launch { editor.stripNames(p, s) }; editingNames = false },
                onCancel = { editingNames = false },
                modifier = modifier,
            )
        }
        return
    }

    val state = ChannelManagerState(
        groups = lineup.groups.map { ManagerGroup(it.name, it.hidden, it.channelCount) },
        selectedGroup = group,
        channels = inGroup.map { ManagerChannel(it.id.value, it.name, it.number, it.hidden, it.epgChannelId) },
        syncing = syncing,
    )
    val callbacks = ChannelManagerCallbacks(
        onBack = onBack,
        onSelectGroup = { selected = it },
        onRenameGroup = { g, to -> scope.launch { editor.renameGroup(g, to); selected = to } },
        onSetGroupHidden = { g, hide -> scope.launch { if (hide) editor.hideGroup(g) else editor.showGroup(g) } },
        onMoveGroup = { g, delta ->
            val names = lineup.groups.map { it.name }.toMutableList()
            val from = names.indexOf(g)
            val to = from + delta
            if (from >= 0 && to in names.indices) {
                names.add(to, names.removeAt(from))
                scope.launch { editor.setGroupOrder(names) }
            }
        },
        onSortGroup = { g, by -> scope.launch { editor.sortGroup(g, by) } },
        onSetChannelHidden = { id, hide -> scope.launch { if (hide) editor.hideChannel(ChannelId(id)) else editor.unhideChannel(ChannelId(id)) } },
        onRenameChannel = { id, name -> scope.launch { editor.renameChannel(ChannelId(id), name) } },
        onMoveChannel = { id, delta ->
            val ids = inGroup.map { it.id }.toMutableList()
            val from = ids.indexOfFirst { it.value == id }
            val to = from + delta
            if (from >= 0 && to in ids.indices) {
                ids.add(to, ids.removeAt(from))
                scope.launch { editor.setChannelOrder(ids) }
            }
        },
        onMoveChannelToGroup = { id, g -> scope.launch { editor.moveChannelToGroup(ChannelId(id), g) } },
        onCustomGroup = { id, name -> scope.launch { editor.createCustomGroup(name, listOf(ChannelId(id))) } },
        onChooseEpg = { id ->
            channel(id)?.let { c ->
                scope.launch { epg = EpgTarget(c, editor.guideChannels(c.sourceId).map { EpgCandidate(it.first, it.second) }) }
            }
        },
        onEditNames = { editingNames = true },
    )
    ChannelManagerScreen(state, callbacks, modifier)

    epg?.let { target ->
        EpgMappingDialog(
            channelName = target.channel.name,
            candidates = target.candidates,
            query = target.channel.name,
            current = target.channel.epgChannelId,
            onPick = { c -> scope.launch { editor.setEpgMapping(target.channel.id, c.id) } },
            onClear = { scope.launch { editor.clearEpgMapping(target.channel.id) } },
            onDismiss = { epg = null },
        )
    }
}

/** Loads one playlist, edits it, saves through [DataGraph.sourceRepository] and queues a refresh so a new time shift shows in the guide. */
@Composable
fun PlaylistEditHost(graph: DataGraph, sourceId: String, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var details by remember { mutableStateOf<SourceDetails?>(null) }
    var missing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(sourceId) {
        val d = graph.sourceRepository.details(sourceId)
        if (d == null) missing = true else details = d
    }
    if (missing) {
        LaunchedEffect(Unit) { onDone() }
        return
    }
    val d = details ?: return
    PlaylistEditScreen(
        name = d.name,
        server = d.serverUrl,
        username = d.username,
        epgUrls = d.epgUrls,
        timeShiftHours = d.options.timeShiftHours,
        catchupOffsetHours = d.options.catchupOffsetHours,
        catchupType = d.options.catchupType,
        kind = d.kind,
        error = error,
        onSave = { e ->
            scope.launch {
                try {
                    graph.sourceRepository.update(
                        sourceId,
                        SourceDraft(
                            kind = d.kind, name = e.name, serverUrl = e.server, username = e.username, secret = e.password,
                            epgUrls = e.epgUrls, timeShiftHours = e.timeShiftHours, catchupOffsetHours = e.catchupOffsetHours,
                            catchupType = e.catchupType.code,
                        ),
                    )
                    if (e.timeShiftHours != d.options.timeShiftHours || e.epgUrls != d.epgUrls || e.server != d.serverUrl) {
                        graph.channelEditor.scheduleSync(sourceId)
                    }
                    onDone()
                } catch (ex: IllegalArgumentException) {
                    error = ex.message ?: "Check the details and try again"
                }
            }
        },
        onDelete = { scope.launch { graph.sourceRepository.remove(sourceId); onDone() } },
        onCancel = onDone,
        modifier = modifier,
    )
}

private const val SAMPLE_COUNT = 8
