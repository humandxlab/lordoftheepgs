package com.lordoftheepgs.feature.guide

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LocalGuideColors
import com.lordoftheepgs.core.designsystem.LotFocus
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.designsystem.Purple
import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ChannelId
import com.lordoftheepgs.core.model.TimeLabels
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

private val ChannelColumnWidth = 220.dp
private val RowHeight = 52.dp
private val RowSlot = 58.dp // RowHeight plus 3dp above and below so scale and glow are not clipped
private val DpPerMinute = 4.dp
private val HeroHeight = 156.dp
private val RulerHeight = 28.dp
private const val WindowSlots = 13 // 6.5 h, scrolled so that now - 30 min starts at the left edge

private class FocusedCell(val channel: Channel, val cell: GuideCell)

/**
 * The guide: a hero area driven by the focused cell, a shared time ruler and lazy channel rows.
 * Focus and playback are independent: moving focus never tunes; Select on a cell tunes its channel.
 * [hero] receives the focused programme (null on a gap or before focus lands) and its channel.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun GuideScreen(
    channels: List<Channel>,
    schedules: Map<ChannelId, List<Airing>>,
    now: Instant,
    zone: ZoneId,
    playing: ChannelId?,
    onSelect: (ChannelId, GuideCell) -> Unit,
    modifier: Modifier = Modifier,
    hero: @Composable (focused: Airing?, channel: Channel?) -> Unit = { _, _ -> },
) {
    val window = GuideWindow.around(now, slots = WindowSlots)
    val colors = LocalGuideColors.current
    val scroll = rememberScrollState()
    val listState = rememberLazyListState()
    val initialFocus = remember { FocusRequester() }
    val focused = remember { mutableStateOf<FocusedCell?>(null) }
    val density = LocalDensity.current
    val targetIndex = channels.indexOfFirst { it.id == playing }.coerceAtLeast(0)
    val targetId = channels.getOrNull(targetIndex)?.id
    val nowX = DpPerMinute * Duration.between(window.start, now).toMinutes().toFloat()

    Column(modifier.fillMaxSize()) {
        HeroHost(focused, channels.firstOrNull { it.id == playing }, hero)
        Row(Modifier.height(RulerHeight)) {
            Spacer(Modifier.width(ChannelColumnWidth))
            TimeRuler(window, now, zone, scroll, nowX)
        }
        Box(Modifier.fillMaxSize()) {
            // The now line sits behind the cells: it shows in the gaps and never cuts programme text.
            Box(Modifier.padding(start = ChannelColumnWidth).fillMaxSize().clipToBounds()) {
                Box(
                    Modifier
                        .offset { IntOffset(nowX.roundToPx() - scroll.value, 0) }
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(colors.nowLine),
                )
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().focusRestorer(),
            ) {
                items(channels, key = { it.id.value }) { channel ->
                    val cells = remember(channel.id, window, schedules[channel.id]) {
                        GuideLayout.row(channel.id, schedules[channel.id].orEmpty(), window)
                    }
                    GuideRow(
                        channel = channel,
                        cells = cells,
                        now = now,
                        zone = zone,
                        isPlaying = channel.id == playing,
                        scroll = scroll,
                        focusRequester = if (channel.id == targetId) initialFocus else null,
                        onFocused = { cell -> focused.value = FocusedCell(channel, cell) },
                        onSelect = { cell -> onSelect(channel.id, cell) },
                    )
                }
            }
            // Soft fade so the row cut by the bottom safe area reads as "more below".
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(24.dp)
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Purple.Background))),
            )
        }
    }

    LaunchedEffect(Unit) {
        scroll.scrollTo(with(density) { (DpPerMinute * Duration.between(window.start, now.minusSeconds(30 * 60)).toMinutes().toFloat()).roundToPx() })
        if (channels.isNotEmpty()) {
            listState.scrollToItem(targetIndex)
            kotlinx.coroutines.delay(50)
            runCatching { initialFocus.requestFocus() }
        }
    }
}

@Composable
private fun HeroHost(focused: MutableState<FocusedCell?>, fallback: Channel?, hero: @Composable (Airing?, Channel?) -> Unit) {
    val f = focused.value
    Box(Modifier.fillMaxWidth().height(HeroHeight)) {
        hero((f?.cell as? GuideCell.Programme)?.airing, f?.channel ?: fallback)
    }
}

/** Default hero text: programme title, one metadata line, two lines of synopsis and a LIVE badge. */
@Composable
fun GuideHero(channel: Channel?, airing: Airing?, zone: ZoneId, now: Instant, modifier: Modifier = Modifier) {
    val channelLabel = channel?.let { "${it.displayNumber.orEmpty()} ${it.name}".trim() }.orEmpty()
    Column(modifier.fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
        if (airing != null && airing.covers(now)) {
            Text(
                "LIVE",
                Modifier.background(Purple.Live, LotShape.Pill).padding(horizontal = LotSpace.m, vertical = 2.dp),
                style = LotType.Caption,
                color = Color.White,
            )
            Spacer(Modifier.height(LotSpace.s))
        }
        Text(airing?.title ?: channel?.name.orEmpty(), style = LotType.Title, color = LotSurface.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val meta = if (airing != null) {
            listOf(channelLabel, "${TimeLabels.clock(airing.start, zone)} – ${TimeLabels.clock(airing.end, zone)}")
        } else listOf(channelLabel, if (channel != null) "Listings unavailable" else "")
        Text(meta.filter { it.isNotEmpty() }.joinToString(" · "), style = LotType.BodyStrong, color = LotSurface.TextSecondary, maxLines = 1)
        val description = airing?.description
        if (!description.isNullOrBlank()) {
            Text(description, Modifier.padding(top = LotSpace.s), style = LotType.Body, color = LotSurface.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun TimeRuler(window: GuideWindow, now: Instant, zone: ZoneId, scroll: androidx.compose.foundation.ScrollState, nowX: Dp) {
    val colors = LocalGuideColors.current
    val total = DpPerMinute * window.minutes.toFloat()
    Box(Modifier.fillMaxSize().horizontalScroll(scroll, enabled = false)) {
        Box(Modifier.width(total).fillMaxHeight()) {
            var t = window.start
            while (t.isBefore(window.end)) {
                val x = DpPerMinute * Duration.between(window.start, t).toMinutes().toFloat()
                if ((x < nowX - 60.dp || x > nowX + 24.dp) && x < total - 64.dp) {
                    Text(
                        TimeLabels.clock(t, zone),
                        Modifier.offset(x = x).align(Alignment.CenterStart),
                        style = LotType.Caption,
                        color = LotSurface.TextTertiary,
                    )
                }
                t = t.plusSeconds(30 * 60)
            }
            Text(
                "Now",
                Modifier
                    .offset(x = nowX - 20.dp)
                    .align(Alignment.CenterStart)
                    .background(colors.nowLine, LotShape.Pill)
                    .padding(horizontal = LotSpace.m, vertical = 2.dp),
                style = LotType.Caption,
                color = Purple.Background,
            )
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
    scroll: androidx.compose.foundation.ScrollState,
    focusRequester: FocusRequester?,
    onFocused: (GuideCell) -> Unit,
    onSelect: (GuideCell) -> Unit,
) {
    val colors = LocalGuideColors.current
    Row(Modifier.fillMaxWidth().height(RowSlot), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .width(ChannelColumnWidth - 8.dp)
                .height(RowHeight)
                .background(colors.channelColumn, LotShape.Cell)
                .padding(horizontal = LotSpace.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LotSpace.m),
        ) {
            ChannelLogoTile(channel)
            Column {
                Text(channel.displayNumber.orEmpty(), style = LotType.Label, color = LotSurface.TextTertiary, maxLines = 1)
                Text(
                    channel.name,
                    style = LotType.BodyStrong,
                    color = if (isPlaying) LotSurface.TextPrimary else LotSurface.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        val focusTarget = cells.firstOrNull { !it.start.isAfter(now) && it.end.isAfter(now) }
        Row(Modifier.weight(1f).fillMaxHeight().horizontalScroll(scroll).padding(vertical = (RowSlot - RowHeight) / 2)) {
            cells.forEach { cell ->
                val width = DpPerMinute * Duration.between(cell.start, cell.end).toMinutes().toFloat()
                GuideCellView(
                    cell = cell,
                    channel = channel,
                    width = width,
                    now = now,
                    zone = zone,
                    hasCatchup = channel.catchup != null,
                    modifier = if (cell == focusTarget && focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier,
                    onFocused = { onFocused(cell) },
                    onClick = { onSelect(cell) },
                )
            }
        }
    }
}

/** Initials stand in until logo loading arrives. 48x32 so every list shows the same tile. */
@Composable
internal fun ChannelLogoTile(channel: Channel) {
    val initials = channel.name.split(' ').filter { it.isNotBlank() }.take(3).joinToString("") { it.first().uppercase() }
    Box(
        Modifier.size(width = 48.dp, height = 32.dp).background(LotSurface.Raised, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials, style = LotType.Caption, color = LotSurface.TextSecondary, maxLines = 1)
    }
}

@Composable
private fun GuideCellView(
    cell: GuideCell,
    channel: Channel,
    width: Dp,
    now: Instant,
    zone: ZoneId,
    hasCatchup: Boolean,
    modifier: Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    val colors = LocalGuideColors.current
    val isPast = !cell.end.isAfter(now)
    val isCurrent = !cell.start.isAfter(now) && cell.end.isAfter(now)
    val container = when {
        cell is GuideCell.Gap -> colors.pastCell.copy(alpha = 0.5f)
        isPast -> Color.Transparent
        isCurrent -> LotSurface.Raised
        else -> colors.cell
    }
    val titleColor = if (isPast) LotSurface.TextTertiary else LotSurface.TextPrimary
    val subColor = if (isPast) LotSurface.TextTertiary else LotSurface.TextSecondary
    val range = "${TimeLabels.clock(cell.start, zone)} to ${TimeLabels.clock(cell.end, zone)}"
    val description = when (cell) {
        is GuideCell.Programme -> buildString {
            append("${cell.airing.title}, ${channel.name}, $range")
            if (isCurrent) append(", live") else if (isPast && hasCatchup) append(", catch-up")
        }
        is GuideCell.Gap -> "${channel.name}, $range, listings unavailable, select to watch"
    }
    Surface(
        onClick = onClick,
        modifier = modifier
            .width(width - 4.dp)
            .fillMaxHeight()
            .onFocusChanged { if (it.isFocused) onFocused() }
            .semantics(mergeDescendants = true) { contentDescription = description },
        shape = ClickableSurfaceDefaults.shape(shape = LotShape.Cell),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = container,
            focusedContainerColor = colors.focusedCell,
            contentColor = LotSurface.TextPrimary,
            focusedContentColor = Color.White,
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border.None,
            focusedBorder = Border(BorderStroke(LotFocus.BorderWidth, LotFocus.Border), shape = LotShape.Cell),
        ),
        glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(LotFocus.Glow, LotFocus.GlowElevation)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = LotFocus.CellScale),
    ) {
        Box(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = LotSpace.m, vertical = 6.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                when (cell) {
                    is GuideCell.Programme -> {
                        Text(cell.airing.title, style = LotType.BodyStrong, color = titleColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        // Narrow cells show the start time only: a half-cut time range reads as broken.
                        val narrow = width < 170.dp
                        val label = buildString {
                            append(TimeLabels.clock(cell.airing.start, zone))
                            if (!narrow) {
                                append(" – ")
                                append(TimeLabels.clock(cell.airing.end, zone))
                                if (isCurrent) append(" · Live") else if (isPast && hasCatchup) append(" · Catch-up")
                            }
                        }
                        Text(label, style = LotType.Label, color = subColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    is GuideCell.Gap -> {
                        Text("Listings unavailable", style = LotType.BodyStrong, color = LotSurface.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Select to watch", style = LotType.Label, color = LotSurface.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (isCurrent && cell is GuideCell.Programme) {
                val total = Duration.between(cell.airing.start, cell.airing.end).seconds.toFloat()
                val fraction = (Duration.between(cell.airing.start, now).seconds / total).coerceIn(0f, 1f)
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(fraction)
                        .height(2.dp)
                        .background(colors.nowLine),
                )
            }
        }
    }
}
