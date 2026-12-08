package com.lordoftheepgs.feature.guide

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LocalGuideColors
import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ChannelId
import com.lordoftheepgs.core.model.TimeLabels
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

private val ChannelColumnWidth = 180.dp
private val RowHeight = 52.dp
private val DpPerMinute = 5.dp
private val CellShape = RoundedCornerShape(6.dp)

/**
 * The guide grid: channels down, time across, with a NOW line.
 * Focus and playback are independent: moving focus never tunes; Select on a cell tunes its channel.
 */
@Composable
fun GuideScreen(
    channels: List<Channel>,
    schedules: Map<ChannelId, List<Airing>>,
    now: Instant,
    zone: ZoneId,
    playing: ChannelId?,
    onSelect: (ChannelId, GuideCell) -> Unit,
    modifier: Modifier = Modifier,
) {
    val window = remember(now) { GuideWindow.around(now) }
    val initialFocus = remember { FocusRequester() }
    val colors = LocalGuideColors.current

    Column(modifier.fillMaxSize()) {
        TimeRail(window, zone)
        Box(Modifier.fillMaxSize()) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(channels, key = { it.id.value }) { channel ->
                    val cells = remember(channel.id, window) {
                        GuideLayout.row(channel.id, schedules[channel.id].orEmpty(), window)
                    }
                    GuideRow(
                        channel = channel,
                        cells = cells,
                        now = now,
                        zone = zone,
                        isPlaying = channel.id == playing,
                        focusRequester = if (channel.id == playing) initialFocus else null,
                        onSelect = { cell -> onSelect(channel.id, cell) },
                    )
                }
            }
            val nowOffset = ChannelColumnWidth + DpPerMinute * Duration.between(window.start, now).toMinutes().toFloat()
            Box(
                Modifier
                    .offset(x = nowOffset)
                    .width(2.dp)
                    .fillMaxHeight()
                    .background(colors.nowLine),
            )
        }
    }

    LaunchedEffect(playing) {
        if (playing != null) runCatching { initialFocus.requestFocus() }
    }
}

@Composable
private fun TimeRail(window: GuideWindow, zone: ZoneId) {
    Row(Modifier.height(32.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(ChannelColumnWidth))
        var t = window.start
        while (t.isBefore(window.end)) {
            Text(
                text = TimeLabels.clock(t, zone),
                modifier = Modifier.width(DpPerMinute * 30f),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            t = t.plus(Duration.ofMinutes(30))
        }
    }
}

@Composable
private fun GuideRow(
    channel: Channel,
    cells: List<GuideCell>,
    now: Instant,
    zone: ZoneId,
    isPlaying: Boolean,
    focusRequester: FocusRequester?,
    onSelect: (GuideCell) -> Unit,
) {
    val colors = LocalGuideColors.current
    Row(Modifier.height(RowHeight)) {
        Row(
            Modifier
                .width(ChannelColumnWidth - 4.dp)
                .fillMaxHeight()
                .background(colors.channelColumn, CellShape)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = channel.displayNumber.orEmpty(),
                modifier = Modifier.width(32.dp),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            LogoTile(channel)
            Text(
                text = channel.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (isPlaying) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(4.dp))
        val focusTarget = cells.firstOrNull { !it.start.isAfter(now) && it.end.isAfter(now) }
        cells.forEach { cell ->
            val width = DpPerMinute * Duration.between(cell.start, cell.end).toMinutes().toFloat()
            GuideCellView(
                cell = cell,
                width = width,
                now = now,
                zone = zone,
                hasCatchup = channel.catchup != null,
                modifier = if (cell == focusTarget && focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier,
                onClick = { onSelect(cell) },
            )
        }
    }
}

/** Initials stand in until logo loading arrives in M2. */
@Composable
private fun LogoTile(channel: Channel) {
    val colors = LocalGuideColors.current
    val initials = channel.name.split(' ').filter { it.isNotBlank() }.take(3).joinToString("") { it.first().uppercase() }
    Box(
        Modifier
            .size(width = 46.dp, height = 30.dp)
            .border(1.5.dp, colors.gapOutline, RoundedCornerShape(5.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun GuideCellView(
    cell: GuideCell,
    width: Dp,
    now: Instant,
    zone: ZoneId,
    hasCatchup: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalGuideColors.current
    val isPast = !cell.end.isAfter(now)
    val isGap = cell is GuideCell.Gap
    val container = when {
        isGap -> Color.Transparent
        isPast -> colors.pastCell
        else -> colors.cell
    }
    Surface(
        onClick = onClick,
        modifier = modifier
            .width(width - 4.dp)
            .fillMaxHeight(),
        shape = ClickableSurfaceDefaults.shape(shape = CellShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = container,
            focusedContainerColor = colors.focusedCell,
            contentColor = MaterialTheme.colorScheme.onSurface,
            focusedContentColor = Color.White,
        ),
        border = ClickableSurfaceDefaults.border(
            border = if (isGap) Border(BorderStroke(1.5.dp, colors.gapOutline), shape = CellShape) else Border.None,
            focusedBorder = Border(BorderStroke(3.dp, colors.focusRing), shape = CellShape),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            when (cell) {
                is GuideCell.Programme -> {
                    Text(cell.airing.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    val label = buildString {
                        append(TimeLabels.clock(cell.airing.start, zone))
                        append(" – ")
                        append(TimeLabels.clock(cell.airing.end, zone))
                        if (cell.airing.covers(now)) append(" · Live")
                        else if (isPast && hasCatchup) append(" · Catch-up")
                    }
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                is GuideCell.Gap -> {
                    Text("Listings unavailable", maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text("Channel still plays · Select to watch", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
