package com.lordoftheepgs.feature.channels

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LotButton
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.ingest.RuleEngine

/**
 * Cuts text from the start and end of channel names. Entries are separated by commas.
 * [samples] are current channel names, shown before and after.
 */
@Composable
fun NamesEditorScreen(
    prefixes: List<String>,
    suffixes: List<String>,
    samples: List<String>,
    onSave: (prefixes: List<String>, suffixes: List<String>) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var prefixText by remember { mutableStateOf(prefixes.joinToString(", ")) }
    var suffixText by remember { mutableStateOf(suffixes.joinToString(", ")) }
    val p = splitEntries(prefixText)
    val s = splitEntries(suffixText)
    Column(
        modifier.fillMaxSize().background(LotSurface.Background).padding(LotSpace.Safe),
        verticalArrangement = Arrangement.spacedBy(LotSpace.m),
    ) {
        Text("Edit names", style = LotType.Title, color = LotSurface.TextPrimary)
        Text("Remove text from the start or end of every channel name.", style = LotType.Body, color = LotSurface.TextSecondary)
        LabelledField("Start of name, separated by commas", prefixText, { prefixText = it }, hint = "UK |, US:", autoFocus = true)
        LabelledField(
            "End of name, separated by commas", suffixText, { suffixText = it }, hint = "[backup], RAW",
            imeAction = ImeAction.Done, onImeAction = { onSave(p, s) },
        )
        Text("Preview", style = LotType.BodyStrong, color = LotSurface.TextPrimary, modifier = Modifier.padding(top = LotSpace.xs))
        Column(
            Modifier.fillMaxWidth().weight(1f).background(LotSurface.Ink.copy(alpha = 0.05f), LotShape.Card).padding(LotSpace.l),
            verticalArrangement = Arrangement.spacedBy(LotSpace.s),
        ) {
            if (samples.isEmpty()) Text("No channels to preview.", style = LotType.Body, color = LotSurface.TextSecondary)
            samples.forEach { name ->
                val after = previewName(name, p, s)
                Row(horizontalArrangement = Arrangement.spacedBy(LotSpace.l)) {
                    Text(name, Modifier.weight(1f), style = LotType.Body, color = LotSurface.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        after, Modifier.weight(1f), style = if (after != name) LotType.BodyStrong else LotType.Body,
                        color = LotSurface.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(LotSpace.m)) {
            LotButton("Save", { onSave(p, s) }, primary = true)
            LotButton("Cancel", onCancel)
        }
    }
}

internal fun splitEntries(text: String): List<String> = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }

/** What a name becomes with these entries removed. */
internal fun previewName(name: String, prefixes: List<String>, suffixes: List<String>): String =
    RuleEngine.cleanName(name, stripPrefixes = false, stripQualityTags = false, prefixes = prefixes, suffixes = suffixes)
