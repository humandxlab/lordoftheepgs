@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.lordoftheepgs.feature.channels

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LotButton
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType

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
    val focusManager = LocalFocusManager.current
    DialogCard("Choose EPG channel", onDismiss) {
        Text(channelName, style = LotType.Body, color = LotSurface.TextSecondary, maxLines = 1)
        if (current != null) Text("EPG: $current", style = LotType.Label, color = LotSurface.TextSecondary, maxLines = 1)
        LabelledField(
            "Search", text, { text = it }, autoFocus = true,
            imeAction = ImeAction.Search, onImeAction = { focusManager.moveFocus(FocusDirection.Down) },
        )
        if (candidates.isEmpty()) {
            Text("No EPG channels yet. Update the EPG for this playlist first.", style = LotType.Body, color = LotSurface.TextSecondary)
        } else if (shown.isEmpty()) {
            Text("Nothing matches.", style = LotType.Body, color = LotSurface.TextSecondary)
        }
        LazyColumn(
            Modifier.heightIn(max = 280.dp).focusRestorer(),
            verticalArrangement = Arrangement.spacedBy(LotSpace.s),
            contentPadding = PaddingValues(LotSpace.xs),
        ) {
            items(shown, key = { it.id }) { c ->
                ListRow(c.name, subtitle = c.id, marker = if (c.id == current) "Current" else null) {
                    onDismiss()
                    onPick(c)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(LotSpace.m)) {
            if (current != null) LotButton("Clear EPG", { onDismiss(); onClear() })
            LotButton("Cancel", onDismiss)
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
