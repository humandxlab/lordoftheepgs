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
import androidx.compose.foundation.layout.widthIn
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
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
import androidx.compose.foundation.border
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.designsystem.Purple
import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ChannelId
import com.lordoftheepgs.core.model.AiringState
import com.lordoftheepgs.core.model.Browse
import com.lordoftheepgs.core.model.GuideDayJump
import com.lordoftheepgs.core.model.GuideDensity
import com.lordoftheepgs.core.model.TimeLabels
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

// Wide enough for most channel names in full ("Big Buck Bunny"), not "Big Buc…".
private val ChannelColumnWidth = 280.dp

/** Row sizes per density. The slot is the row plus 3dp above and below so scale and glow are not clipped. */
private class DensitySpec(
    val rowHeight: Dp, val title: TextStyle, val sub: TextStyle, val channelNumber: TextStyle, val channelName: TextStyle, val cellPadding: Dp,
    /** Two-line cells (title and time) only where the row is tall enough; TiviMate shows the title alone. */
    val twoLines: Boolean = false,
) {
    val rowSlot: Dp get() = rowHeight + 4.dp
}

private fun GuideDensity.spec(): DensitySpec = when (this) {
    // Seven full rows at Regular under the hero on a 540 dp tall TV screen (QA J29).
    GuideDensity.Compact -> DensitySpec(32.dp, LotType.Label, LotType.Caption, LotType.Caption, LotType.Label, 2.dp)
    GuideDensity.Regular -> DensitySpec(34.dp, LotType.BodyStrong, LotType.Label, LotType.Label, LotType.BodyStrong, 2.dp)
    GuideDensity.Large -> DensitySpec(60.dp, LotType.Headline, LotType.Label, LotType.Label, LotType.Headline, 4.dp, twoLines = true)
}

private const val ReplayGlyph = "\u21BA"
private val DpPerMinute = 4.dp
private const val VIEW_HOURS = 4
private const val CELL_MARGIN_HOURS = 3
// Chip row (about 54 dp) + title + time line + two synopsis lines, so the synopsis never runs under the ruler.
private val HeroHeight = 184.dp
private val RulerHeight = 28.dp
private const val WindowSlots = 15 // 7.5 h from 1.5 h back, scrolled so that now - 30 min starts at the left edge
private const val BackSlots = 3 // earlier airings stay reachable with Left (catch-up), off screen at first

private class FocusedCell(val channel: Channel, val cell: GuideCell)

/**
 * The guide: a hero area driven by the focused cell, a shared time ruler and lazy channel rows.
 * Focus and playback are independent: moving focus never tunes; Select on a cell tunes its channel.
 * [hero] receives the focused programme (null on a gap or before focus lands) and its channel.
 */
@OptIn(ExperimentalComposeUiApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun GuideScreen(
    channels: List<Channel>,
    schedules: Map<ChannelId, List<Airing>>,
    now: Instant,
    zone: ZoneId,
    playing: ChannelId?,
    onSelect: (ChannelId, GuideCell) -> Unit,
    modifier: Modifier = Modifier,
    density: GuideDensity = GuideDensity.Regular,
    hero: @Composable (focused: Airing?, channel: Channel?) -> Unit = { _, _ -> },
    /** OK on the channel column (logo and name): opens the channel menu. Null leaves the column inert. */
    onChannel: ((ChannelId) -> Unit)? = null,
    /** Left on a channel name opens the groups panel (TiviMate: "Left: show groups"). */
    onGroups: (() -> Unit)? = null,
    /** Bump after an overlay over the guide closes (the Back panel): focus goes back to the cell it left. */
    refocus: Int = 0,
    /** True while an overlay over the guide (the Back panel) holds focus: the guide never pulls it back. */
    holdFocus: Boolean = false,
) {
    val holding = androidx.compose.runtime.rememberUpdatedState(holdFocus)
    val spec = density.spec()
    val baseWindow = GuideWindow.around(now, slots = WindowSlots, back = BackSlots)
    // Day jump: minutes added to the base window, always within the span of the loaded listings.
    val offsetMinutes = remember { mutableStateOf(0L) }
    val window = if (offsetMinutes.value == 0L) baseWindow else GuideWindow(
        baseWindow.start.plusSeconds(offsetMinutes.value * 60),
        baseWindow.end.plusSeconds(offsetMinutes.value * 60),
    )
    val dataSpan = remember(schedules) {
        val all = schedules.values.asSequence().flatten()
        val first = all.minOfOrNull { it.start }
        val last = all.maxOfOrNull { it.end }
        if (first != null && last != null) first to last else null
    }
    val nowVisible = !now.isBefore(window.start) && now.isBefore(window.end)
    val colors = LocalGuideColors.current
    val scroll = rememberScrollState()
    val listState = rememberLazyListState()
    val initialFocus = remember { FocusRequester() }
    val focused = remember { mutableStateOf<FocusedCell?>(null) }
    val gridFocused = remember { mutableStateOf(false) }
    val gridRequester = remember { FocusRequester() }
    val lastFocus = remember { FocusRequester() }
    // Sits on the first row in view, so focus can always land on something that's on screen.
    val visibleFocus = remember { FocusRequester() }
    val firstVisibleId by remember(channels) { androidx.compose.runtime.derivedStateOf { channels.getOrNull(listState.firstVisibleItemIndex)?.id } }
    val localDensity = LocalDensity.current
    // Rows only build the programme cells near what's on screen (3 hours either side of the view, moving in
    // whole hours), not all 36 hours: a row scrolling into view used to build about 70 focusable cells at once.
    val pxPerHour = with(localDensity) { (DpPerMinute * 60f).toPx() }
    val viewHour by remember(scroll, pxPerHour) { androidx.compose.runtime.derivedStateOf { (scroll.value / pxPerHour).toInt() } }
    val composeFromMin = (viewHour - CELL_MARGIN_HOURS) * 60L
    val composeToMin = (viewHour + VIEW_HOURS + CELL_MARGIN_HOURS) * 60L
    // Worked out once per lineup and playing channel, not on every recomposition (33,000 rows on DS's provider).
    val targetIndex = remember(channels, playing) { channels.indexOfFirst { it.id == playing }.coerceAtLeast(0) }
    val targetId = channels.getOrNull(targetIndex)?.id
    val nowX = DpPerMinute * Duration.between(window.start, now).toMinutes().toFloat()

    Column(
        modifier.fillMaxSize().onPreviewKeyEvent { e ->
            val dir = when (e.key) {
                Key.MediaFastForward, Key.PageDown -> 1
                Key.MediaRewind, Key.PageUp -> -1
                else -> 0
            }
            if (dir == 0) {
                false
            } else {
                if (e.type == KeyEventType.KeyDown) {
                    offsetMinutes.value = GuideDayJump.nextOffset(
                        offsetMinutes.value, dir, baseWindow.start, baseWindow.minutes, dataSpan?.first, dataSpan?.second,
                    )
                }
                true
            }
        },
    ) {
        val ids = remember(channels) { channels.mapTo(HashSet()) { it.id } }
        HeroHost(focused, ids, channels.getOrNull(targetIndex), hero)
        Row(Modifier.height(RulerHeight)) {
            Box(Modifier.width(ChannelColumnWidth).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                if (offsetMinutes.value != 0L) {
                    Text(
                        GuideDayJump.dayLabel(window.start.plusSeconds((BackSlots + 1) * 30 * 60L), now, zone),
                        Modifier.padding(start = LotSpace.m),
                        style = LotType.Caption,
                        color = LotFocus.Border,
                        maxLines = 1,
                    )
                }
            }
            TimeRuler(window, now, zone, scroll, nowX, nowVisible)
        }
        Box(Modifier.fillMaxSize()) {
            // The now line sits behind the cells: it shows in the gaps and never cuts programme text.
            if (nowVisible) Box(Modifier.padding(start = ChannelColumnWidth).fillMaxSize().clipToBounds()) {
                Box(
                    Modifier
                        .offset { IntOffset(nowX.roundToPx() - scroll.value, 0) }
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(colors.nowLine),
                )
            }
            // No padding above the first row: any would show a sliver of the row above once the list scrolls.
            // TV lists keep the focused item at a pivot by default, which leaves the top row half under the ruler.
            // The guide scrolls in whole rows instead, only as far as needed to show the focused row; cells inside
            // each row keep the default behaviour for their own horizontal scrolling.
            val parentSpec = androidx.compose.foundation.gestures.LocalBringIntoViewSpec.current
            val rowPx = with(localDensity) { spec.rowSlot.toPx() }
            val rowSpec = remember(rowPx) {
                object : androidx.compose.foundation.gestures.BringIntoViewSpec {
                    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                        val d = when {
                            offset < 0f -> offset
                            offset + size > containerSize -> offset + size - containerSize
                            else -> 0f
                        }
                        return when {
                            d > 0f -> kotlin.math.ceil(d / rowPx) * rowPx
                            d < 0f -> kotlin.math.floor(d / rowPx) * rowPx
                            else -> 0f
                        }
                    }
                }
            }
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides rowSpec) {
            LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 0.dp, bottom = spec.rowSlot + 12.dp),
                state = listState,
                modifier = Modifier.fillMaxWidth()
                    // Exactly a whole number of rows tall: the bottom row is never cut by the screen edge.
                    .layout { m, c ->
                        val h = if (c.hasBoundedHeight) (kotlin.math.floor(c.maxHeight / rowPx) * rowPx).toInt().coerceAtLeast(c.minHeight) else c.maxHeight
                        val p = m.measure(c.copy(minHeight = h, maxHeight = h))
                        layout(p.width, p.height) { p.place(0, 0) }
                    }
                    .focusRequester(gridRequester).focusRestorer().onFocusChanged { gridFocused.value = it.hasFocus },
            ) {
                items(channels, key = { it.id.value }) { channel ->
                    val cells = remember(channel.id, window, schedules[channel.id]) {
                        GuideLayout.row(channel.id, schedules[channel.id].orEmpty(), window)
                    }
                    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides parentSpec) {
                    GuideRow(
                        channel = channel,
                        cells = cells,
                        now = now,
                        zone = zone,
                        spec = spec,
                        isPlaying = channel.id == playing,
                        scroll = scroll,
                        focusRequester = if (channel.id == targetId) initialFocus else null,
                        visibleRequester = if (firstVisibleId == channel.id) visibleFocus else null,
                        onFocused = { cell -> focused.value = FocusedCell(channel, cell) },
                        lastCell = focused.value?.takeIf { it.channel.id == channel.id }?.cell,
                        lastFocus = if (focused.value?.channel?.id == channel.id) lastFocus else null,
                        onSelect = { cell -> onSelect(channel.id, cell) },
                        onChannel = onChannel?.let { cb -> { cb(channel.id) } },
                        onGroups = onGroups,
                        composeFromMin = composeFromMin,
                        composeToMin = composeToMin,
                    )
                    }
                }
            }
            }
        }
    }

    // The left edge sits half an hour before the anchor; the anchor is now, shifted by any day jump.
    LaunchedEffect(offsetMinutes.value) {
        val anchor = now.minusSeconds(30 * 60).plusSeconds(offsetMinutes.value * 60)
        scroll.scrollTo(with(localDensity) { (DpPerMinute * Duration.between(window.start, anchor).toMinutes().toFloat()).roundToPx() })
    }
    // Land focus on the grid when the guide opens and whenever its lineup first arrives. The chips above the
    // grid are focusable too, so a single early request that fails (rows not laid out yet) used to leave focus on
    // a chip, where Down and OK did nothing useful. Retry for a moment, and stop as soon as the grid has focus.
    val hasChannels = channels.isNotEmpty()
    LaunchedEffect(hasChannels, targetId) {
        if (!hasChannels) return@LaunchedEffect
        if (!gridFocused.value) listState.scrollToItem(targetIndex)
        repeat(40) {
            if (gridFocused.value || holding.value) return@LaunchedEffect
            runCatching { initialFocus.requestFocus() }
            kotlinx.coroutines.delay(50)
        }
    }
    // An overlay closed: put focus back on the cell it last had, or on a row that is on screen. Never ask the
    // list itself for focus: with no focusable row in view, the lazy list searches item by item for one, which
    // on a 33,000-row lineup walked to the bottom of the list and blocked the app until Android killed it.
    LaunchedEffect(refocus) {
        if (refocus == 0) return@LaunchedEffect
        repeat(20) {
            if (gridFocused.value || holding.value) return@LaunchedEffect
            if (runCatching { lastFocus.requestFocus() }.isSuccess && gridFocused.value) return@LaunchedEffect
            runCatching { visibleFocus.requestFocus() }
            kotlinx.coroutines.delay(30)
        }
    }
    // Rows snap to whole rows when scrolling settles, so the top row is never half hidden under the ruler.
    LaunchedEffect(listState) {
        // Keyed on the offset too: an instant scroll (opening on the playing channel) never reports "in progress".
        androidx.compose.runtime.snapshotFlow { listState.isScrollInProgress to listState.firstVisibleItemScrollOffset }.collectLatest { (moving, _) ->
            if (moving) return@collectLatest
            kotlinx.coroutines.delay(120)
            val first = listState.firstVisibleItemIndex
            val off = listState.firstVisibleItemScrollOffset
            if (off == 0) return@collectLatest
            // At the end of the list the last row is bottom-aligned; step back to a whole row instead. The bottom
            // padding (one row) leaves room, so the focused last row stays fully visible.
            if (!listState.canScrollForward) { listState.scrollToItem(first); return@collectLatest }
            val focusedId = focused.value?.channel?.id
            val focusedIndex = if (focusedId != null && channels.getOrNull(first)?.id == focusedId) first else -1
            listState.scrollToItem(if (focusedIndex == first) first else first + 1)
        }
    }
    // Listings often arrive after the guide opens (free channels, a fresh sync). When the playing channel's
    // listings first appear, move focus from the placeholder (or an ended airing it landed on) to the live airing,
    // unless the viewer has already moved elsewhere.
    val targetHasListings = targetId != null && schedules[targetId].orEmpty().isNotEmpty()
    LaunchedEffect(targetHasListings) {
        if (!targetHasListings) return@LaunchedEffect
        kotlinx.coroutines.delay(50)
        val f = focused.value
        val stale = f == null || (f.channel.id == targetId && (f.cell !is GuideCell.Programme || !f.cell.end.isAfter(now)))
        if (stale && !holding.value) runCatching { initialFocus.requestFocus() }
    }
}

@Composable
private fun HeroHost(focused: MutableState<FocusedCell?>, ids: Set<ChannelId>, fallback: Channel?, hero: @Composable (Airing?, Channel?) -> Unit) {
    // A cell remembered from another lineup (a playlist was just added or switched) is never shown.
    val f = focused.value?.takeIf { it.channel.id in ids }
    // Larger text gets a taller header, so the channel line isn't cut off at 150%.
    val big = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f
    Box(Modifier.fillMaxWidth().height(if (big) HeroHeight + 44.dp else HeroHeight).clipToBounds()) {
        hero((f?.cell as? GuideCell.Programme)?.airing, f?.channel ?: fallback)
    }
}

/** Default hero text: programme title, one metadata line, two lines of synopsis and a LIVE badge. */
@Composable
fun GuideHero(
    channel: Channel?,
    airing: Airing?,
    zone: ZoneId,
    now: Instant,
    modifier: Modifier = Modifier,
    description: String? = airing?.description,
) {
    // Laid out like TiviMate's guide header: title, then times with a progress line and minutes left, then a
    // few lines of synopsis; the channel and its group sit on the right of the time line.
    val channelLabel = channel?.let { "${it.displayNumber.orEmpty()} ${it.name}".trim() }.orEmpty()
    val right = listOfNotNull(channelLabel.takeIf { it.isNotEmpty() }, channel?.groups?.firstOrNull()).joinToString(" · ")
    val bigText = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f
    Column(modifier.fillMaxHeight(), verticalArrangement = Arrangement.Top) {
        Text(airing?.title ?: channel?.name.orEmpty(), style = LotType.Title, color = LotSurface.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.padding(top = LotSpace.xs), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LotSpace.s)) {
            if (airing != null) {
                Text("${TimeLabels.clock(airing.start, zone)} – ${TimeLabels.clock(airing.end, zone)}", style = LotType.BodyStrong, color = LotSurface.TextSecondary, maxLines = 1)
                if (airing.covers(now)) {
                    val total = (airing.end.epochSecond - airing.start.epochSecond).coerceAtLeast(1)
                    val done = ((now.epochSecond - airing.start.epochSecond).toFloat() / total).coerceIn(0f, 1f)
                    Box(Modifier.width(72.dp).height(3.dp).background(LotSurface.TextSecondary.copy(alpha = 0.35f), LotShape.Pill)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(done).background(LotSurface.TextPrimary, LotShape.Pill))
                    }
                    val left = ((airing.end.epochSecond - now.epochSecond) / 60).coerceAtLeast(0)
                    Text("$left min", style = LotType.BodyStrong, color = LotSurface.TextSecondary, maxLines = 1)
                } else if (channel != null && Browse.state(airing, channel, now) == AiringState.CatchUp) {
                    Text(
                        "$ReplayGlyph Catch-up",
                        Modifier.background(LotSurface.Raised, LotShape.Pill).padding(horizontal = LotSpace.s, vertical = 1.dp),
                        style = LotType.Caption,
                        color = LotFocus.Border,
                    )
                }
            } else {
                Text(if (channel != null) "Listings unavailable" else "", style = LotType.BodyStrong, color = LotSurface.TextSecondary, maxLines = 1)
            }
            if (!bigText) {
                Spacer(Modifier.weight(1f).widthIn(min = LotSpace.l))
                Text(right, style = LotType.Caption, color = LotSurface.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(2f, fill = false))
            }
        }
        // At large text sizes the channel and group get their own line instead of colliding with the times.
        if (bigText && right.isNotEmpty()) {
            Text(right, Modifier.padding(top = LotSpace.xs), style = LotType.Caption, color = LotSurface.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!description.isNullOrBlank()) {
            Text(description, Modifier.padding(top = LotSpace.s), style = LotType.Body, color = LotSurface.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun TimeRuler(window: GuideWindow, now: Instant, zone: ZoneId, scroll: androidx.compose.foundation.ScrollState, nowX: Dp, showNow: Boolean) {
    val colors = LocalGuideColors.current
    val total = DpPerMinute * window.minutes.toFloat()
    Box(Modifier.fillMaxSize().horizontalScroll(scroll, enabled = false)) {
        Box(Modifier.width(total).fillMaxHeight()) {
            var t = window.start
            while (t.isBefore(window.end)) {
                val x = DpPerMinute * Duration.between(window.start, t).toMinutes().toFloat()
                // Labels give way to the Now pill (wider margin on the left, where a label's own width runs into it).
                if ((!showNow || x < nowX - 104.dp || x > nowX + 72.dp) && x < total - 64.dp) {
                    Text(
                        TimeLabels.clock(t, zone),
                        Modifier.offset(x = x).align(Alignment.CenterStart)
                            // A label half under the left edge reads as "M" or "PI", so it hides until fully in view.
                            // Same at the right edge, so it never reads as "4:30 P".
                            .graphicsLayer {
                                val left = x.toPx()
                                val cut = left < scroll.value - 2f ||
                                    (scroll.viewportSize > 0 && left + 76.dp.toPx() > scroll.value + scroll.viewportSize)
                                alpha = if (cut) 0f else 1f
                            },
                        style = LotType.Caption,
                        color = LotSurface.TextTertiary,
                    )
                }
                t = t.plusSeconds(30 * 60)
            }
            if (showNow) Text(
                "Now",
                Modifier
                    // Never further left than the visible edge, so it never reads as "ow" after scrolling right.
                    .offset { androidx.compose.ui.unit.IntOffset(maxOf((nowX - 20.dp).roundToPx(), scroll.value), 0) }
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
    spec: DensitySpec,
    isPlaying: Boolean,
    scroll: androidx.compose.foundation.ScrollState,
    focusRequester: FocusRequester?,
    onFocused: (GuideCell) -> Unit,
    /** The cell that last had focus in this row, and a requester for it, to return to after an overlay. */
    lastCell: GuideCell? = null,
    lastFocus: FocusRequester? = null,
    onSelect: (GuideCell) -> Unit,
    onChannel: (() -> Unit)? = null,
    /** Set on the first row in view: lands focus on its live cell when nothing else can take it. */
    visibleRequester: FocusRequester? = null,
    onGroups: (() -> Unit)? = null,
    /** Minutes from the row's start: only cells overlapping this range are built; the rest are empty space. */
    composeFromMin: Long = Long.MIN_VALUE,
    composeToMin: Long = Long.MAX_VALUE,
) {
    val colors = LocalGuideColors.current
    var rowFocused by remember { mutableStateOf(false) }
    // The focused row gets a thin outline; the focused programme cell inside it is filled.
    Row(Modifier.fillMaxWidth().height(spec.rowSlot).onFocusChanged { rowFocused = it.hasFocus }
        .then(if (rowFocused) Modifier.border(1.dp, LotFocus.Border.copy(alpha = 0.7f), LotShape.Cell) else Modifier),
        verticalAlignment = Alignment.CenterVertically) {
      Surface(
        onClick = { onChannel?.invoke() },
        enabled = onChannel != null,
        modifier = Modifier.width(ChannelColumnWidth - 8.dp).height(spec.rowHeight)
            .onPreviewKeyEvent { e ->
                if (onGroups != null && e.key == Key.DirectionLeft && e.type == KeyEventType.KeyDown) { onGroups(); true } else false
            }
            .semantics { contentDescription = "${channel.displayNumber.orEmpty()} ${channel.name}, channel options" },
        shape = ClickableSurfaceDefaults.shape(shape = LotShape.Cell),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (rowFocused) colors.focusedRow else colors.channelColumn,
            focusedContainerColor = colors.focusedCell,
            disabledContainerColor = if (rowFocused) colors.focusedRow else colors.channelColumn,
            contentColor = LotSurface.TextPrimary,
            focusedContentColor = colors.onFocusedCell,
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border.None,
            focusedBorder = Border(BorderStroke(LotFocus.BorderWidth, LotFocus.Border), shape = LotShape.Cell),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = LotFocus.CellScale),
      ) {
        Row(
            Modifier
                .fillMaxSize()
                .padding(horizontal = LotSpace.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LotSpace.s),
        ) {
            Text(channel.displayNumber.orEmpty(), style = spec.channelNumber, color = LotSurface.TextTertiary, maxLines = 1)
            ChannelLogoTile(channel)
            Text(
                channel.name,
                style = spec.channelName,
                color = if (rowFocused || isPlaying) Purple.Accent else LotSurface.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
      }
        Spacer(Modifier.width(8.dp))
        val focusTarget = cells.firstOrNull { !it.start.isAfter(now) && it.end.isAfter(now) }
        // Left goes to the previous airing even when it is scrolled out of view; spatial search would otherwise
        // pick the channel column, which is closer on screen. Only the first cell's Left reaches the column.
        val cellFocus = remember(cells) { List(cells.size) { FocusRequester() } }
        // Which cells are built: those overlapping the range, plus the live cell and the last focused one.
        val minutes = remember(cells) { LongArray(cells.size) { Duration.between(cells[it].start, cells[it].end).toMinutes() } }
        val shown = remember(cells, composeFromMin, composeToMin, focusTarget, lastCell) {
            var at = 0L
            BooleanArray(cells.size) { i ->
                val from = at; at += minutes[i]
                (at > composeFromMin && from < composeToMin) || cells[i] == focusTarget || cells[i] == lastCell || (focusTarget == null && i == 0)
            }
        }
        Row(Modifier.weight(1f).fillMaxHeight().horizontalScroll(scroll).padding(vertical = (spec.rowSlot - spec.rowHeight) / 2)) {
            var startX = 0.dp
            var gap = 0.dp
            cells.forEachIndexed { index, cell ->
                val width = DpPerMinute * minutes[index].toFloat()
                val cellStart = startX
                startX += width
                if (!shown[index]) { gap += width; return@forEachIndexed }
                if (gap > 0.dp) { Spacer(Modifier.width(gap)); gap = 0.dp }
                GuideCellView(
                    startX = cellStart,
                    scroll = scroll,
                    cell = cell,
                    channel = channel,
                    width = width,
                    now = now,
                    zone = zone,
                    spec = spec,
                    hasCatchup = channel.catchup != null,
                    modifier = (if (cell == focusTarget && focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                        .focusRequester(cellFocus[index])
                        .then(if (lastFocus != null && cell == lastCell) Modifier.focusRequester(lastFocus) else Modifier)
                        .then(if (visibleRequester != null && cell == (focusTarget ?: cells.firstOrNull())) Modifier.focusRequester(visibleRequester) else Modifier)
                        .then(if (index > 0 && shown[index - 1]) Modifier.focusProperties { left = cellFocus[index - 1] } else Modifier)
                        .then(if (index < cells.lastIndex && shown[index + 1]) Modifier.focusProperties { right = cellFocus[index + 1] } else Modifier),
                    onFocused = { onFocused(cell) },
                    onClick = { onSelect(cell) },
                )
            }
            if (gap > 0.dp) Spacer(Modifier.width(gap))
        }
    }
}

@Composable
private fun GuideCellView(
    startX: Dp,
    scroll: androidx.compose.foundation.ScrollState,
    cell: GuideCell,
    channel: Channel,
    width: Dp,
    now: Instant,
    zone: ZoneId,
    spec: DensitySpec,
    hasCatchup: Boolean,
    modifier: Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    val colors = LocalGuideColors.current
    val isPast = !cell.end.isAfter(now)
    val isCurrent = !cell.start.isAfter(now) && cell.end.isAfter(now)
    // Replayable: a past airing inside the channel's archive window (same rule as the programme details).
    val replay = hasCatchup && isPast && cell is GuideCell.Programme && Browse.state(cell.airing, channel, now) == AiringState.CatchUp
    val container = when {
        cell is GuideCell.Gap -> colors.pastCell.copy(alpha = 0.5f)
        isPast -> Color.Transparent
        isCurrent -> LotSurface.Raised
        else -> colors.cell
    }
    var cellFocused by remember { mutableStateOf(false) }
    val titleColor = if (cellFocused) colors.onFocusedCell else if (isPast) LotSurface.TextTertiary else LotSurface.TextPrimary
    val subColor = if (cellFocused) colors.onFocusedCell else if (isPast) LotSurface.TextTertiary else LotSurface.TextSecondary
    val range = "${TimeLabels.clock(cell.start, zone)} to ${TimeLabels.clock(cell.end, zone)}"
    val description = when (cell) {
        is GuideCell.Programme -> buildString {
            append("${cell.airing.title}, ${channel.name}, $range")
            if (isCurrent) append(", live") else if (replay) append(", catch-up")
        }
        is GuideCell.Gap -> "${channel.name}, $range, listings unavailable, select to watch"
    }
    Surface(
        onClick = onClick,
        modifier = modifier
            .width(width - 4.dp)
            .fillMaxHeight()
            .onFocusChanged { cellFocused = it.isFocused; if (it.isFocused) onFocused() }
            .semantics(mergeDescendants = true) { contentDescription = description },
        shape = ClickableSurfaceDefaults.shape(shape = LotShape.Cell),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = container,
            focusedContainerColor = colors.focusedCell,
            contentColor = LotSurface.TextPrimary,
            focusedContentColor = colors.onFocusedCell,
        ),
        border = ClickableSurfaceDefaults.border(border = Border.None, focusedBorder = Border.None),
        glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(LotFocus.Glow, LotFocus.GlowElevation)),
        // A wide cell scaled from its centre grows far past the left edge and cuts its own first letters
        // ("istings unavailable"); wide cells rely on the fill instead of the lift.
        scale = ClickableSurfaceDefaults.scale(focusedScale = if (width > 320.dp) 1f else LotFocus.CellScale),
    ) {
        Box(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    // Sticky title: when a programme started before the visible edge, its text slides right so the
                    // title stays readable (as TiviMate and cable guides do) instead of being cut mid-word.
                    .layout { measurable, constraints ->
                        val hidden = (scroll.value - startX.roundToPx()).coerceAtLeast(0)
                        val shift = hidden.coerceAtMost((constraints.maxWidth - 40.dp.roundToPx()).coerceAtLeast(0))
                        val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = constraints.maxWidth - shift))
                        layout(constraints.maxWidth, placeable.height) { placeable.place(shift, 0) }
                    }
                    .padding(horizontal = LotSpace.m, vertical = spec.cellPadding),
                verticalArrangement = Arrangement.Center,
            ) {
                when (cell) {
                    is GuideCell.Programme -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(cell.airing.title, Modifier.weight(1f, fill = false), style = spec.title, color = titleColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            // The replay glyph stays visible on narrow cells where the " · Catch-up" suffix is dropped.
                            if (replay) Text(" $ReplayGlyph", style = spec.title, color = LotFocus.Border, maxLines = 1)
                        }
                        // Narrow cells show the start time only: a half-cut time range reads as broken.
                        val narrow = width < 170.dp
                        val label = buildString {
                            append(TimeLabels.clock(cell.airing.start, zone))
                            if (!narrow) {
                                append(" – ")
                                append(TimeLabels.clock(cell.airing.end, zone))
                                if (isCurrent) append(" · Live") else if (replay) append(" · Catch-up")
                            }
                        }
                        if (spec.twoLines) Text(label, style = spec.sub, color = subColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    is GuideCell.Gap -> {
                        Text("Listings unavailable", style = spec.title, color = if (cellFocused) colors.onFocusedCell else LotSurface.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (spec.twoLines) Text("Select to watch", style = spec.sub, color = LotSurface.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
