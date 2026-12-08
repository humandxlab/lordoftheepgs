package com.lordoftheepgs.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text

/** Saved rules in the order they apply, each with a plain-language summary. */
@Composable
fun RulesScreen(
    rules: List<String>,
    onDelete: (index: Int) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Rules", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("Rules apply from top to bottom.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (rules.isEmpty()) {
            Text("No rules yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(rules) { index, summary ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("${index + 1}", Modifier.padding(end = 4.dp), fontWeight = FontWeight.Bold)
                        Text(summary, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (index > 0) OutlinedButton(onClick = { onMove(index, index - 1) }) { Text("Move up") }
                        if (index < rules.lastIndex) OutlinedButton(onClick = { onMove(index, index + 1) }) { Text("Move down") }
                        OutlinedButton(onClick = { onDelete(index) }) { Text("Delete") }
                    }
                }
            }
        }
    }
}
