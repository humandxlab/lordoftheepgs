package com.lordoftheepgs.feature.guide

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LocalGuideColors
import com.lordoftheepgs.core.designsystem.LotButton
import com.lordoftheepgs.core.designsystem.LotFocus
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.designsystem.Purple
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
    is ChannelFilter.Smart -> view.label
}

/**
 * Filter chips above the guide: quiet text pills. Selected is filled violet; focus lifts with border and glow.
 * [fit] shows only the chips that fit whole (the selected one always among them) instead of a scrolling row, so
 * no chip is ever cut to a letter against whatever sits beside the row; every group is still in the Back panel.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun FilterChips(filters: List<ChannelFilter>, selected: ChannelFilter, onSelect: (ChannelFilter) -> Unit, modifier: Modifier = Modifier, fit: Boolean = false) {
    if (fit) {
        val shown = remember(filters, selected) {
            val head = filters.take(10)
            if (selected in head || selected !in filters) head else head.dropLast(1) + selected
        }
        val gap = LotSpace.s
        androidx.compose.ui.layout.Layout(
            content = { shown.forEach { f -> FilterChip(f, f == selected, onSelect) } },
            modifier = modifier.focusRestorer().padding(vertical = LotSpace.s, horizontal = LotSpace.s),
        ) { measurables, constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val placeables = measurables.map { it.measure(loose) }
            val gapPx = gap.roundToPx()
            val selIndex = shown.indexOf(selected)
            // Keep whole chips from the left; the selected chip claims its room first.
            val keep = BooleanArray(placeables.size)
            var used = 0
            if (selIndex >= 0 && placeables[selIndex].width <= constraints.maxWidth) { keep[selIndex] = true; used = placeables[selIndex].width }
            placeables.forEachIndexed { i, p ->
                if (keep[i]) return@forEachIndexed
                val need = p.width + gapPx
                if (used + need <= constraints.maxWidth) { keep[i] = true; used += need }
            }
            val height = placeables.maxOfOrNull { it.height } ?: 0
            layout(constraints.maxWidth, height) {
                var x = 0
                placeables.forEachIndexed { i, p -> if (keep[i]) { p.placeRelative(x, (height - p.height) / 2); x += p.width + gapPx } }
            }
        }
        return
    }
    LazyRow(
        modifier.focusRestorer(),
        horizontalArrangement = Arrangement.spacedBy(LotSpace.s),
        contentPadding = PaddingValues(vertical = LotSpace.s, horizontal = LotSpace.s),
    ) {
        items(filters, key = { it.label() }) { f -> FilterChip(f, f == selected, onSelect) }
    }
}

@Composable
private fun FilterChip(f: ChannelFilter, isSelected: Boolean, onSelect: (ChannelFilter) -> Unit) {
    val colors = LocalGuideColors.current
    Surface(
        onClick = { onSelect(f) },
        modifier = Modifier.semantics { this.selected = isSelected },
        shape = ClickableSurfaceDefaults.shape(LotShape.Pill),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isSelected) Purple.Primary.copy(alpha = 0.4f) else Color.Transparent,
            contentColor = if (isSelected) LotSurface.TextPrimary else LotSurface.TextSecondary,
            focusedContainerColor = colors.focusedCell,
            focusedContentColor = LotSurface.OnFocused,
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border.None,
            focusedBorder = Border(BorderStroke(LotFocus.BorderWidth, LotFocus.Border), shape = LotShape.Pill),
        ),
        glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(LotFocus.Glow, LotFocus.GlowElevation)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = LotFocus.ButtonScale),
    ) {
        Text(f.label(), Modifier.padding(horizontal = LotSpace.l, vertical = LotSpace.s), style = LotType.Label, maxLines = 1)
    }
}

/** The Now & Next list: logo, channel, what's on with a progress bar, then what's next. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun NowNextList(rows: List<NowNextRow>, zone: ZoneId, onSelect: (NowNextRow) -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalGuideColors.current
    val first = remember { FocusRequester() }
    LazyColumn(
        modifier.focusRestorer(),
        verticalArrangement = Arrangement.spacedBy(LotSpace.s),
        contentPadding = PaddingValues(vertical = LotSpace.s, horizontal = LotSpace.s),
    ) {
        items(rows, key = { it.channel.id.value }) { row ->
            val current = row.now
            val next = row.next
            val summary = buildString {
                append("${row.channel.name}, ")
                append(if (current != null) "${current.title}, ${row.minutesLeft} minutes left" else "listings unavailable")
                if (next != null) append(", next ${next.title} at ${TimeLabels.clock(next.start, zone)}")
            }
            Surface(
                onClick = { onSelect(row) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .then(if (row === rows.first()) Modifier.focusRequester(first) else Modifier)
                    .semantics(mergeDescendants = true) { contentDescription = summary },
                shape = ClickableSurfaceDefaults.shape(LotShape.Card),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = colors.cell,
                    focusedContainerColor = colors.focusedCell,
                    contentColor = LotSurface.TextPrimary,
                    focusedContentColor = LotSurface.OnFocused,
                ),
                border = ClickableSurfaceDefaults.border(
                    border = Border.None,
                    focusedBorder = Border(BorderStroke(LotFocus.BorderWidth, LotFocus.Border), shape = LotShape.Card),
                ),
                glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(LotFocus.Glow, LotFocus.GlowElevation)),
                scale = ClickableSurfaceDefaults.scale(focusedScale = LotFocus.CellScale),
            ) {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = LotSpace.l),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(LotSpace.l),
                ) {
                    ChannelLogoTile(row.channel)
                    Column(Modifier.width(180.dp)) {
                        Text(row.channel.displayNumber.orEmpty(), style = LotType.Label, color = LotSurface.TextTertiary, maxLines = 1)
                        Text(row.channel.name, style = LotType.BodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Column(Modifier.weight(1.4f), verticalArrangement = Arrangement.spacedBy(LotSpace.s)) {
                        Text(current?.title ?: "Listings unavailable", style = LotType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Box(Modifier.fillMaxWidth().height(3.dp).background(LotSurface.Ink.copy(alpha = 0.12f), LotShape.Pill)) {
                            val p = (row.progress ?: 0f).coerceIn(0f, 1f)
                            if (current != null) Box(Modifier.fillMaxHeight().fillMaxWidth(p).background(colors.nowLine, LotShape.Pill))
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        if (next != null) {
                            Text("Next · ${TimeLabels.clock(next.start, zone)}", style = LotType.Label, color = LotSurface.TextTertiary, maxLines = 1)
                            Text(next.title, style = LotType.Body, color = LotSurface.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(rows.isEmpty()) { if (rows.isNotEmpty()) runCatching { first.requestFocus() } }
}

fun DetailAction.label(): String = when (this) {
    DetailAction.Watch -> "Watch"
    DetailAction.StartOver -> "Start over"
    DetailAction.PlayFromStart -> "Play from start"
    DetailAction.AddToFavorites -> "Add to Favorites"
    DetailAction.RemoveFromFavorites -> "Remove from Favorites"
    DetailAction.Remind -> "Remind me"
    DetailAction.Record -> "Record"
    DetailAction.Follow -> "Follow show"
}

/**
 * Programme details as a full-screen layout: a left scrim over whatever is behind, then title, one
 * metadata line, a short synopsis and the actions (primary first, focused on entry). Applies the safe area itself.
 */
@Composable
fun ProgrammeDetailsPanel(details: ProgrammeDetails, zone: ZoneId, onAction: (DetailAction) -> Unit, modifier: Modifier = Modifier) {
    val a = details.airing
    val primary = remember { FocusRequester() }
    val state = when (details.state) {
        AiringState.Live -> "Live"
        AiringState.CatchUp -> "Catch-up"
        AiringState.Upcoming -> null
        AiringState.Past -> "Ended"
    }
    val meta = listOfNotNull(
        "${details.channel.displayNumber.orEmpty()} ${details.channel.name}".trim(),
        "${TimeLabels.clock(a.start, zone)} – ${TimeLabels.clock(a.end, zone)}",
        state,
    ).joinToString(" · ")
    Box(
        modifier.fillMaxSize().background(
            Brush.horizontalGradient(0f to Purple.Background.copy(alpha = 0.96f), 0.55f to Purple.Background.copy(alpha = 0.85f), 1f to Color.Transparent),
        ),
    ) {
        Column(
            Modifier.fillMaxHeight().width(720.dp).padding(LotSpace.Safe),
            verticalArrangement = Arrangement.spacedBy(LotSpace.m, Alignment.CenterVertically),
        ) {
            Text(a.title, style = LotType.Display, color = LotSurface.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(meta, style = LotType.BodyStrong, color = LotSurface.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            a.description?.let { Text(it, style = LotType.Body, color = LotSurface.TextSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis) }
            Spacer(Modifier.height(LotSpace.s))
            Row(horizontalArrangement = Arrangement.spacedBy(LotSpace.m)) {
                details.actions.forEachIndexed { i, action ->
                    LotButton(
                        action.label(),
                        onClick = { onAction(action) },
                        modifier = if (i == 0) Modifier.focusRequester(primary) else Modifier,
                        primary = i == 0,
                    )
                }
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { primary.requestFocus() } }
}
