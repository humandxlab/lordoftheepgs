package com.lordoftheepgs.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import com.lordoftheepgs.core.model.AppSettings
import com.lordoftheepgs.core.model.BufferSize
import com.lordoftheepgs.core.model.ClockFormat
import com.lordoftheepgs.core.model.LogoStyle
import com.lordoftheepgs.core.model.OpenOn
import com.lordoftheepgs.core.model.ParentalLock
import com.lordoftheepgs.core.model.RemoteAction

/** One saved playlist as listed in settings. [status] and [lastUpdated] are display text. */
data class PlaylistRow(
    val id: String,
    val name: String,
    val type: String,
    val status: String,
    val lastUpdated: String,
    val channelCount: Int,
)

enum class SettingsCategory(val label: String) {
    Playlists("Playlists"),
    TvGuide("TV Guide"),
    Playback("Playback"),
    Parental("Parental control"),
    Remote("Remote buttons"),
    Backup("Backup and restore"),
    About("About"),
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    playlists: List<PlaylistRow>,
    onChange: (AppSettings) -> Unit,
    onAddPlaylist: () -> Unit,
    onUpdateEpg: (playlistId: String) -> Unit,
    onRemovePlaylist: (playlistId: String) -> Unit,
    onOpenWizard: () -> Unit,
    onOpenRules: () -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var category by remember { mutableStateOf(SettingsCategory.Playlists) }
    Row(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            Modifier.width(280.dp).fillMaxHeight().background(LocalGuideColors.current.channelColumn).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Settings", fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 12.dp))
            SettingsCategory.entries.forEach { c ->
                CategoryItem(c.label, selected = c == category, onClick = { category = c })
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 32.dp, vertical = 24.dp)) {
            when (category) {
                SettingsCategory.Playlists -> PlaylistsPane(playlists, onAddPlaylist, onUpdateEpg, onRemovePlaylist, onOpenWizard, onOpenRules)
                SettingsCategory.TvGuide -> GuidePane(settings, onChange)
                SettingsCategory.Playback -> PlaybackPane(settings, onChange)
                SettingsCategory.Parental -> ParentalPane(settings, onChange)
                SettingsCategory.Remote -> RemotePane(settings, onChange)
                SettingsCategory.Backup -> BackupPane(onBackup, onRestore)
                SettingsCategory.About -> AboutPane(settings, onChange)
            }
        }
    }
}

@Composable
private fun CategoryItem(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalGuideColors.current
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(48.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) colors.cell else MaterialTheme.colorScheme.background.copy(alpha = 0f),
            focusedContainerColor = colors.focusedCell,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
        }
    }
}

/** Full-width focusable row: title and optional summary on the left, current value on the right. */
@Composable
private fun SettingRow(title: String, value: String?, summary: String? = null, onClick: () -> Unit) {
    val colors = LocalGuideColors.current
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(containerColor = colors.cell, focusedContainerColor = colors.focusedCell),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                if (summary != null) Text(summary, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (value != null) Text(value, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, summary: String? = null, onToggle: (Boolean) -> Unit) {
    SettingRow(title, if (checked) "On" else "Off", summary) { onToggle(!checked) }
}

/** Cycles to the next choice on click, wrapping around. */
@Composable
private fun <T> ChoiceRow(title: String, current: T, choices: List<T>, label: (T) -> String, summary: String? = null, onPick: (T) -> Unit) {
    SettingRow(title, label(current), summary) {
        val i = choices.indexOf(current)
        onPick(choices[(i + 1) % choices.size])
    }
}

@Composable
private fun Pane(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
private fun PlaylistsPane(
    playlists: List<PlaylistRow>,
    onAdd: () -> Unit,
    onUpdateEpg: (String) -> Unit,
    onRemove: (String) -> Unit,
    onWizard: () -> Unit,
    onRules: () -> Unit,
) {
    val colors = LocalGuideColors.current
    var confirmRemove by remember { mutableStateOf<String?>(null) }
    Pane("Playlists") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onAdd) { Text("Add playlist") }
            OutlinedButton(onClick = onWizard) { Text("Setup wizard") }
            OutlinedButton(onClick = onRules) { Text("Rules") }
        }
        if (playlists.isEmpty()) {
            Text("No playlists yet. Add one to get channels.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(playlists, key = { it.id }) { p ->
                Column(
                    Modifier.fillMaxWidth().background(colors.cell, RoundedCornerShape(8.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(p.name, Modifier.weight(1f), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(p.type, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${p.channelCount} channels", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("${p.status} · Updated ${p.lastUpdated}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { onUpdateEpg(p.id) }) { Text("Update EPG") }
                        if (confirmRemove == p.id) {
                            OutlinedButton(onClick = { confirmRemove = null; onRemove(p.id) }) { Text("Confirm remove") }
                            OutlinedButton(onClick = { confirmRemove = null }) { Text("Cancel") }
                        } else {
                            OutlinedButton(onClick = { confirmRemove = p.id }) { Text("Remove") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuidePane(s: AppSettings, onChange: (AppSettings) -> Unit) {
    Pane("TV Guide") {
        ChoiceRow("Update EPG every", s.refreshIntervalHours, AppSettings.REFRESH_CHOICES, { "$it hours" }) { onChange(s.copy(refreshIntervalHours = it)) }
        ChoiceRow("Time format", s.clockFormat, ClockFormat.entries, { if (it == ClockFormat.Hours12) "12-hour" else "24-hour" }) { onChange(s.copy(clockFormat = it)) }
        ChoiceRow("Hours visible", s.guideHoursVisible, AppSettings.GUIDE_HOURS_CHOICES, { "$it hours" }) { onChange(s.copy(guideHoursVisible = it)) }
        ToggleRow("Show channel numbers", s.showChannelNumbers) { onChange(s.copy(showChannelNumbers = it)) }
        ChoiceRow(
            "Logo style", s.logoStyle, LogoStyle.entries,
            { when (it) { LogoStyle.Plain -> "Plain"; LogoStyle.LightPlate -> "Light plate"; LogoStyle.Inverted -> "Inverted"; LogoStyle.Auto -> "Auto" } },
            summary = "How channel logos sit on dark tiles",
        ) { onChange(s.copy(logoStyle = it)) }
        ChoiceRow("Open on", s.openOn, OpenOn.entries, { if (it == OpenOn.TvGuide) "TV Guide" else "Last channel" }) { onChange(s.copy(openOn = it)) }
        ToggleRow("Start on boot", s.startOnBoot) { onChange(s.copy(startOnBoot = it)) }
    }
}

@Composable
private fun PlaybackPane(s: AppSettings, onChange: (AppSettings) -> Unit) {
    val packages = listOf<String?>(null, "org.videolan.vlc", "com.mxtech.videoplayer.ad")
    Pane("Playback") {
        ChoiceRow("Buffer size", s.bufferSize, BufferSize.entries, { it.name }, summary = "Small starts faster, Large rides out a weak connection") { onChange(s.copy(bufferSize = it)) }
        ToggleRow("Match frame rate", s.autoFrameRate, summary = "Switch the display to the stream's frame rate") { onChange(s.copy(autoFrameRate = it)) }
        ChoiceRow("Sleep timer default", s.sleepTimerDefaultMinutes, AppSettings.SLEEP_CHOICES, { "$it min" }) { onChange(s.copy(sleepTimerDefaultMinutes = it)) }
        val choices = if (s.externalPlayerPackage in packages) packages else packages + s.externalPlayerPackage
        ChoiceRow(
            "External player", s.externalPlayerPackage, choices,
            { when (it) { null -> "Built-in"; "org.videolan.vlc" -> "VLC"; "com.mxtech.videoplayer.ad" -> "MX Player"; else -> it } },
        ) { onChange(s.copy(externalPlayerPackage = it)) }
    }
}

private enum class PinStage { Idle, Verify, Enter, Confirm }

@Composable
private fun ParentalPane(s: AppSettings, onChange: (AppSettings) -> Unit) {
    var stage by remember { mutableStateOf(PinStage.Idle) }
    var first by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val lock = s.parentalLock
    Pane("Parental control") {
        if (stage != PinStage.Idle) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val title = when (stage) {
                    PinStage.Verify -> "Enter current PIN"
                    PinStage.Enter -> "Enter new PIN"
                    else -> "Enter new PIN again"
                }
                PinPad(title = title, onDone = { pin ->
                    error = null
                    when (stage) {
                        PinStage.Verify -> if (lock?.verify(pin) == true) stage = PinStage.Enter else { error = "Wrong PIN"; stage = PinStage.Idle }
                        PinStage.Enter -> { first = pin; stage = PinStage.Confirm }
                        PinStage.Confirm -> {
                            if (pin == first) onChange(s.copy(parentalLock = ParentalLock.create(pin))) else error = "PINs did not match"
                            first = ""
                            stage = PinStage.Idle
                        }
                        PinStage.Idle -> Unit
                    }
                })
                OutlinedButton(onClick = { stage = PinStage.Idle; first = "" }) { Text("Cancel") }
            }
        } else {
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            SettingRow(
                if (lock == null) "Set PIN" else "Change PIN", if (lock == null) "Not set" else "Set",
                summary = "A 4-digit PIN protects locked groups and settings",
            ) { stage = if (lock == null) PinStage.Enter else PinStage.Verify }
            ToggleRow("Hide adult content", s.hideAdultContent) { onChange(s.copy(hideAdultContent = it)) }
            if (lock == null) {
                Text("Set a PIN to lock groups.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text("Locked groups", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                if (s.lockedGroups.isEmpty()) {
                    Text("No groups locked. Lock a group from the channel list.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(s.lockedGroups.sorted(), key = { it }) { g ->
                        SettingRow(g, "Unlock") { onChange(s.copy(lockedGroups = s.lockedGroups - g)) }
                    }
                }
            }
        }
    }
}

private fun RemoteAction.label(): String = when (this) {
    RemoteAction.ChannelUp -> "Channel up"
    RemoteAction.ChannelDown -> "Channel down"
    RemoteAction.Guide -> "TV Guide"
    RemoteAction.LastChannel -> "Last channel"
    RemoteAction.Favorites -> "Favorites"
    RemoteAction.Search -> "Search"
    RemoteAction.Record -> "Record"
    RemoteAction.Multiview -> "Multiview"
    RemoteAction.None -> "Default"
}

@Composable
private fun RemotePane(s: AppSettings, onChange: (AppSettings) -> Unit) {
    Pane("Remote buttons") {
        Text("Choose what each button does. Default keeps the standard behaviour.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AppSettings.REMAPPABLE_BUTTONS, key = { it }) { button ->
                ChoiceRow(button, s.remoteMapping[button] ?: RemoteAction.None, RemoteAction.entries, { it.label() }) { pick ->
                    onChange(s.copy(remoteMapping = if (pick == RemoteAction.None) s.remoteMapping - button else s.remoteMapping + (button to pick)))
                }
            }
        }
    }
}

@Composable
private fun BackupPane(onBackup: () -> Unit, onRestore: () -> Unit) {
    Pane("Backup and restore") {
        Text("Save playlists, rules, favorites and settings to a file, or load them back.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        SettingRow("Back up", null, summary = "Write a backup file", onClick = onBackup)
        SettingRow("Restore", null, summary = "Load a backup file", onClick = onRestore)
    }
}

@Composable
private fun AboutPane(s: AppSettings, onChange: (AppSettings) -> Unit) {
    Pane("About") {
        ToggleRow("Check for updates", s.updateCheck) { onChange(s.copy(updateCheck = it)) }
        Text("Lord of the EPGs", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
    }
}
