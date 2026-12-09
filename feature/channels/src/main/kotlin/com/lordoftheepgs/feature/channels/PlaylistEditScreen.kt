package com.lordoftheepgs.feature.channels

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LocalGuideColors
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

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = 32.dp, vertical = 24.dp)) {
        Text("Edit playlist", fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
        if (error != null) Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(bottom = 8.dp))
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { LabelledField("Name", nameText, { nameText = it }) }
            item { LabelledField(if (kind == SourceSetup.KIND_STALKER) "Portal address" else "Server address", serverText, { serverText = it }, keyboardType = KeyboardType.Uri) }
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
            item { OutlinedButton(onClick = { epg.add("") }) { Text("Add EPG address") } }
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
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = {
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
            }) { Text("Save") }
            OutlinedButton(onClick = onCancel) { Text("Cancel") }
            if (confirmDelete) {
                OutlinedButton(onClick = onDelete) { Text("Confirm delete") }
                OutlinedButton(onClick = { confirmDelete = false }) { Text("Keep") }
            } else {
                OutlinedButton(onClick = { confirmDelete = true }) { Text("Delete") }
            }
        }
    }
}

@Composable
private fun Stepper(title: String, summary: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    val colors = LocalGuideColors.current
    Row(
        Modifier.fillMaxWidth().background(colors.cell, RoundedCornerShape(8.dp)).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(summary, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OutlinedButton(onClick = onMinus) { Text("-") }
        Text(value, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.secondary)
        OutlinedButton(onClick = onPlus) { Text("+") }
    }
}

@Composable
private fun ChoiceRow(title: String, value: String, onClick: () -> Unit) {
    val colors = LocalGuideColors.current
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(containerColor = colors.cell, focusedContainerColor = colors.focusedCell),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            Text(value, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold)
        }
    }
}
