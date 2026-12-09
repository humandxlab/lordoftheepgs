package com.lordoftheepgs.feature.channels

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text

/** A channel the guide file declares. */
data class EpgCandidate(val id: String, val name: String)

/**
 * Picks the guide channel for [channelName]. [query] is the starting search text; the list filters as it changes.
 * [current] is the id mapped now, if any.
 */
@Composable
fun EpgMappingDialog(
    channelName: String,
    candidates: List<EpgCandidate>,
    query: String,
    onPick: (EpgCandidate) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
    current: String? = null,
) {
    var text by remember { mutableStateOf(query) }
    val shown = remember(candidates, text) { filterCandidates(candidates, text) }
    DialogCard("Choose EPG channel", onDismiss) {
        Text(channelName, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (current != null) Text("EPG: $current", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LabelledField("Search", text, { text = it }, autoFocus = true)
        if (candidates.isEmpty()) {
            Text("No EPG channels yet. Update the EPG for this playlist first.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else if (shown.isEmpty()) {
            Text("Nothing matches.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(Modifier.heightIn(max = 280.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(shown, key = { it.id }) { c ->
                ListRow(c.name, subtitle = c.id, marker = if (c.id == current) "Current" else null) {
                    onDismiss()
                    onPick(c)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (current != null) OutlinedButton(onClick = { onDismiss(); onClear() }) { Text("Clear EPG") }
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    }
}

/** Matches on name or id, every word of [query] must appear. Names that start with the query come first. Capped at 100. */
internal fun filterCandidates(candidates: List<EpgCandidate>, query: String): List<EpgCandidate> {
    val words = query.lowercase().split(' ').filter { it.isNotBlank() }
    if (words.isEmpty()) return candidates.take(MAX_SHOWN)
    val q = query.trim().lowercase()
    return candidates
        .filter { c -> val hay = "${c.name} ${c.id}".lowercase(); words.all { it in hay } }
        .sortedBy { if (it.name.lowercase().startsWith(q)) 0 else 1 }
        .take(MAX_SHOWN)
}

private const val MAX_SHOWN = 100
