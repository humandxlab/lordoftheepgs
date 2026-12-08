package com.lordoftheepgs.feature.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.FilterChip
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LocalGuideColors
import com.lordoftheepgs.core.model.AiringState
import com.lordoftheepgs.core.model.ChannelFilter
import com.lordoftheepgs.core.model.DetailAction
import com.lordoftheepgs.core.model.NowNextRow
import com.lordoftheepgs.core.model.ProgrammeDetails
import com.lordoftheepgs.core.model.TimeLabels
import java.time.ZoneId

fun ChannelFilter.label(): String = when (this) {
    ChannelFilter.All -> "All channels"
    ChannelFilter.Favorites -> "Favorites"
    ChannelFilter.Recents -> "Recents"
    is ChannelFilter.Group -> name
}

/** Filter chips above the guide: All channels, Favorites, Recents, then groups. */
@Composable
fun FilterChips(filters: List<ChannelFilter>, selected: ChannelFilter, onSelect: (ChannelFilter) -> Unit, modifier: Modifier = Modifier) {
    LazyRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(filters, key = { it.label() }) { f ->
            FilterChip(selected = f == selected, onClick = { onSelect(f) }) { Text(f.label()) }
        }
    }
}

/** The Now & Next list: one row per channel, what's on with minutes left, then what's next. */
@Composable
fun NowNextList(rows: List<NowNextRow>, zone: ZoneId, onSelect: (NowNextRow) -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalGuideColors.current
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items(rows, key = { it.channel.id.value }) { row ->
            Surface(
                onClick = { onSelect(row) },
                modifier = Modifier.fillMaxWidth().height(64.dp),
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(6.dp)),
                colors = ClickableSurfaceDefaults.colors(containerColor = colors.cell, focusedContainerColor = colors.focusedCell),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
            ) {
                Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(row.channel.displayNumber.orEmpty(), Modifier.width(40.dp), fontWeight = FontWeight.Bold)
                    Text(row.channel.name, Modifier.width(200.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Column(Modifier.weight(1f)) {
                        val current = row.now
                        if (current != null) {
                            Text(current.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${row.minutesLeft} min left", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            Text("Listings unavailable", fontWeight = FontWeight.SemiBold)
                            Text("Channel still plays", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Column(Modifier.width(240.dp)) {
                        row.next?.let {
                            Text("Next: ${it.title}", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                            Text(TimeLabels.clock(it.start, zone), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

fun DetailAction.label(): String = when (this) {
    DetailAction.Watch -> "Watch"
    DetailAction.StartOver -> "Start over"
    DetailAction.PlayFromStart -> "Play from start"
    DetailAction.AddToFavorites -> "Add to Favorites"
    DetailAction.RemoveFromFavorites -> "Remove from Favorites"
    DetailAction.Remind -> "Remind me"
    DetailAction.Record -> "Record"
}

/** Programme details over live video: title, when, state, description and the actions that fit. */
@Composable
fun ProgrammeDetailsPanel(details: ProgrammeDetails, zone: ZoneId, onAction: (DetailAction) -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalGuideColors.current
    val a = details.airing
    Column(
        modifier.width(520.dp).background(colors.channelColumn.copy(alpha = 0.95f), RoundedCornerShape(12.dp)).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(a.title, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${details.channel.displayNumber.orEmpty()} ${details.channel.name}".trim(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${TimeLabels.clock(a.start, zone)} – ${TimeLabels.clock(a.end, zone)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            StateTag(details.state)
        }
        a.description?.let { Text(it, maxLines = 6, overflow = TextOverflow.Ellipsis) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            details.actions.forEachIndexed { i, action ->
                if (i == 0) Button(onClick = { onAction(action) }) { Text(action.label()) }
                else OutlinedButton(onClick = { onAction(action) }) { Text(action.label()) }
            }
        }
    }
}

@Composable
private fun StateTag(state: AiringState) {
    val colors = LocalGuideColors.current
    val (text, bg) = when (state) {
        AiringState.Live -> "Live" to colors.live
        AiringState.CatchUp -> "Catch-up" to colors.focusedCell
        AiringState.Upcoming -> "Upcoming" to colors.cell
        AiringState.Past -> "Ended" to colors.pastCell
    }
    Box(Modifier.background(bg, RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 2.dp)) {
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}
