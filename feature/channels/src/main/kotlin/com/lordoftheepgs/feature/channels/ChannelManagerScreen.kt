package com.lordoftheepgs.feature.channels

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import com.lordoftheepgs.core.data.GroupSort
import com.lordoftheepgs.core.designsystem.LocalGuideColors

data class ManagerGroup(val name: String, val hidden: Boolean, val channelCount: Int)

data class ManagerChannel(
    val id: String,
    val name: String,
    val number: String?,
    val hidden: Boolean,
    /** The XMLTV id the channel is joined to, or null when it has no guide. */
    val epgChannelId: String?,
)

/** [channels] are those of [selectedGroup], in lineup order. */
data class ChannelManagerState(
    val groups: List<ManagerGroup>,
    val selectedGroup: String?,
    val channels: List<ManagerChannel>,
    val syncing: Boolean = false,
)

class ChannelManagerCallbacks(
    val onBack: () -> Unit,
    val onSelectGroup: (String) -> Unit,
    val onRenameGroup: (group: String, newName: String) -> Unit,
    val onSetGroupHidden: (group: String, hidden: Boolean) -> Unit,
    val onMoveGroup: (group: String, delta: Int) -> Unit,
    val onSortGroup: (group: String, by: GroupSort) -> Unit,
    val onSetChannelHidden: (channelId: String, hidden: Boolean) -> Unit,
    val onRenameChannel: (channelId: String, newName: String) -> Unit,
    val onMoveChannel: (channelId: String, delta: Int) -> Unit,
    val onMoveChannelToGroup: (channelId: String, group: String) -> Unit,
    val onCustomGroup: (channelId: String, groupName: String) -> Unit,
    val onChooseEpg: (channelId: String) -> Unit,
    val onEditNames: () -> Unit,
)

private sealed interface Overlay {
    data class ChannelActions(val channel: ManagerChannel) : Overlay
    data class RenameChannel(val channel: ManagerChannel) : Overlay
    data class MoveChannel(val channel: ManagerChannel) : Overlay
    data class CustomGroup(val channel: ManagerChannel) : Overlay
    data class RenameGroup(val group: String) : Overlay
    data class SortGroup(val group: String) : Overlay
}

/** Groups on the left; the selected group's channels on the right. Selecting a row opens its actions. */
@Composable
fun ChannelManagerScreen(state: ChannelManagerState, callbacks: ChannelManagerCallbacks, modifier: Modifier = Modifier) {
    val colors = LocalGuideColors.current
    var overlay by remember { mutableStateOf<Overlay?>(null) }
    val selected = state.groups.firstOrNull { it.name == state.selectedGroup }

    Row(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            Modifier.width(300.dp).fillMaxHeight().background(colors.channelColumn).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Channels", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = callbacks.onBack) { Text("Back") }
                OutlinedButton(onClick = callbacks.onEditNames) { Text("Edit names") }
            }
            if (state.syncing) Text("Updating playlists", fontSize = 12.sp, color = colors.stale)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(state.groups, key = { it.name }) { g ->
                    ListRow(
                        title = g.name,
                        subtitle = "${g.channelCount} channels",
                        marker = if (g.hidden) "Hidden" else null,
                        selected = g.name == state.selectedGroup,
                    ) { callbacks.onSelectGroup(g.name) }
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 24.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (selected == null) {
                Text("No channels yet. Add a playlist first.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(selected.name, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { overlay = Overlay.RenameGroup(selected.name) }) { Text("Rename") }
                    OutlinedButton(onClick = { callbacks.onSetGroupHidden(selected.name, !selected.hidden) }) {
                        Text(if (selected.hidden) "Show group" else "Hide group")
                    }
                    OutlinedButton(onClick = { overlay = Overlay.SortGroup(selected.name) }) { Text("Sort by") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { callbacks.onMoveGroup(selected.name, -1) }) { Text("Move up") }
                    OutlinedButton(onClick = { callbacks.onMoveGroup(selected.name, 1) }) { Text("Move down") }
                }
                LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.channels, key = { it.id }) { c ->
                        ListRow(
                            title = listOfNotNull(c.number, c.name).joinToString("  "),
                            subtitle = c.epgChannelId?.let { "EPG: $it" } ?: "No EPG",
                            marker = if (c.hidden) "Hidden" else null,
                        ) { overlay = Overlay.ChannelActions(c) }
                    }
                }
            }
        }
    }

    when (val o = overlay) {
        null -> Unit
        is Overlay.ChannelActions -> {
            val c = o.channel
            MenuDialog(
                title = c.name,
                choices = listOf(
                    MenuItem(if (c.hidden) "Show channel" else "Hide channel") { callbacks.onSetChannelHidden(c.id, !c.hidden) },
                    MenuItem("Rename") { overlay = Overlay.RenameChannel(c) },
                    MenuItem("Move up") { callbacks.onMoveChannel(c.id, -1) },
                    MenuItem("Move down") { callbacks.onMoveChannel(c.id, 1) },
                    MenuItem("Move") { overlay = Overlay.MoveChannel(c) },
                    MenuItem("Custom group") { overlay = Overlay.CustomGroup(c) },
                    MenuItem("Choose EPG channel") { callbacks.onChooseEpg(c.id) },
                ),
                onDismiss = { overlay = null },
            )
        }
        is Overlay.RenameChannel -> TextPromptDialog(
            title = "Rename", label = "Channel name (blank restores the provider's name)", initial = o.channel.name, confirm = "Save",
            onConfirm = { callbacks.onRenameChannel(o.channel.id, it) }, onDismiss = { overlay = null },
        )
        is Overlay.MoveChannel -> MenuDialog(
            title = "Move to group",
            choices = state.groups.map { g -> MenuItem(g.name) { callbacks.onMoveChannelToGroup(o.channel.id, g.name) } },
            onDismiss = { overlay = null },
        )
        is Overlay.CustomGroup -> TextPromptDialog(
            title = "Custom group", label = "Group name", initial = "", confirm = "Add",
            onConfirm = { if (it.isNotEmpty()) callbacks.onCustomGroup(o.channel.id, it) }, onDismiss = { overlay = null },
        )
        is Overlay.RenameGroup -> TextPromptDialog(
            title = "Rename", label = "Group name", initial = o.group, confirm = "Save",
            onConfirm = { if (it.isNotEmpty()) callbacks.onRenameGroup(o.group, it) }, onDismiss = { overlay = null },
        )
        is Overlay.SortGroup -> MenuDialog(
            title = "Sort by",
            choices = GroupSort.entries.map { s -> MenuItem(s.label) { callbacks.onSortGroup(o.group, s) } },
            onDismiss = { overlay = null },
        )
    }
}
