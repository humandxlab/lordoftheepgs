@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.lordoftheepgs.feature.dvr

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.EmptyState
import com.lordoftheepgs.core.designsystem.GlassDialog
import com.lordoftheepgs.core.designsystem.LotButton
import com.lordoftheepgs.core.designsystem.LotFocus
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.model.ChannelId
import com.lordoftheepgs.core.model.DvrFormat
import com.lordoftheepgs.core.model.Recording
import com.lordoftheepgs.core.model.RecordingRule
import com.lordoftheepgs.core.model.RecordingStatus
import com.lordoftheepgs.core.model.RecordingTrash
import java.time.Instant

private enum class DvrTab(val label: String) {
    Recordings("Recordings"),
    Scheduled("Scheduled"),
    Series("Series recordings"),
    Deleted("Deleted"),
}

/**
 * Recordings, Scheduled and Series recordings in tabs, with a disk usage line. [recordings] are finished or
 * in-progress ones, [scheduled] the upcoming ones. [freeBytes] adds the space left to the usage line.
 * [onBrowseGuide] adds a "Browse the guide" action to the empty states.
 */
@Composable
fun RecordingsScreen(
    recordings: List<Recording>,
    scheduled: List<Recording>,
    rules: List<RecordingRule>,
    onPlay: (Recording) -> Unit,
    onDelete: (Recording) -> Unit,
    onCancelScheduled: (Recording) -> Unit,
    onDeleteRule: (RecordingRule) -> Unit,
    modifier: Modifier = Modifier,
    freeBytes: Long? = null,
    channelNames: Map<ChannelId, String> = emptyMap(),
    onBrowseGuide: (() -> Unit)? = null,
    trashed: List<Recording> = emptyList(),
    onRestore: (Recording) -> Unit = {},
    onDeleteForever: (Recording) -> Unit = {},
    onEmptyTrash: () -> Unit = {},
    now: Instant = remember { Instant.now() },
) {
    var tab by remember { mutableStateOf(DvrTab.Recordings) }
    var confirmEmpty by remember { mutableStateOf(false) }
    val seriesRules = remember(rules) { rules.filterIsInstance<RecordingRule.Series>() }
    val used = recordings.sumOf { it.sizeBytes }
    val usage = buildString {
        append("Recordings use ").append(DvrFormat.bytes(used))
        if (freeBytes != null) append(" · ").append(DvrFormat.bytes(freeBytes)).append(" free")
    }
    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(LotSpace.l)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LotSpace.s)) {
            DvrTab.entries.forEach { t ->
                val count = when (t) {
                    DvrTab.Recordings -> recordings.size
                    DvrTab.Scheduled -> scheduled.size
                    DvrTab.Series -> seriesRules.size
                    DvrTab.Deleted -> trashed.size
                }
                TextPill(if (count > 0) "${t.label} ($count)" else t.label, selected = t == tab, onClick = { tab = t })
            }
        }
        Text(usage, style = LotType.Label, color = LotSurface.TextSecondary)
        when (tab) {
            DvrTab.Recordings -> if (recordings.isEmpty()) {
                EmptyState(
                    "No recordings yet", "Choose Record on a programme in the guide and it will be saved here.",
                    Modifier.weight(1f), actionLabel = onBrowseGuide?.let { "Browse the guide" }, onAction = onBrowseGuide,
                )
            } else RecordingGrid(
                recordings, channelNames,
                primaryLabel = { r -> if (r.filePath != null && r.sizeBytes > 0) "Play" else null },
                onPrimary = onPlay, destructiveLabel = "Delete", onDestructive = onDelete,
                confirmNote = "It moves to Deleted and can be restored for ${RecordingTrash.RETENTION.toDays()} days.",
            )
            DvrTab.Scheduled -> if (scheduled.isEmpty()) {
                EmptyState(
                    "Nothing scheduled", "Recordings you set up in the guide will wait here until they start.",
                    Modifier.weight(1f), actionLabel = onBrowseGuide?.let { "Browse the guide" }, onAction = onBrowseGuide,
                )
            } else RecordingGrid(
                scheduled, channelNames,
                primaryLabel = { null }, onPrimary = {}, destructiveLabel = "Cancel recording", onDestructive = onCancelScheduled,
            )
            DvrTab.Series -> if (seriesRules.isEmpty()) {
                EmptyState(
                    "No series recordings", "Choose Series recording when you record a programme to catch every episode.",
                    Modifier.weight(1f), actionLabel = onBrowseGuide?.let { "Browse the guide" }, onAction = onBrowseGuide,
                )
            } else RuleList(seriesRules, channelNames, onDeleteRule)
            DvrTab.Deleted -> if (trashed.isEmpty()) {
                EmptyState(
                    "Nothing deleted", "Recordings you delete wait here for ${RecordingTrash.RETENTION.toDays()} days before they are removed for good.",
                    Modifier.weight(1f),
                )
            } else {
                LotButton("Empty trash", { confirmEmpty = true })
                RecordingGrid(
                    trashed, channelNames,
                    primaryLabel = { "Restore" }, onPrimary = onRestore,
                    destructiveLabel = "Delete forever", onDestructive = onDeleteForever,
                    statusOverride = { r ->
                        val left = r.deletedAt?.let { RecordingTrash.daysLeft(it, now) } ?: 0
                        if (left <= 1) "Deletes within a day" else "Deletes in $left days"
                    },
                    confirmNote = "This can't be undone.",
                )
            }
        }
    }
    if (confirmEmpty) {
        ConfirmDialog(
            title = "Empty trash?", body = "${trashed.size} recording${if (trashed.size == 1) "" else "s"} and their files will be removed for good.",
            onDismiss = { confirmEmpty = false },
        ) { focus ->
            LotButton("Keep", { confirmEmpty = false }, Modifier.focusRequester(focus), primary = true)
            LotButton("Empty trash", { confirmEmpty = false; onEmptyTrash() })
        }
    }
}

private fun statusText(r: Recording): String = when (r.status) {
    RecordingStatus.Scheduled -> "Scheduled"
    RecordingStatus.Recording -> "Recording now"
    RecordingStatus.Done -> "Recorded"
    RecordingStatus.Failed -> when (r.error) {
        "disk_full" -> "Stopped: disk full"
        "stream_lost" -> "Stopped: stream lost"
        "connection_limit" -> "Not recorded: connection limit"
        "missed" -> "Missed"
        else -> "Failed"
    }
    RecordingStatus.Cancelled -> "Cancelled"
}

@Composable
private fun ColumnScope.RecordingGrid(
    items: List<Recording>,
    channelNames: Map<ChannelId, String>,
    primaryLabel: (Recording) -> String?,
    onPrimary: (Recording) -> Unit,
    destructiveLabel: String,
    onDestructive: (Recording) -> Unit,
    statusOverride: ((Recording) -> String)? = null,
    confirmNote: String = "This can't be undone.",
) {
    var open by remember { mutableStateOf<Recording?>(null) }
    var confirm by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestWhenReady() }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(300.dp),
        modifier = Modifier.weight(1f).fillMaxWidth().focusRestorer(),
        horizontalArrangement = Arrangement.spacedBy(LotSpace.l),
        verticalArrangement = Arrangement.spacedBy(LotSpace.l),
        contentPadding = PaddingValues(LotSpace.m),
    ) {
        items(items, key = { it.id }) { r ->
            val channel = r.channelName.ifBlank { channelNames[r.channelId].orEmpty() }
            val line1 = listOf(channel, formatWhen(r.start)).filter { it.isNotBlank() }.joinToString(" · ")
            val line2 = listOfNotNull(
                formatLength(r.start, r.end),
                r.sizeBytes.takeIf { it > 0 }?.let { DvrFormat.bytes(it) },
            ).joinToString(" · ")
            val live = r.status == RecordingStatus.Recording
            Surface(
                onClick = { confirm = false; open = r },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .let { if (r === items.first()) it.focusRequester(first) else it }
                    .semantics { contentDescription = "${r.title}. $line1. $line2. ${statusOverride?.invoke(r) ?: statusText(r)}" },
                shape = ClickableSurfaceDefaults.shape(LotShape.Card),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = LotSurface.Surface,
                    contentColor = LotSurface.TextPrimary,
                    focusedContainerColor = LotSurface.Raised,
                    focusedContentColor = LotSurface.OnFocused,
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = LotFocus.CardScale),
                glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(LotFocus.Glow, LotFocus.GlowElevation)),
                border = ClickableSurfaceDefaults.border(
                    focusedBorder = Border(BorderStroke(LotFocus.BorderWidth, LotFocus.Border), shape = LotShape.Card),
                ),
            ) {
                Column(
                    Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(LotSurface.Ink.copy(alpha = 0.05f), Color.Transparent))).padding(LotSpace.l),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(LotSpace.xs)) {
                        Text(statusOverride?.invoke(r) ?: statusText(r), style = LotType.Label, color = if (live) LotFocus.Border else LotSurface.TextSecondary, maxLines = 1)
                        Text(r.title, style = LotType.Headline, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Column {
                        Text(line1, style = LotType.Label, color = LotSurface.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(line2, style = LotType.Label, color = LotSurface.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
    val r = open
    if (r != null) {
        val play = primaryLabel(r)
        ConfirmDialog(
            title = r.title,
            body = if (confirm) "$destructiveLabel? $confirmNote" else listOf(r.channelName, formatWhen(r.start), statusOverride?.invoke(r) ?: statusText(r)).filter { it.isNotBlank() }.joinToString(" · "),
            onDismiss = { open = null; confirm = false },
        ) { focus ->
            if (confirm) {
                LotButton("Keep", { open = null; confirm = false }, Modifier.focusRequester(focus), primary = true)
                LotButton(destructiveLabel, { open = null; confirm = false; onDestructive(r) })
            } else {
                if (play != null) LotButton(play, { open = null; onPrimary(r) }, Modifier.focusRequester(focus), primary = true)
                LotButton(destructiveLabel, { confirm = true }, if (play == null) Modifier.focusRequester(focus) else Modifier)
                LotButton("Close", { open = null })
            }
        }
    }
}

@Composable
private fun ColumnScope.RuleList(rules: List<RecordingRule.Series>, channelNames: Map<ChannelId, String>, onDelete: (RecordingRule) -> Unit) {
    var open by remember { mutableStateOf<RecordingRule.Series?>(null) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestWhenReady() }
    LazyColumn(
        Modifier.weight(1f).fillMaxWidth().focusRestorer(),
        verticalArrangement = Arrangement.spacedBy(LotSpace.s),
        contentPadding = PaddingValues(vertical = LotSpace.s, horizontal = LotSpace.xs),
    ) {
        items(rules, key = { it.id }) { rule ->
            val where = rule.channelId?.let { channelNames[it] ?: "One channel" } ?: "Any channel"
            Surface(
                onClick = { open = rule },
                modifier = Modifier
                    .fillMaxWidth().height(64.dp)
                    .let { if (rule === rules.first()) it.focusRequester(first) else it }
                    .semantics { contentDescription = "${rule.titleMatch}. $where" },
                shape = ClickableSurfaceDefaults.shape(LotShape.Card),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = LotSurface.Ink.copy(alpha = 0.06f),
                    contentColor = LotSurface.TextPrimary,
                    focusedContainerColor = LotSurface.Raised,
                    focusedContentColor = LotSurface.OnFocused,
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = LotFocus.CellScale),
                glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(LotFocus.Glow, LotFocus.GlowElevation)),
                border = ClickableSurfaceDefaults.border(
                    focusedBorder = Border(BorderStroke(LotFocus.BorderWidth, LotFocus.Border), shape = LotShape.Card),
                ),
            ) {
                Column(Modifier.fillMaxSize().padding(horizontal = LotSpace.l), verticalArrangement = Arrangement.Center) {
                    Text(rule.titleMatch, style = LotType.BodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(where, style = LotType.Label, color = LotSurface.TextSecondary, maxLines = 1)
                }
            }
        }
    }
    val r = open
    if (r != null) {
        ConfirmDialog(
            title = r.titleMatch, body = "Stop recording new episodes of this series? Recordings you already have stay.",
            onDismiss = { open = null },
        ) { focus ->
            LotButton("Keep", { open = null }, Modifier.focusRequester(focus), primary = true)
            LotButton("Delete series recording", { open = null; onDelete(r) })
        }
    }
}

/** A modal glass dialog whose first button takes focus. The caller's lambda gets the requester for it. */
@Composable
private fun ConfirmDialog(
    title: String,
    body: String,
    onDismiss: () -> Unit,
    buttons: @Composable androidx.compose.foundation.layout.ColumnScope.(FocusRequester) -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(body) { focus.requestWhenReady() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        GlassDialog(title = title, body = body) { buttons(focus) }
    }
}
