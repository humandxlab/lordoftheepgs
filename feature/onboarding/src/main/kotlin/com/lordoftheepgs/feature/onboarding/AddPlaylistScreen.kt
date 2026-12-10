package com.lordoftheepgs.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LotButton
import com.lordoftheepgs.core.designsystem.LotButtonBase
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import java.io.File

private enum class PlaylistType(val label: String) {
    Xtream("Xtream Codes"),
    M3u("M3U URL"),
    Stalker("Stalker portal"),
    LocalFile("Local file"),
}

/**
 * Add playlist. Nothing is stored or sent here: the form goes out through [onSubmit].
 * [error] is a message from the caller (for example a rejected login); form problems show locally.
 * Fits 960x540dp without scrolling. Applies the safe area itself.
 */
@Composable
fun AddPlaylistScreen(
    onSubmit: (PlaylistForm) -> Unit,
    onPhoneSetup: () -> Unit,
    onCancel: () -> Unit,
    error: String?,
    modifier: Modifier = Modifier,
    /** Folders to browse for a local playlist file, usually `StorageRoots.list(context)`. The "Local file" choice needs some. */
    fileRoots: List<File> = emptyList(),
    /** Details to start from, such as ones sent from the phone that need fixing. */
    initial: PlaylistForm? = null,
) {
    val context = LocalContext.current
    var browsing by remember { mutableStateOf(false) }
    var pickedPath by remember { mutableStateOf("") }
    var pickedName by remember { mutableStateOf("") }
    var type by remember(initial) {
        mutableStateOf(
            when (initial) {
                is PlaylistForm.M3u -> PlaylistType.M3u
                is PlaylistForm.Stalker -> PlaylistType.Stalker
                is PlaylistForm.LocalFile -> PlaylistType.LocalFile
                else -> PlaylistType.Xtream
            },
        )
    }
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var url by remember(initial) {
        mutableStateOf(
            when (initial) {
                is PlaylistForm.Xtream -> initial.serverUrl
                is PlaylistForm.M3u -> initial.playlistUrl
                is PlaylistForm.Stalker -> initial.portalUrl
                else -> ""
            },
        )
    }
    var username by remember(initial) { mutableStateOf((initial as? PlaylistForm.Xtream)?.username.orEmpty()) }
    var password by remember(initial) { mutableStateOf((initial as? PlaylistForm.Xtream)?.password.orEmpty()) }
    var epgUrl by remember(initial) { mutableStateOf((initial as? PlaylistForm.M3u)?.epgUrl.orEmpty()) }
    var mac by remember(initial) { mutableStateOf((initial as? PlaylistForm.Stalker)?.mac.orEmpty()) }
    var localError by remember { mutableStateOf<String?>(null) }
    val pillFocus = remember { PlaylistType.entries.associateWith { FocusRequester() } }
    val primaryFocus = remember { FocusRequester() }

    // An empty name is fine: the playlist gets a friendly default such as "My M3U playlist".
    fun nameOr(kind: String, from: String) = name.trim().ifEmpty { PlaylistNames.suggest(kind, from) }
    fun build(): PlaylistForm = when (type) {
        PlaylistType.Xtream -> PlaylistForm.Xtream(nameOr("Xtream", url), url.trim(), username.trim(), password)
        PlaylistType.M3u -> PlaylistForm.M3u(nameOr("M3U", url), url.trim(), epgUrl.trim())
        PlaylistType.LocalFile -> PlaylistForm.LocalFile(name.trim().ifEmpty { pickedName.substringBeforeLast('.').ifEmpty { "Local file" } }, pickedPath)
        PlaylistType.Stalker -> PlaylistForm.Stalker(nameOr("Stalker", url), url.trim(), mac.trim())
    }

    fun submit() {
        val form = build()
        val problem = form.validate()
        localError = problem
        if (problem == null) onSubmit(form)
    }

    if (browsing) {
        FileBrowser(
            roots = fileRoots,
            extensions = setOf("m3u", "m3u8"),
            onPick = { file ->
                try {
                    pickedPath = LocalPlaylists.import(context, file).path
                    pickedName = file.name
                    if (name.isBlank()) name = file.nameWithoutExtension
                    localError = null
                } catch (e: java.io.IOException) {
                    localError = "That file couldn't be read."
                }
                browsing = false
            },
            onCancel = { browsing = false },
            modifier = modifier.padding(LotSpace.Safe),
        )
        return
    }

    LaunchedEffect(browsing) { runCatching { pillFocus.getValue(type).requestFocus() } }

    Column(
        modifier.fillMaxSize().padding(LotSpace.Safe),
        verticalArrangement = Arrangement.spacedBy(LotSpace.l),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(LotSpace.xs)) {
            Text("Add playlist", style = LotType.Title, color = LotSurface.TextPrimary)
            Text("Your login is stored only on this device and sent only to your provider.", style = LotType.Body, color = LotSurface.TextSecondary)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(LotSpace.m)) {
            PlaylistType.entries.forEach { t ->
                LotButtonBase(
                    onClick = { type = t; localError = null },
                    modifier = Modifier.focusRequester(pillFocus.getValue(t)),
                    primary = t == type,
                ) { Text(t.label, style = LotType.Label) }
            }
        }
        Column(
            Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(LotSpace.m),
        ) {
            androidx.compose.runtime.CompositionLocalProvider(LocalFormPrimary provides primaryFocus) {
            when (type) {
                PlaylistType.Xtream -> TwoColumns(
                    left = {
                        LabelledField("Name", name, { name = it }, hint = "Optional, such as Living room")
                        LabelledField("Server URL", url, { url = it }, keyboardType = KeyboardType.Uri, hint = "http://your-provider.com:8080")
                    },
                    right = {
                        LabelledField("Username", username, { username = it })
                        LabelledField("Password", password, { password = it }, masked = true, last = true, onDone = ::submit)
                    },
                )
                PlaylistType.M3u -> TwoColumns(
                    left = {
                        LabelledField("Name", name, { name = it }, hint = "Optional, such as Living room")
                        LabelledField("Playlist URL", url, { url = it }, keyboardType = KeyboardType.Uri, hint = "http://your-provider.com/playlist.m3u")
                    },
                    right = {
                        LabelledField("EPG URL (optional)", epgUrl, { epgUrl = it }, keyboardType = KeyboardType.Uri, last = true, onDone = ::submit)
                    },
                )
                PlaylistType.Stalker -> TwoColumns(
                    left = {
                        LabelledField("Name", name, { name = it }, hint = "Optional, such as Living room")
                        LabelledField("Portal URL", url, { url = it }, keyboardType = KeyboardType.Uri, hint = "http://your-provider.com/c/")
                    },
                    right = {
                        LabelledField("MAC address", mac, { mac = it }, hint = "00:1A:79:12:34:56", last = true, onDone = ::submit)
                    },
                )
                PlaylistType.LocalFile -> TwoColumns(
                    left = {
                        LabelledField("Name", name, { name = it }, hint = "Optional, such as Living room", last = true, onDone = ::submit)
                    },
                    right = {
                        Text(
                            if (pickedName.isEmpty()) "No file chosen yet." else "Chosen: $pickedName",
                            style = LotType.Body,
                            color = LotSurface.TextSecondary,
                        )
                        LotButton(
                            text = if (pickedName.isEmpty()) "Choose file" else "Choose a different file",
                            onClick = { browsing = true },
                        )
                        Text(
                            "The file is copied into the app, so it keeps working if you unplug the drive.",
                            style = LotType.Label,
                            color = LotSurface.TextSecondary,
                        )
                    },
                )
            }
            }
            val shown = localError ?: error
            if (shown != null) {
                Text(shown, style = LotType.Body, color = MaterialTheme.colorScheme.error)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(LotSpace.m)) {
            LotButton("Add playlist", ::submit, Modifier.width(220.dp).focusRequester(primaryFocus), primary = true)
            LotButton("Set up from your phone", onPhoneSetup, Modifier.width(300.dp))
            LotButton("Cancel", onCancel, Modifier.width(140.dp))
        }
    }
}

@Composable
private fun TwoColumns(left: @Composable ColumnScope.() -> Unit, right: @Composable ColumnScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(LotSpace.xl)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(LotSpace.m), content = left)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(LotSpace.m), content = right)
    }
}
