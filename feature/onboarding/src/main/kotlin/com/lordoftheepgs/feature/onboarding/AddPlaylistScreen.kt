package com.lordoftheepgs.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import java.io.File

private enum class PlaylistType(val label: String) {
    Xtream("Xtream Codes"),
    M3u("M3U URL"),
    LocalFile("Local file"),
    Stalker("Stalker portal"),
}

/**
 * Add playlist. Nothing is stored or sent here: the form goes out through [onSubmit].
 * [error] is a message from the caller (for example a rejected login); form problems show locally.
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
) {
    val context = LocalContext.current
    var browsing by remember { mutableStateOf(false) }
    var pickedPath by remember { mutableStateOf("") }
    var pickedName by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(PlaylistType.Xtream) }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var epgUrl by remember { mutableStateOf("") }
    var mac by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    fun build(): PlaylistForm = when (type) {
        PlaylistType.Xtream -> PlaylistForm.Xtream(name.trim(), url.trim(), username.trim(), password)
        PlaylistType.M3u -> PlaylistForm.M3u(name.trim(), url.trim(), epgUrl.trim())
        PlaylistType.LocalFile -> PlaylistForm.LocalFile(name.trim(), pickedPath)
        PlaylistType.Stalker -> PlaylistForm.Stalker(name.trim(), url.trim(), mac.trim())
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
            modifier = modifier.padding(horizontal = 64.dp, vertical = 40.dp),
        )
        return
    }

    Column(
        modifier.fillMaxSize().padding(horizontal = 64.dp, vertical = 40.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Add playlist", fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Text(
                "Your login never leaves this device.",
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PlaylistType.values().forEach { t ->
                OnbButton(
                    label = t.label,
                    onClick = { type = t; localError = null },
                    selected = t == type,
                    modifier = Modifier.width(200.dp),
                )
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LabelledField("Name", name, { name = it }, hint = "Living room")
            when (type) {
                PlaylistType.Xtream -> {
                    LabelledField("Server URL", url, { url = it }, keyboardType = KeyboardType.Uri, hint = "http://example.com:8080")
                    LabelledField("Username", username, { username = it })
                    LabelledField("Password", password, { password = it }, masked = true)
                }
                PlaylistType.M3u -> {
                    LabelledField("Playlist URL", url, { url = it }, keyboardType = KeyboardType.Uri, hint = "http://example.com/list.m3u")
                    LabelledField("EPG URL (optional)", epgUrl, { epgUrl = it }, keyboardType = KeyboardType.Uri)
                }
                PlaylistType.LocalFile -> {
                    Text(
                        if (pickedName.isEmpty()) "No file chosen yet." else "Chosen: $pickedName",
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OnbButton(
                        label = if (pickedName.isEmpty()) "Choose file" else "Choose a different file",
                        onClick = { browsing = true },
                        modifier = Modifier.width(280.dp),
                    )
                    Text(
                        "The file is copied into the app, so it keeps working if you unplug the drive.",
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                PlaylistType.Stalker -> {
                    LabelledField("Portal URL", url, { url = it }, keyboardType = KeyboardType.Uri, hint = "http://example.com/c/")
                    LabelledField("MAC address", mac, { mac = it }, hint = "00:1A:79:12:34:56")
                }
            }
            val shown = localError ?: error
            if (shown != null) {
                Text(shown, fontSize = 16.sp, color = MaterialTheme.colorScheme.error)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OnbButton(
                label = "Add playlist",
                primary = true,
                onClick = {
                    val form = build()
                    val problem = form.validate()
                    localError = problem
                    if (problem == null) onSubmit(form)
                },
                modifier = Modifier.width(220.dp),
            )
            OnbButton("Set up from your phone", onPhoneSetup, modifier = Modifier.width(280.dp))
            OnbButton("Cancel", onCancel, modifier = Modifier.width(140.dp))
        }
    }
}
