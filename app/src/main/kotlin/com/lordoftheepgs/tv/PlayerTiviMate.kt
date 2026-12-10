package com.lordoftheepgs.tv

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.lordoftheepgs.core.data.ui.ChannelLogo
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.designsystem.Purple
import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.Browse
import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.TimeLabels
import com.lordoftheepgs.feature.guide.label
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// Compiled once (each Regex holds native ICU memory freed only by a GC finaliser; these run per item).
private val PLAYERTIVIMATE_RX0 = Regex("""\d+x\d+""")

// The player's overlays, laid out like TiviMate's (from DS's photos): a channel list on the left with the
// focused channel's schedule beside it and the groups behind it, an info banner across the top with a
// progress bar along the bottom, and a menu bar of icons along the bottom.

private fun minutesLeft(a: Airing, now: Instant) = ((a.end.epochSecond - now.epochSecond) / 60).coerceAtLeast(0)

private fun progress(a: Airing, now: Instant): Float {
    val total = (a.end.epochSecond - a.start.epochSecond).coerceAtLeast(1)
    return ((now.epochSecond - a.start.epochSecond).toFloat() / total).coerceIn(0f, 1f)
}

@Composable
private fun Bar(fraction: Float, modifier: Modifier = Modifier, color: Color = LotSurface.TextPrimary) {
    Box(modifier.height(3.dp).background(LotSurface.TextSecondary.copy(alpha = 0.35f), LotShape.Pill)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(color, LotShape.Pill))
    }
}

@Composable
private fun OverlayItem(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(shape = LotShape.Pill),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Purple.Focused.copy(alpha = 0.22f) else Color.Transparent,
            contentColor = LotSurface.TextPrimary,
            focusedContainerColor = Purple.Focused,
            focusedContentColor = LotSurface.OnFocused,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) { Box(Modifier.padding(horizontal = LotSpace.m, vertical = LotSpace.s)) { content() } }
}

/** TiviMate 1543/1544: OK in the player. Right shows the focused channel's schedule, Left the groups. */
@Composable
fun ChannelListOverlay(app: AppState, modifier: Modifier = Modifier) {
    val channels = app.visibleChannels
    val now = app.clock
    val start = channels.indexOfFirst { it.id == app.playingRow || it.id == app.playing }.coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (start - 3).coerceAtLeast(0))
    val first = remember { FocusRequester() }
    val groupFocus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(channels.getOrNull(start)) }
    var showGroups by remember { mutableStateOf(false) }
    var showSchedule by remember { mutableStateOf(false) }
    // Back from the schedule or the groups returns focus to the list.
    // A request can "succeed" before the row is laid out without moving focus, so keep asking until the list
    // (or the groups column) really has it; otherwise Right, Left and Back reach nothing.
    var listFocused by remember { mutableStateOf(false) }
    var groupsFocused by remember { mutableStateOf(false) }
    LaunchedEffect(showSchedule, showGroups) {
        if (!showSchedule && !showGroups) repeat(40) { if (listFocused) return@LaunchedEffect; runCatching { first.requestFocus() }; withFrameNanos { } }
    }
    LaunchedEffect(showGroups) { if (showGroups) repeat(40) { if (groupsFocused) return@LaunchedEffect; runCatching { groupFocus.requestFocus() }; withFrameNanos { } } }
    Row(
        modifier.fillMaxHeight()
            .background(Brush.horizontalGradient(listOf(LotSurface.Surface.copy(alpha = 0.96f), LotSurface.Surface.copy(alpha = 0.85f))))
            .onPreviewKeyEvent { e ->
                if (e.key != Key.Back && e.key != Key.Escape) return@onPreviewKeyEvent false
                if (e.type == KeyEventType.KeyUp) when {
                    showSchedule -> showSchedule = false
                    showGroups -> showGroups = false
                    else -> app.miniGuide = false
                }
                true
            },
    ) {
        if (showGroups) {
            val filters = app.guideFilters
            val current = filters.indexOf(app.filter).coerceAtLeast(0)
            LazyColumn(
                Modifier.width(320.dp).fillMaxHeight().onFocusChanged { groupsFocused = it.hasFocus },
                state = rememberLazyListState(initialFirstVisibleItemIndex = (current - 4).coerceAtLeast(0)),
                contentPadding = PaddingValues(LotSpace.l),
                verticalArrangement = Arrangement.spacedBy(LotSpace.xs),
            ) {
                items(filters.size, key = { "g$it" }) { i ->
                    val f = filters[i]
                    OverlayItem(if (i == current) Modifier.focusRequester(groupFocus) else Modifier, selected = i == current, onClick = {
                        app.filter = f; showGroups = false
                    }) { Text(f.label(), style = LotType.BodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
        Column(Modifier.width(520.dp).fillMaxHeight().padding(vertical = LotSpace.l)) {
            Text(
                listOfNotNull(app.playlists.firstOrNull()?.name, app.filter.label()).joinToString(" · "),
                Modifier.padding(horizontal = LotSpace.l, vertical = LotSpace.s),
                style = LotType.Label, color = LotSurface.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            LazyColumn(
                Modifier.onFocusChanged { listFocused = it.hasFocus },
                state = listState,
                contentPadding = PaddingValues(horizontal = LotSpace.m, vertical = LotSpace.xs),
                verticalArrangement = Arrangement.spacedBy(LotSpace.xs),
            ) {
                items(channels.size, key = { channels[it].id.value }) { i ->
                    val c = channels[i]
                    // Worked out per visible row only, so a 20,000-channel lineup costs nothing extra.
                    val nowAiring = app.schedules[c.id]?.firstOrNull { it.covers(now) }
                    OverlayItem(
                        Modifier
                            .then(if (i == start) Modifier.focusRequester(first) else Modifier)
                            .onFocusChanged { if (it.isFocused) focused = c }
                            .onPreviewKeyEvent { e ->
                                when {
                                    e.key == Key.DirectionRight && e.type == KeyEventType.KeyDown -> { focused = c; showSchedule = true; showGroups = false; false }
                                    e.key == Key.DirectionLeft && e.type == KeyEventType.KeyDown && !showGroups -> { showSchedule = false; showGroups = true; true }
                                    else -> false
                                }
                            },
                        selected = c.id == app.playing,
                        onClick = { app.miniGuide = false; app.guarded(c) { app.tune(c, SystemClock.uptimeMillis()) } },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LotSpace.m)) {
                            ChannelLogo(c.logoUrl, c.name, 44.dp, seed = c.id.value)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("${c.displayNumber.orEmpty()}  ${c.name}".trim(), style = LotType.BodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(nowAiring?.title ?: "No listings", style = LotType.Label, color = Purple.Accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (nowAiring != null) Bar(progress(nowAiring, now), Modifier.fillMaxWidth().padding(top = 2.dp))
                            }
                            if (c.id == app.playing) Text("▶", style = LotType.Label, color = Purple.Accent)
                        }
                    }
                }
            }
        }
        val sc = focused
        if (showSchedule && sc != null) ChannelScheduleColumn(app, sc)
    }
}

@Composable
private fun ChannelScheduleColumn(app: AppState, channel: Channel) {
    val now = app.clock
    val zone = app.displayZone
    val airings = app.schedules[channel.id].orEmpty()
    val today = now.atZone(zone).toLocalDate()
    val dayFmt = DateTimeFormatter.ofPattern("EEEE, MMMM d")
    val firstLive = airings.indexOfFirst { it.covers(now) || it.start.isAfter(now) }.coerceAtLeast(0)
    val focusLive = remember { FocusRequester() }
    LaunchedEffect(channel.id) { repeat(12) { if (runCatching { focusLive.requestFocus() }.isSuccess) return@LaunchedEffect; withFrameNanos { } } }
    Column(Modifier.width(440.dp).fillMaxHeight().padding(vertical = LotSpace.l)) {
        Row(Modifier.padding(horizontal = LotSpace.l, vertical = LotSpace.s), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LotSpace.m)) {
            ChannelLogo(channel.logoUrl, channel.name, 36.dp, seed = channel.id.value)
            Text("${channel.displayNumber.orEmpty()} ${channel.name}".trim(), style = LotType.BodyStrong, color = LotSurface.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (airings.isEmpty()) {
            Text("No listings for this channel", Modifier.padding(LotSpace.l), style = LotType.Body, color = LotSurface.TextSecondary)
            return@Column
        }
        fun dayLabel(day: java.time.LocalDate) =
            when (day) { today -> "Today"; today.plusDays(1) -> "Tomorrow"; today.minusDays(1) -> "Yesterday"; else -> dayFmt.format(day) }
        val listState = rememberLazyListState(initialFirstVisibleItemIndex = (firstLive - 2).coerceAtLeast(0))
        // The day of the top visible airing stays pinned above the list, so "Today" never scrolls away
        // half-cut; later days still get a "Tomorrow" divider inside the list.
        val topDay by remember(airings, zone) {
            derivedStateOf { airings.getOrNull(listState.firstVisibleItemIndex)?.start?.atZone(zone)?.toLocalDate() ?: today }
        }
        Text(dayLabel(topDay), Modifier.padding(start = LotSpace.l, top = LotSpace.xs, bottom = LotSpace.xs),
            style = LotType.Label, color = Purple.Accent)
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = LotSpace.m),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(airings.size, key = { airings[it].id }) { i ->
                val a = airings[i]
                val day = a.start.atZone(zone).toLocalDate()
                val prevDay = airings.getOrNull(i - 1)?.let { it.start.atZone(zone).toLocalDate() }
                Column {
                    if (prevDay != null && prevDay != day) Text(
                        dayLabel(day),
                        Modifier.padding(start = LotSpace.m, top = LotSpace.s, bottom = 2.dp),
                        style = LotType.Label, color = Purple.Accent,
                    )
                    OverlayItem(
                        if (i == firstLive) Modifier.focusRequester(focusLive) else Modifier,
                        selected = a.covers(now),
                        onClick = {
                            val t = SystemClock.uptimeMillis()
                            if (a.covers(now)) { app.miniGuide = false; app.guarded(channel) { app.tune(channel, t) } }
                            else { app.miniGuide = false; app.go(Screen.Details(Browse.details(channel, a, now, channel.id in app.favorites))) }
                        },
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(LotSpace.m)) {
                            Text(TimeLabels.clock(a.start, zone), Modifier.width(92.dp), style = LotType.Label, maxLines = 1)
                            Text(a.title, style = LotType.BodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/** TiviMate 1546: the banner across the top on a channel change or Info, and the programme bar along the bottom. */
@Composable
fun PlayerTopBanner(app: AppState, channel: Channel, modifier: Modifier = Modifier) {
    val now = app.clock
    val zone = app.displayZone
    val list = app.schedules[channel.id].orEmpty()
    val cur = list.firstOrNull { it.covers(now) }
    val next = cur?.let { c -> list.firstOrNull { !it.start.isBefore(c.end) } } ?: list.firstOrNull { it.start.isAfter(now) }
    val stats = app.stats()
    val badges = buildList {
        stats?.videoFormat?.split(' ')?.forEach { part ->
            if (PLAYERTIVIMATE_RX0.matches(part)) add(part)
            if (part.endsWith("fps", ignoreCase = true)) add(part.uppercase().replace("FPS", " FPS"))
        }
        stats?.audio?.let { add(it.uppercase()) }
        if (channel.catchup != null) add("CATCH-UP")
    }
    Box(modifier.fillMaxSize()) {
        Row(
            Modifier.align(Alignment.TopCenter).padding(horizontal = 48.dp, vertical = 27.dp).fillMaxWidth()
                .background(LotSurface.Glass, LotShape.Panel).padding(horizontal = LotSpace.xl, vertical = LotSpace.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LotSpace.xl),
        ) {
            Column(Modifier.width(150.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LotSpace.s)) {
                    Text(channel.displayNumber.orEmpty(), style = LotType.Title, color = LotSurface.TextPrimary, maxLines = 1)
                    ChannelLogo(channel.logoUrl, channel.name, 48.dp, seed = channel.id.value)
                }
                Text(channel.name, style = LotType.Label, color = LotSurface.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(cur?.title ?: channel.name, style = LotType.Headline, color = LotSurface.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LotSpace.s)) {
                    if (cur != null) {
                        Text("${TimeLabels.clock(cur.start, zone)} – ${TimeLabels.clock(cur.end, zone)}", style = LotType.Label, color = LotSurface.TextSecondary, maxLines = 1)
                        Bar(progress(cur, now), Modifier.width(72.dp))
                        Text("${minutesLeft(cur, now)} min left", style = LotType.Label, color = LotSurface.TextSecondary, maxLines = 1)
                    } else Text("No listings", style = LotType.Label, color = LotSurface.TextSecondary)
                    channel.groups.firstOrNull()?.let { Text("· $it", style = LotType.Label, color = LotSurface.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    badges.forEach { b ->
                        Text(b, Modifier.background(Purple.Focused.copy(alpha = 0.35f), LotShape.Pill).padding(horizontal = LotSpace.s, vertical = 1.dp),
                            style = LotType.Caption, color = LotSurface.TextPrimary, maxLines = 1)
                    }
                }
                if (next != null) Text("${TimeLabels.clock(next.start, zone)} – ${TimeLabels.clock(next.end, zone)}   ${next.title}",
                    style = LotType.Label, color = LotSurface.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // The clock on its own line, large, with the date under it (TiviMate's top-right corner).
            Column(horizontalAlignment = Alignment.End) {
                Text(TimeLabels.clock(now, zone), style = LotType.Title, color = LotSurface.TextPrimary, maxLines = 1)
                Text(DateTimeFormatter.ofPattern("EEE, MMM d").format(now.atZone(zone).toLocalDate()),
                    style = LotType.Label, color = LotSurface.TextSecondary, maxLines = 1)
            }
        }
        // TiviMate's logo strip: the channels either side of this one, so a zap shows where you are in the list.
        val lineup = app.visibleChannels
        val at = lineup.indexOfFirst { it.id == channel.id }
        val strip = if (at < 0) emptyList() else (-3..3).mapNotNull { d -> lineup.getOrNull(at + d)?.let { d to it } }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))))
                .padding(horizontal = 48.dp, vertical = 27.dp),
            verticalArrangement = Arrangement.spacedBy(LotSpace.s),
        ) {
            if (strip.size > 1) Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(LotSpace.l, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                strip.forEach { (d, c) ->
                    val here = d == 0
                    Column(
                        Modifier.width(96.dp)
                            .background(if (here) Purple.Focused.copy(alpha = 0.55f) else Color.Transparent, LotShape.Card)
                            .padding(vertical = LotSpace.xs),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ChannelLogo(c.logoUrl, c.name, if (here) 48.dp else 36.dp, seed = c.id.value)
                        Text(c.displayNumber ?: c.name, style = LotType.Caption,
                            color = if (here) LotSurface.TextPrimary else LotSurface.TextSecondary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (cur != null) {
            Bar(progress(cur, now), Modifier.fillMaxWidth(), color = Purple.Accent)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(TimeLabels.clock(cur.start, zone), style = LotType.Label, color = LotSurface.TextPrimary)
                Spacer(Modifier.weight(1f))
                Text("LIVE", Modifier.background(Purple.Live, LotShape.Pill).padding(horizontal = LotSpace.s, vertical = 1.dp), style = LotType.Caption, color = Color.White)
                Spacer(Modifier.width(LotSpace.m))
                Text(TimeLabels.clock(cur.end, zone), style = LotType.Label, color = LotSurface.TextPrimary)
            }
            }
        }
    }
}

/** One item on the player's bottom menu bar (TiviMate 1547-1550). */
data class BarItem(val glyph: String, val label: String, val onClick: () -> Unit)

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun PlayerMenuBar(items: List<BarItem>, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val first = remember { FocusRequester() }
    var barFocused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { repeat(40) { if (barFocused) return@LaunchedEffect; runCatching { first.requestFocus() }; withFrameNanos { } } }
    // Size the items so a whole number of them fills the width: no label sits half off the screen edge.
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
    val gap = LotSpace.s
    val usable = maxWidth - 96.dp
    // Wide enough that every label fits on one line ("Movies & Series", "Audio and subtitles").
    val count = ((usable + gap) / (150.dp + gap)).toInt().coerceAtLeast(1)
    val itemWidth = (usable - gap * (count - 1)) / count
    val stepPx = with(androidx.compose.ui.platform.LocalDensity.current) { (itemWidth + gap).toPx() }
    // Scroll by whole items (no TV pivot), inside side margins that are outside the scrolling area, so the
    // row always shows whole items, never a label cut at an edge.
    val wholeItems = remember(stepPx) {
        object : androidx.compose.foundation.gestures.BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val d = when {
                    offset < 0f -> offset
                    offset + size > containerSize -> offset + size - containerSize
                    else -> 0f
                }
                return when {
                    d > 0.5f -> kotlin.math.ceil((d - 0.5f) / stepPx) * stepPx
                    d < -0.5f -> kotlin.math.floor((d + 0.5f) / stepPx) * stepPx
                    else -> 0f
                }
            }
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides wholeItems) {
    LazyRow(
        Modifier.fillMaxWidth()
            .onFocusChanged { barFocused = it.hasFocus }
            .background(Brush.verticalGradient(0f to Color.Transparent, 0.3f to Color.Black.copy(alpha = 0.75f), 1f to Color.Black.copy(alpha = 0.9f)))
            // Bottom padding keeps the labels inside the 5% title-safe area of the screen.
            .padding(top = LotSpace.l, bottom = LotSpace.l + 27.dp)
            .padding(horizontal = 48.dp)
            .onPreviewKeyEvent { e ->
                if (e.key == Key.Back || e.key == Key.Escape || e.key == Key.Menu) { if (e.type == KeyEventType.KeyUp) onClose(); true } else false
            },
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        items(items.size) { i ->
            val item = items[i]
            var hasFocus by remember { mutableStateOf(false) }
            Surface(
                onClick = item.onClick,
                modifier = Modifier.width(itemWidth).then(if (i == 0) Modifier.focusRequester(first) else Modifier).onFocusChanged { hasFocus = it.isFocused },
                shape = ClickableSurfaceDefaults.shape(shape = LotShape.Card),
                colors = ClickableSurfaceDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Color.Transparent, contentColor = LotSurface.TextPrimary, focusedContentColor = LotSurface.TextPrimary),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
            ) {
                Column(Modifier.fillMaxWidth().padding(vertical = LotSpace.s), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(LotSpace.s)) {
                    Box(
                        Modifier.size(48.dp).background(if (hasFocus) Purple.Focused else Color.Transparent, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Text(item.glyph, style = LotType.Title, color = if (hasFocus) LotSurface.OnFocused else Color.White, maxLines = 1) }
                    // Always white: the bar sits on video under a dark scrim, in every theme (light ones included).
                    Text(item.label, style = LotType.Label, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
    }
    }
}
