package com.lordoftheepgs.feature.dvr

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LocalGuideColors
import com.lordoftheepgs.core.model.ChannelId
import com.lordoftheepgs.core.model.DvrFormat
import com.lordoftheepgs.core.model.Recording
import com.lordoftheepgs.core.model.RecordingRule
import com.lordoftheepgs.core.model.RecordingStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class DvrTab(val label: String) {
    Recordings("Recordings"),
    Scheduled("Scheduled"),
    Series("Series recordings"),
}

private val whenFormat = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.getDefault())

private fun format(at: Instant): String = whenFormat.format(at.atZone(ZoneId.systemDefault()))

/**
 * Recordings, Scheduled and Series recordings in tabs, with a disk usage line. [recordings] are finished or
 * in-progress ones, [scheduled] the upcoming ones. [freeBytes] adds the space left to the usage line.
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
) {
    var tab by remember { mutableStateOf(DvrTab.Recordings) }
    val used = recordings.sumOf { it.sizeBytes }
    val usage = buildString {
        append("Recordings use ").append(DvrFormat.bytes(used))
        if (freeBytes != null) append(" · ").append(DvrFormat.bytes(freeBytes)).append(" free")
    }
    Column(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = 32.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Recordings", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DvrTab.entries.forEach { t ->
                val count = when (t) {
                    DvrTab.Recordings -> recordings.size
                    DvrTab.Scheduled -> scheduled.size
                    DvrTab.Series -> rules.count { it is RecordingRule.Series }
                }
                TabChip("${t.label} ($count)", selected = t == tab) { tab = t }
            }
        }
        Text(usage, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        when (tab) {
            DvrTab.Recordings -> RecordingList(
                recordings, "No recordings yet. Choose Record on a programme in the guide.",
                primary = { r -> if (r.filePath != null && r.sizeBytes > 0) "Play" to { onPlay(r) } else null },
                destructiveLabel = "Delete", onDestructive = onDelete,
            )
            DvrTab.Scheduled -> RecordingList(
                scheduled, "Nothing scheduled.",
                primary = { null }, destructiveLabel = "Cancel", onDestructive = onCancelScheduled,
            )
            DvrTab.Series -> RuleList(rules.filterIsInstance<RecordingRule.Series>(), channelNames, onDeleteRule)
        }
    }
}

@Composable
private fun TabChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalGuideColors.current
    Surface(
        onClick = onClick,
        modifier = Modifier.height(44.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) colors.cell else MaterialTheme.colorScheme.background.copy(alpha = 0f),
            focusedContainerColor = colors.focusedCell,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Row(Modifier.padding(horizontal = 16.dp).height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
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
private fun RecordingList(
    items: List<Recording>,
    empty: String,
    primary: (Recording) -> Pair<String, () -> Unit>?,
    destructiveLabel: String,
    onDestructive: (Recording) -> Unit,
) {
    val colors = LocalGuideColors.current
    var confirm by remember { mutableStateOf<String?>(null) }
    if (items.isEmpty()) {
        Text(empty, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(items, key = { it.id }) { r ->
            Column(
                Modifier.fillMaxWidth().background(colors.cell, RoundedCornerShape(8.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(r.title, Modifier.weight(1f), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (r.sizeBytes > 0) Text(DvrFormat.bytes(r.sizeBytes), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    "${r.channelName} · ${format(r.start)} · ${statusText(r)}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    primary(r)?.let { (label, action) -> OutlinedButton(onClick = action) { Text(label) } }
                    if (confirm == r.id) {
                        OutlinedButton(onClick = { confirm = null; onDestructive(r) }) { Text("Confirm") }
                        OutlinedButton(onClick = { confirm = null }) { Text("Keep") }
                    } else {
                        OutlinedButton(onClick = { confirm = r.id }) { Text(destructiveLabel) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RuleList(rules: List<RecordingRule.Series>, channelNames: Map<ChannelId, String>, onDelete: (RecordingRule) -> Unit) {
    val colors = LocalGuideColors.current
    var confirm by remember { mutableStateOf<String?>(null) }
    if (rules.isEmpty()) {
        Text("No series recordings. Choose Series recording when you record a programme.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(rules, key = { it.id }) { rule ->
            Column(
                Modifier.fillMaxWidth().background(colors.cell, RoundedCornerShape(8.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(rule.titleMatch, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    rule.channelId?.let { channelNames[it] ?: "One channel" } ?: "Any channel",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (confirm == rule.id) {
                        OutlinedButton(onClick = { confirm = null; onDelete(rule) }) { Text("Confirm") }
                        OutlinedButton(onClick = { confirm = null }) { Text("Keep") }
                    } else {
                        OutlinedButton(onClick = { confirm = rule.id }) { Text("Delete") }
                    }
                }
            }
        }
    }
}
