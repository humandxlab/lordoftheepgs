@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.lordoftheepgs.feature.channels

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LotButton
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.ingest.CatchupType
import com.lordoftheepgs.core.ingest.SourceOptions
import com.lordoftheepgs.core.ingest.SourceSetup

/** What the playlist edit screen hands back. A null [password] means keep the saved one. */
data class PlaylistEdit(
    val name: String,
    val server: String,
    val username: String?,
    val password: String?,
    val epgUrls: List<String>,
    val timeShiftHours: Int,
    val catchupOffsetHours: Int,
    val catchupType: CatchupType,
)

/** "+2 h", "-1 h" or "0 h". */
internal fun hoursLabel(h: Int): String = if (h > 0) "+$h h" else "$h h"

@Composable
fun PlaylistEditScreen(
    name: String,
    server: String,
    username: String?,
    epgUrls: List<String>,
    timeShiftHours: Int,
    catchupOffsetHours: Int,
    catchupType: CatchupType,
    onSave: (PlaylistEdit) -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    kind: String = SourceSetup.KIND_XTREAM,
    error: String? = null,
) {
    var nameText by remember { mutableStateOf(name) }
    var serverText by remember { mutableStateOf(server) }
    var userText by remember { mutableStateOf(username.orEmpty()) }
    var passwordText by remember { mutableStateOf("") }
    val epg = remember { mutableStateListOf<String>().also { it.addAll(epgUrls.ifEmpty { listOf("") }) } }
    var shift by remember { mutableStateOf(SourceOptions.clampHours(timeShiftHours)) }
    var offset by remember { mutableStateOf(SourceOptions.clampHours(catchupOffsetHours)) }
    var type by remember { mutableStateOf(catchupType) }
    var confirmDelete by remember { mutableStateOf(false) }
    val hasLogin = kind == SourceSetup.KIND_XTREAM
    val hasSecret = kind == SourceSetup.KIND_XTREAM || kind == SourceSetup.KIND_STALKER

    Column(
        modifier.fillMaxSize().background(LotSurface.Background).padding(LotSpace.Safe),
        verticalArrangement = Arrangement.spacedBy(LotSpace.m),
    ) {
        Text("Edit playlist", style = LotType.Title, color = LotSurface.TextPrimary)
        if (error != null) Text(error, style = LotType.Body, color = MaterialTheme.colorScheme.error)
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().focusRestorer(),
            verticalArrangement = Arrangement.spacedBy(LotSpace.m),
            contentPadding = PaddingValues(LotSpace.xs),
        ) {
            item { LabelledField("Name", nameText, { nameText = it }, autoFocus = true) }
            item {
                LabelledField(
                    if (kind == SourceSetup.KIND_STALKER) "Portal address" else "Server address", serverText, { serverText = it },
                    keyboardType = KeyboardType.Uri,
                )
            }
            if (hasLogin) item { LabelledField("Username", userText, { userText = it }) }
            if (hasSecret) {
                item {
                    LabelledField(
                        if (kind == SourceSetup.KIND_STALKER) "MAC address" else "Password",
                        passwordText, { passwordText = it },
                        masked = kind != SourceSetup.KIND_STALKER,
                        hint = "Leave blank to keep the saved one",
                    )
                }
            }
            epg.forEachIndexed { i, url ->
                item(key = "epg$i") {
                    LabelledField(if (i == 0) "EPG address" else "EPG address ${i + 1}", url, { epg[i] = it }, keyboardType = KeyboardType.Uri, hint = "https://")
                }
            }
            item { LotButton("Add EPG address", { epg.add("") }) }
            item {
                Stepper("Time shift", "Moves every programme of this playlist earlier or later", hoursLabel(shift),
                    onMinus = { shift = SourceOptions.clampHours(shift - 1) }, onPlus = { shift = SourceOptions.clampHours(shift + 1) })
            }
            item {
                Stepper("Catch-up offset", "For archives whose clock is off from the guide", hoursLabel(offset),
                    onMinus = { offset = SourceOptions.clampHours(offset - 1) }, onPlus = { offset = SourceOptions.clampHours(offset + 1) })
            }
            item {
                val all = CatchupType.entries
                ChoiceRow("Catch-up type", type.label) { type = all[(all.indexOf(type) + 1) % all.size] }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(LotSpace.m)) {
            LotButton("Save", {
                onSave(
                    PlaylistEdit(
                        name = nameText.trim(),
                        server = serverText.trim(),
                        username = userText.trim().takeIf { hasLogin && it.isNotEmpty() },
                        password = passwordText.takeIf { hasSecret && it.isNotBlank() },
                        epgUrls = epg.map { it.trim() }.filter { it.isNotEmpty() },
                        timeShiftHours = shift,
                        catchupOffsetHours = offset,
                        catchupType = type,
                    ),
                )
            }, primary = true)
            LotButton("Cancel", onCancel)
            LotButton("Delete", { confirmDelete = true })
        }
    }

    if (confirmDelete) {
        val keep = remember { FocusRequester() }
        LaunchedEffect(Unit) { keep.requestWhenReady() }
        DialogCard("Delete this playlist?", onDismiss = { confirmDelete = false }) {
            Text("Its channels and guide data are removed from this TV.", style = LotType.Body, color = LotSurface.TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(LotSpace.m)) {
                LotButton("Keep", { confirmDelete = false }, Modifier.focusRequester(keep), primary = true)
                LotButton("Delete", { confirmDelete = false; onDelete() })
            }
        }
    }
}

@Composable
private fun Stepper(title: String, summary: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).background(LotSurface.Ink.copy(alpha = 0.05f), LotShape.Card).padding(horizontal = LotSpace.l, vertical = LotSpace.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(LotSpace.m),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = LotType.BodyStrong, color = LotSurface.TextPrimary)
            Text(summary, style = LotType.Label, color = LotSurface.TextSecondary)
        }
        LotButton("-", onMinus, Modifier.semantics { contentDescription = "Decrease $title" })
        Text(value, style = LotType.BodyStrong, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.widthIn(min = 56.dp), textAlign = TextAlign.Center)
        LotButton("+", onPlus, Modifier.semantics { contentDescription = "Increase $title" })
    }
}

@Composable
private fun ChoiceRow(title: String, value: String, onClick: () -> Unit) {
    FocusRow(onClick, description = "$title: $value") {
        Row(Modifier.fillMaxWidth().padding(horizontal = LotSpace.l, vertical = LotSpace.m), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = LotType.BodyStrong)
            Text(value, style = LotType.BodyStrong, color = MaterialTheme.colorScheme.secondary)
        }
    }
}
