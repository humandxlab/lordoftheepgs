package com.lordoftheepgs.feature.channels

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LocalGuideColors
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
    val colors = LocalGuideColors.current
    var prefixText by remember { mutableStateOf(prefixes.joinToString(", ")) }
    var suffixText by remember { mutableStateOf(suffixes.joinToString(", ")) }
    val p = splitEntries(prefixText)
    val s = splitEntries(suffixText)
    Column(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = 32.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Edit names", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("Remove text from the start or end of every channel name.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        LabelledField("Start of name, separated by commas", prefixText, { prefixText = it }, hint = "UK |, US:")
        LabelledField("End of name, separated by commas", suffixText, { suffixText = it }, hint = "[backup], RAW")
        Text("Preview", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
        Column(
            Modifier.fillMaxWidth().background(colors.cell, RoundedCornerShape(8.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (samples.isEmpty()) Text("No channels to preview.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            samples.forEach { name ->
                val after = previewName(name, p, s)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(name, Modifier.weight(1f), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(after, Modifier.weight(1f), fontSize = 14.sp, fontWeight = if (after != name) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { onSave(p, s) }) { Text("Save") }
            OutlinedButton(onClick = onCancel) { Text("Cancel") }
        }
    }
}

internal fun splitEntries(text: String): List<String> = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }

/** What a name becomes with these entries removed. */
internal fun previewName(name: String, prefixes: List<String>, suffixes: List<String>): String =
    RuleEngine.cleanName(name, stripPrefixes = false, stripQualityTags = false, prefixes = prefixes, suffixes = suffixes)
