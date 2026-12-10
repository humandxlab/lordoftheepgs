@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.lordoftheepgs.feature.settings

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.GlassDialog
import com.lordoftheepgs.core.designsystem.LocalGuideColors
import com.lordoftheepgs.core.designsystem.LotButton
import com.lordoftheepgs.core.designsystem.LotFocus
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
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
    Appearance("Appearance"),
    Playback("Playback"),
    Channels("Channels"),
    Recordings("Recordings"),
    Parental("Parental control"),
    Remote("Remote buttons"),
    Backup("Backup and restore"),
    About("About"),
}

/** A small list shown over the screen: pick one option. */
private class ChoiceSpec(val title: String, val options: List<String>, val selected: Int, val onPick: (Int) -> Unit)

private class OverlayHost(val showChoice: (ChoiceSpec) -> Unit)

private val LocalOverlay = compositionLocalOf<OverlayHost> { error("no overlay host") }

/**
 * tvOS-style settings: a category list on the left, rows for the focused category on the right.
 * Hosted inside the app shell, which applies the safe area.
 */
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
    onOpenChannels: () -> Unit = {},
    onEditPlaylist: (String) -> Unit = {},
    onRecordingStorage: () -> Unit = {},
    recordingStorageLabel: String? = null,
    onReminders: () -> Unit = {},
    onProblemReport: () -> Unit = {},
    onCheckUpdates: () -> Unit = {},
    appVersion: String? = null,
    onOpenSports: () -> Unit = {},
    onOpenFollowed: () -> Unit = {},
) {
    var category by remember { mutableStateOf(SettingsCategory.Playlists) }
    var choice by remember { mutableStateOf<ChoiceSpec?>(null) }
    val host = remember { OverlayHost { choice = it } }
    val firstCategory = remember { FocusRequester() }
    var listFocused by remember { mutableStateOf(false) }
    // One early request can fail before the list is laid out and leave focus nowhere; keep asking briefly.
    LaunchedEffect(Unit) {
        repeat(40) {
            if (listFocused) return@LaunchedEffect
            runCatching { firstCategory.requestFocus() }
            kotlinx.coroutines.delay(30)
        }
    }

    CompositionLocalProvider(LocalOverlay provides host) {
        Row(modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(LotSpace.xl)) {
            LazyColumn(
                Modifier.width(280.dp).fillMaxHeight().focusRestorer(firstCategory)
                    .onFocusChanged { if (it.hasFocus) listFocused = true },
                verticalArrangement = Arrangement.spacedBy(LotSpace.xs),
                // The bottom padding keeps the last category (About) clear of the overscan band when it's focused.
                contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 12.dp, bottom = 56.dp)
) {
                items(SettingsCategory.entries, key = { it.name }) { c ->
                    CategoryItem(
                        label = c.label,
                        selected = c == category,
                        onFocused = { category = c },
                        modifier = if (c == SettingsCategory.entries.first()) Modifier.focusRequester(firstCategory) else Modifier,
                    )
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                when (category) {
                    SettingsCategory.Playlists -> PlaylistsPane(playlists, onAddPlaylist, onEditPlaylist, onUpdateEpg, onRemovePlaylist, onOpenWizard, onOpenRules)
                    SettingsCategory.TvGuide -> GuidePane(settings, onChange, onOpenSports)
                    SettingsCategory.Appearance -> AppearancePane(settings, onChange)
                    SettingsCategory.Playback -> PlaybackPane(settings, onChange)
                    SettingsCategory.Channels -> ChannelsPane(onOpenChannels)
                    SettingsCategory.Recordings -> RecordingsPane(onRecordingStorage, recordingStorageLabel, onReminders, onOpenFollowed)
                    SettingsCategory.Parental -> ParentalPane(settings, onChange)
                    SettingsCategory.Remote -> RemotePane(settings, onChange)
                    SettingsCategory.Backup -> BackupPane(onBackup, onRestore)
                    SettingsCategory.About -> AboutPane(settings, onChange, appVersion, onCheckUpdates, onProblemReport)
                }
            }
        }
        val spec = choice
        if (spec != null) ChoiceDialog(spec, onDismiss = { choice = null })
    }
}

@Composable
private fun ChoiceDialog(spec: ChoiceSpec, onDismiss: () -> Unit) {
    val selected = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { selected.requestFocus() } }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        GlassDialog(title = spec.title, width = 420.dp) {
            LazyColumn(
                Modifier.height((spec.options.size.coerceAtMost(6) * 56 + 24).dp).focusRestorer(selected),
                verticalArrangement = Arrangement.spacedBy(LotSpace.s), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp)
) {
                itemsIndexedCompat(spec.options) { i, label ->
                    LotButton(
                        label,
                        { spec.onPick(i); onDismiss() },
                        Modifier.fillMaxWidth().let { if (i == spec.selected) it.focusRequester(selected) else it },
                        primary = i == spec.selected,
                    )
                }
            }
            LotButton("Cancel", onDismiss, Modifier.fillMaxWidth())
        }
    }
}

private inline fun <T> LazyListScope.itemsIndexedCompat(list: List<T>, crossinline content: @Composable (Int, T) -> Unit) {
    itemsIndexed(list, key = { i, _ -> i }) { i, t -> content(i, t) }
}

@Composable
private fun CategoryItem(label: String, selected: Boolean, onFocused: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalGuideColors.current
    Surface(
        onClick = onFocused,
        modifier = modifier.fillMaxWidth().height(48.dp).onFocusChanged { if (it.hasFocus) onFocused() },
        shape = ClickableSurfaceDefaults.shape(LotShape.Card),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) LotSurface.Ink.copy(alpha = 0.08f) else Color.Transparent,
            contentColor = if (selected) LotSurface.TextPrimary else LotSurface.TextSecondary,
            focusedContainerColor = colors.focusedCell,
            focusedContentColor = LotSurface.OnFocused,
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border.None,
            focusedBorder = Border(BorderStroke(LotFocus.BorderWidth, LotFocus.Border), shape = LotShape.Card),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = LotFocus.CellScale),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = LotSpace.l), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = if (selected) LotType.BodyStrong else LotType.Body, maxLines = 1)
        }
    }
}

/** 64dp row: title (and optional quiet summary) left, value right in secondary, then a chevron or check. */
@Composable
private fun SettingRow(
    title: String,
    value: String?,
    summary: String? = null,
    trailing: String? = "›",
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val colors = LocalGuideColors.current
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier.fillMaxWidth().height(64.dp),
        shape = ClickableSurfaceDefaults.shape(LotShape.Card),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = LotSurface.Ink.copy(alpha = 0.06f),
            contentColor = LotSurface.TextPrimary,
            focusedContainerColor = colors.focusedCell,
            focusedContentColor = LotSurface.OnFocused,
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border.None,
            focusedBorder = Border(BorderStroke(LotFocus.BorderWidth, LotFocus.Border), shape = LotShape.Card),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = LotFocus.CellScale),
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = LotSpace.xl),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LotSpace.l),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Text(title, style = LotType.BodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (summary != null) Text(summary, style = LotType.Label, color = LotSurface.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (value != null) Text(value, style = LotType.Body, color = LotSurface.TextSecondary, maxLines = 1)
            if (trailing != null) Text(trailing, style = LotType.Headline, color = LotSurface.TextSecondary)
        }
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, summary: String? = null, onToggle: (Boolean) -> Unit) {
    SettingRow(title, if (checked) "On" else "Off", summary, trailing = if (checked) "✓" else null) { onToggle(!checked) }
}

/** Cycles to the next choice on click when there are few, otherwise opens a small list. */
@Composable
private fun <T> ChoiceRow(title: String, current: T, choices: List<T>, label: (T) -> String, summary: String? = null, onPick: (T) -> Unit) {
    val overlay = LocalOverlay.current
    SettingRow(title, label(current), summary) {
        val i = choices.indexOf(current)
        if (choices.size <= 4) {
            onPick(choices[(i + 1) % choices.size])
        } else {
            overlay.showChoice(ChoiceSpec(title, choices.map(label), i) { onPick(choices[it]) })
        }
    }
}

@Composable
private fun Pane(title: String, content: LazyListScope.() -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(LotSpace.m)) {
        Text(title, style = LotType.Title, color = LotSurface.TextPrimary)
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f).focusRestorer(),
            verticalArrangement = Arrangement.spacedBy(LotSpace.s),
            // Extra room at the end so the last row scrolls fully into view, clear of the screen edge.
            contentPadding = androidx.compose.foundation.layout.PaddingValues(top = LotSpace.s, bottom = 56.dp),
            content = content,
        )
    }
}

private fun LazyListScope.note(key: String, text: String) {
    item(key = key) { Text(text, style = LotType.Body, color = LotSurface.TextSecondary) }
}

private sealed interface PlaylistDialog {
    val id: String
    data class Actions(override val id: String) : PlaylistDialog
    data class ConfirmRemove(override val id: String) : PlaylistDialog
}

@Composable
private fun PlaylistsPane(
    playlists: List<PlaylistRow>,
    onAdd: () -> Unit,
    onEdit: (String) -> Unit,
    onUpdateEpg: (String) -> Unit,
    onRemove: (String) -> Unit,
    onWizard: () -> Unit,
    onRules: () -> Unit,
) {
    var dialog by remember { mutableStateOf<PlaylistDialog?>(null) }
    Pane("Playlists") {
        item(key = "add") { SettingRow("Add playlist", null, onClick = onAdd) }
        if (playlists.isEmpty()) note("empty", "No playlists yet. Add one to get channels.")
        items(playlists, key = { "p:${it.id}" }) { p ->
            SettingRow(
                title = p.name,
                value = null,
                summary = "${p.type} · ${p.channelCount} channels · ${p.status}",
                // OK shows every action plainly (no hidden long press): Edit, Update EPG, Remove.
                onLongClick = { dialog = PlaylistDialog.Actions(p.id) },
                onClick = { dialog = PlaylistDialog.Actions(p.id) },
            )
        }
        item(key = "wizard") { SettingRow("EPG Wizard", null, summary = "Tidy your channels and TV Guide step by step", onClick = onWizard) }
        item(key = "rules") { SettingRow("Rules", null, summary = "How channels are matched and sorted", onClick = onRules) }
    }
    val d = dialog
    if (d != null) {
        val row = playlists.firstOrNull { it.id == d.id }
        val first = remember(d) { FocusRequester() }
        LaunchedEffect(d) { runCatching { first.requestFocus() } }
        Dialog(onDismissRequest = { dialog = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            when (d) {
                is PlaylistDialog.Actions -> GlassDialog(title = row?.name ?: "Playlist", body = row?.let { "Updated ${it.lastUpdated}" }) {
                    LotButton("Edit", { dialog = null; onEdit(d.id) }, Modifier.fillMaxWidth().focusRequester(first), primary = true)
                    LotButton("Update EPG", { dialog = null; onUpdateEpg(d.id) }, Modifier.fillMaxWidth())
                    LotButton("Remove playlist", { dialog = PlaylistDialog.ConfirmRemove(d.id) }, Modifier.fillMaxWidth())
                    LotButton("Cancel", { dialog = null }, Modifier.fillMaxWidth())
                }
                is PlaylistDialog.ConfirmRemove -> GlassDialog(
                    title = "Remove ${row?.name ?: "playlist"}?",
                    body = "Its channels and TV Guide are deleted from this TV.",
                ) {
                    LotButton("Cancel", { dialog = null }, Modifier.fillMaxWidth().focusRequester(first), primary = true)
                    LotButton("Remove", { dialog = null; onRemove(d.id) }, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun GuidePane(s: AppSettings, onChange: (AppSettings) -> Unit, onSports: () -> Unit) {
    Pane("TV Guide") {
        item(key = "refresh") { ChoiceRow("Update EPG every", s.refreshIntervalHours, AppSettings.REFRESH_CHOICES, { "$it hours" }) { onChange(s.copy(refreshIntervalHours = it)) } }
        item(key = "clock") { ChoiceRow("Time format", s.clockFormat, ClockFormat.entries, { if (it == ClockFormat.Hours12) "12-hour" else "24-hour" }) { onChange(s.copy(clockFormat = it)) } }
        item(key = "hours") { ChoiceRow("Hours visible", s.guideHoursVisible, AppSettings.GUIDE_HOURS_CHOICES, { "$it hours" }) { onChange(s.copy(guideHoursVisible = it)) } }
        item(key = "numbers") { ToggleRow("Show channel numbers", s.showChannelNumbers) { onChange(s.copy(showChannelNumbers = it)) } }
        item(key = "logos") { ToggleRow("Show channel logos", s.showLogos, summary = "Off shows each channel's initials") { onChange(s.copy(showLogos = it)) } }
        item(key = "logo") {
            ChoiceRow(
                "Logo style", s.logoStyle, LogoStyle.entries,
                { when (it) { LogoStyle.Plain -> "Plain"; LogoStyle.LightPlate -> "Light plate"; LogoStyle.Inverted -> "Inverted"; LogoStyle.Auto -> "Auto (fix dark or light logos)" } },
                summary = "Auto flips black logos on dark themes and white logos on light themes",
            ) { onChange(s.copy(logoStyle = it)) }
        }
        item(key = "view") { ChoiceRow("Guide opens on", s.defaultView, com.lordoftheepgs.core.model.DefaultGuideView.entries, { it.label }) { onChange(s.copy(defaultView = it)) } }
        item(key = "density") {
            ChoiceRow("Row size", s.guideDensity, com.lordoftheepgs.core.model.GuideDensity.entries, { when (it) { com.lordoftheepgs.core.model.GuideDensity.Compact -> "Compact (more channels)"; com.lordoftheepgs.core.model.GuideDensity.Regular -> "Regular"; com.lordoftheepgs.core.model.GuideDensity.Large -> "Large (easier to read)" } }) { onChange(s.copy(guideDensity = it)) }
        }
        item(key = "preview") { ToggleRow("Preview in TV Guide", s.guidePreview, summary = "A small live picture above the guide") { onChange(s.copy(guidePreview = it)) } }
        item(key = "okPreview") {
            ToggleRow("OK plays in the preview first", s.guideOkPreviewsFirst, summary = "Press OK again for full screen") { onChange(s.copy(guideOkPreviewsFirst = it)) }
        }
        item(key = "collapse") { ToggleRow("Combine SD, HD and 4K", s.collapseQualityVariants, summary = "One row per channel, best quality first") { onChange(s.copy(collapseQualityVariants = it)) } }
        item(key = "sports") { SettingRow("Sports", null, summary = "Live and upcoming games, your teams first", onClick = onSports) }
        item(key = "openOn") { ChoiceRow("Open on", s.openOn, OpenOn.entries, { if (it == OpenOn.TvGuide) "TV Guide" else "Last channel" }) { onChange(s.copy(openOn = it)) } }
        item(key = "boot") { ToggleRow("Start on boot", s.startOnBoot) { onChange(s.copy(startOnBoot = it)) } }
    }
}

private val BackgroundNames = listOf("Aubergine", "Black", "Graphite", "Navy", "Deep teal", "Plum", "Slate", "Lavender white", "Cloud white", "White")
private val AccentNames = listOf("Purple", "Orchid", "Teal", "Sky blue", "Pink", "Rose", "Cyan", "Lilac", "Sea green", "Periwinkle")

@Composable
private fun AppearancePane(s: AppSettings, onChange: (AppSettings) -> Unit) {
    val themes = com.lordoftheepgs.core.designsystem.Palettes.themes
    val parts = s.customColors.split(',')
    val bgs = com.lordoftheepgs.core.designsystem.Palettes.customBackgrounds.map { com.lordoftheepgs.core.designsystem.Palettes.toHex(it) }
    val accents = com.lordoftheepgs.core.designsystem.Palettes.customAccents.map { com.lordoftheepgs.core.designsystem.Palettes.toHex(it) }
    val bg = parts.getOrNull(0)?.uppercase()?.takeIf { it in bgs } ?: bgs.first()
    val ac = parts.getOrNull(1)?.uppercase()?.takeIf { it in accents } ?: accents.first()
    Pane("Appearance") {
        item(key = "theme") {
            ChoiceRow("Colour theme", s.theme, themes.map { it.id }, { id -> themes.firstOrNull { it.id == id }?.label ?: id },
                summary = "Every theme is checked for readable contrast") { onChange(s.copy(theme = it)) }
        }
        item(key = "customBg") {
            ChoiceRow("Custom background", bg, bgs, { hex -> BackgroundNames.getOrNull(bgs.indexOf(hex)) ?: hex }, summary = "Used by the Custom theme") {
                onChange(s.copy(theme = "custom", customColors = "$it,$ac"))
            }
        }
        item(key = "customAccent") {
            ChoiceRow("Custom accent", ac, accents, { hex -> AccentNames.getOrNull(accents.indexOf(hex)) ?: hex }, summary = "Adjusted automatically so focus and text stay easy to see") {
                onChange(s.copy(theme = "custom", customColors = "$bg,$it"))
            }
        }
        item(key = "font") { ChoiceRow("Text size", s.fontScale, AppSettings.FONT_SCALE_CHOICES, { fontLabel(it) }) { onChange(s.copy(fontScale = it)) } }
        item(key = "logosA") { ToggleRow("Show channel logos", s.showLogos, summary = "Off shows each channel's initials") { onChange(s.copy(showLogos = it)) } }
    }
}

@Composable
private fun PlaybackPane(s: AppSettings, onChange: (AppSettings) -> Unit) {
    val packages = listOf<String?>(null, "org.videolan.vlc", "com.mxtech.videoplayer.ad")
    Pane("Playback") {
        item(key = "buffer") { ChoiceRow("Buffer size", s.bufferSize, BufferSize.entries, { it.name }, summary = "Small starts faster, Large rides out a weak connection") { onChange(s.copy(bufferSize = it)) } }
        item(key = "captions") { ToggleRow("Captions", s.captionsOn, summary = "Press Down twice while watching to switch them") { onChange(s.copy(captionsOn = it)) } }
        item(key = "described") { ToggleRow("Prefer described video", s.preferDescribedAudio, summary = "Use the audio description track when a channel has one") { onChange(s.copy(preferDescribedAudio = it)) } }
        item(key = "afr") { ToggleRow("Match frame rate", s.autoFrameRate, summary = "Switch the display to the stream's frame rate") { onChange(s.copy(autoFrameRate = it)) } }
        item(key = "sleep") { ChoiceRow("Sleep timer default", s.sleepTimerDefaultMinutes, AppSettings.SLEEP_CHOICES, { "$it min" }) { onChange(s.copy(sleepTimerDefaultMinutes = it)) } }
        item(key = "player") {
            val choices = if (s.externalPlayerPackage in packages) packages else packages + s.externalPlayerPackage
            ChoiceRow(
                "External player", s.externalPlayerPackage, choices,
                { when (it) { null -> "Built-in"; "org.videolan.vlc" -> "VLC"; "com.mxtech.videoplayer.ad" -> "MX Player"; else -> it } },
            ) { onChange(s.copy(externalPlayerPackage = it)) }
        }
    }
}

@Composable
private fun ChannelsPane(onOpenChannels: () -> Unit) {
    Pane("Channels") {
        item(key = "channels") { SettingRow("Channels and groups", null, summary = "Hide, reorder and rename", onClick = onOpenChannels) }
    }
}

@Composable
private fun RecordingsPane(onStorage: () -> Unit, storageLabel: String?, onReminders: () -> Unit, onFollowed: () -> Unit) {
    Pane("Recordings") {
        item(key = "storage") { SettingRow("Recording storage", storageLabel, summary = "Where recordings are saved", onClick = onStorage) }
        item(key = "reminders") { SettingRow("Reminders", null, summary = "Programmes you asked to be reminded about", onClick = onReminders) }
        item(key = "followed") { SettingRow("Followed shows", null, summary = "Shows you follow: flag, remind or record every airing", onClick = onFollowed) }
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
            item(key = "pin") {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(LotSpace.m)) {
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
                    LotButton("Cancel", { stage = PinStage.Idle; first = "" })
                }
            }
        } else {
            error?.let { msg -> item(key = "error") { Text(msg, style = LotType.Body, color = MaterialTheme.colorScheme.error) } }
            item(key = "setPin") {
                SettingRow(
                    if (lock == null) "Set PIN" else "Change PIN", if (lock == null) "Not set" else "Set",
                    summary = "A 4-digit PIN protects locked groups and settings",
                ) { stage = if (lock == null) PinStage.Enter else PinStage.Verify }
            }
            item(key = "adult") { ToggleRow("Hide adult content", s.hideAdultContent) { onChange(s.copy(hideAdultContent = it)) } }
            if (lock == null) {
                note("noLock", "Set a PIN to lock groups.")
            } else {
                item(key = "lockedHeader") { Text("Locked groups", style = LotType.Headline, color = LotSurface.TextPrimary, modifier = Modifier.padding(top = LotSpace.s)) }
                if (s.lockedGroups.isEmpty()) note("noGroups", "No groups locked. Lock a group from the channel list.")
                items(s.lockedGroups.sorted(), key = { "g:$it" }) { g ->
                    SettingRow(g, "Unlock", trailing = null) { onChange(s.copy(lockedGroups = s.lockedGroups - g)) }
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
        note("help", "Choose what each button does. Default keeps the standard behaviour.")
        items(AppSettings.REMAPPABLE_BUTTONS, key = { "b:$it" }) { button ->
            ChoiceRow(button, s.remoteMapping[button] ?: RemoteAction.None, RemoteAction.entries, { it.label() }) { pick ->
                onChange(s.copy(remoteMapping = if (pick == RemoteAction.None) s.remoteMapping - button else s.remoteMapping + (button to pick)))
            }
        }
    }
}

@Composable
private fun BackupPane(onBackup: () -> Unit, onRestore: () -> Unit) {
    Pane("Backup and restore") {
        note("help", "Save playlists, rules, favorites and settings to a file, or load them back.")
        item(key = "backup") { SettingRow("Back up", null, summary = "Write a backup file", onClick = onBackup) }
        item(key = "restore") { SettingRow("Restore", null, summary = "Load a backup file", onClick = onRestore) }
    }
}

@Composable
private fun AboutPane(s: AppSettings, onChange: (AppSettings) -> Unit, version: String?, onCheckUpdates: () -> Unit, onProblemReport: () -> Unit) {
    Pane("About") {
        item(key = "version") { SettingRow("MatriArch TV", version, trailing = null) {} }
        item(key = "autoUpdate") { ToggleRow("Check for updates automatically", s.updateCheck) { onChange(s.copy(updateCheck = it)) } }
        item(key = "checkNow") { SettingRow("Check for updates now", null, onClick = onCheckUpdates) }
        item(key = "report") { SettingRow("Problem report", null, summary = "See what went wrong last time", onClick = onProblemReport) }
        item(key = "privacy") {
            SettingRow(
                "Privacy", null,
                summary = "Your logins stay on this TV and go only to your provider. The EPG Wizard's optional helper sends channel and programme names (never logins) to text.pollinations.ai, or to the service you choose.",
                trailing = null,
            ) {}
        }
    }
}

private fun fontLabel(scale: Float): String {
    val name = when {
        scale < 0.95f -> "Small"
        scale < 1.05f -> "Standard"
        scale < 1.2f -> "Large"
        scale < 1.4f -> "Larger"
        else -> "Largest"
    }
    return "$name (${(scale * 100).toInt()}%)"
}
