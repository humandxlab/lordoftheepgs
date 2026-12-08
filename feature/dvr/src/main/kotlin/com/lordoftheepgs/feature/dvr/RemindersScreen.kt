package com.lordoftheepgs.feature.dvr

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.lordoftheepgs.core.designsystem.LocalGuideColors
import com.lordoftheepgs.core.model.ChannelId
import com.lordoftheepgs.core.model.Reminder
import com.lordoftheepgs.core.model.ReminderStatus
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val remindFormat = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.getDefault())

/** Upcoming reminders with a Remove button each. [channelNames] adds the channel name to each line. */
@Composable
fun RemindersScreen(
    reminders: List<Reminder>,
    onDelete: (Reminder) -> Unit,
    modifier: Modifier = Modifier,
    channelNames: Map<ChannelId, String> = emptyMap(),
) {
    val colors = LocalGuideColors.current
    Column(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = 32.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Reminders", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        if (reminders.isEmpty()) {
            Text("No reminders. Choose Remind me on a programme in the guide.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(reminders, key = { it.airingId }) { r ->
                Row(
                    Modifier.fillMaxWidth().background(colors.cell, RoundedCornerShape(8.dp)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(r.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val where = channelNames[r.channelId]?.let { "$it · " }.orEmpty()
                        val note = if (r.status == ReminderStatus.NoLongerListed) " · No longer in the guide" else ""
                        Text(
                            where + remindFormat.format(r.start.atZone(ZoneId.systemDefault())) + note,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(onClick = { onDelete(r) }) { Text("Remove") }
                }
            }
        }
    }
}
