@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.lordoftheepgs.feature.dvr

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.EmptyState
import com.lordoftheepgs.core.designsystem.LotButton
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.model.ChannelId
import com.lordoftheepgs.core.model.Reminder
import com.lordoftheepgs.core.model.ReminderStatus

/** Upcoming reminders with a Remove button each. [channelNames] adds the channel name to each line. */
@Composable
fun RemindersScreen(
    reminders: List<Reminder>,
    onDelete: (Reminder) -> Unit,
    modifier: Modifier = Modifier,
    channelNames: Map<ChannelId, String> = emptyMap(),
    onBrowseGuide: (() -> Unit)? = null,
) {
    if (reminders.isEmpty()) {
        EmptyState(
            title = "No reminders",
            body = "Choose Remind me on a programme in the guide and it will appear here.",
            modifier = modifier,
            actionLabel = if (onBrowseGuide != null) "Browse the guide" else null,
            onAction = onBrowseGuide,
        )
        return
    }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestWhenReady() }
    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(LotSpace.l)) {
        Text("Reminders", style = LotType.Title, color = LotSurface.TextPrimary)
        LazyColumn(
            Modifier.fillMaxWidth().focusRestorer(),
            verticalArrangement = Arrangement.spacedBy(LotSpace.s), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp)
) {
            items(reminders, key = { it.airingId }) { r ->
                val where = channelNames[r.channelId]
                val note = if (r.status == ReminderStatus.NoLongerListed) "No longer in the guide" else null
                val meta = listOfNotNull(where, formatWhen(r.start), note).joinToString(" · ")
                Row(
                    Modifier.fillMaxWidth().height(64.dp).background(LotSurface.Ink.copy(alpha = 0.06f), LotShape.Card).padding(start = LotSpace.l, end = LotSpace.s),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(LotSpace.m),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(r.title, style = LotType.BodyStrong, color = LotSurface.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(meta, style = LotType.Label, color = LotSurface.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    LotButton(
                        "Remove", { onDelete(r) },
                        if (r === reminders.first()) Modifier.focusRequester(first) else Modifier,
                    )
                }
            }
        }
    }
}
