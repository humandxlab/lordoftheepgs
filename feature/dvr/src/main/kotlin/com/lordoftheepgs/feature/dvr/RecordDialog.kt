package com.lordoftheepgs.feature.dvr

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LocalGuideColors
import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.Channel
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val timeFormat = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.getDefault())

/** Asks how to record a programme: this one, or every airing of the title. */
@Composable
fun RecordDialog(
    airing: Airing,
    channel: Channel,
    onRecordOnce: () -> Unit,
    onRecordSeries: () -> Unit,
    onCancel: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier.widthIn(max = 520.dp).background(LocalGuideColors.current.cell, RoundedCornerShape(12.dp)).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Record", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(airing.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "${channel.name} · ${timeFormat.format(airing.start.atZone(ZoneId.systemDefault()))}",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onRecordOnce, modifier = Modifier.focusRequester(focus)) { Text("Record") }
                OutlinedButton(onClick = onRecordSeries) { Text("Series recording") }
                OutlinedButton(onClick = onCancel) { Text("Cancel") }
            }
        }
    }
}
