@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.lordoftheepgs.feature.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.EmptyState
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.AiringState
import com.lordoftheepgs.core.model.Browse
import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ScheduleDays
import com.lordoftheepgs.core.model.TimeLabels
import java.time.Instant
import java.time.ZoneId

/**
 * One channel's schedule as a vertical list grouped by day (Today, Tomorrow, then weekday and date).
 * Focus starts on the airing on now (or the next one). Standalone full screen: it applies the safe area itself.
 * [followed] holds ids of airings that match a followed show; they show a "Following" tag.
 */
@Composable
fun ChannelScheduleScreen(
    channel: Channel,
    airings: List<Airing>,
    now: Instant,
    zone: ZoneId,
    onSelect: (Airing) -> Unit,
    modifier: Modifier = Modifier,
    followed: Set<String> = emptySet(),
) {
    val days = remember(airings, now, zone) { ScheduleDays.group(airings, now, zone) }
    val target = remember(airings, now) {
        airings.sortedBy { it.start }.let { s -> s.firstOrNull { it.covers(now) } ?: s.firstOrNull { it.start.isAfter(now) } ?: s.lastOrNull() }
    }
    // Index of the target in the flattened list (day headers count as items).
    val targetIndex = remember(days, target) {
        var i = 0
        var found = 0
        for (d in days) {
            i++
            for (a in d.airings) { if (a.id == target?.id) found = i; i++ }
        }
        found
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (targetIndex - 1).coerceAtLeast(0))
    val focus = remember { FocusRequester() }
    LaunchedEffect(target?.id) {
        repeat(12) {
            if (runCatching { focus.requestFocus() }.isSuccess) return@LaunchedEffect
            withFrameNanos { }
        }
    }
    if (airings.isEmpty()) {
        EmptyState("No schedule for this channel", "The guide has no listings for it yet. Try refreshing the guide in Settings.", modifier)
        return
    }
    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(LotSpace.l)) {
        Text(channelLabel(channel.displayNumber, channel.name), style = LotType.Title, color = LotSurface.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        run {
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f).focusRestorer(),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(LotSpace.s), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp)
) {
                days.forEach { day ->
                    item(key = "day:${day.date}") {
                        Text(day.label, style = LotType.Headline, color = LotSurface.TextPrimary, modifier = Modifier.padding(top = LotSpace.m, bottom = LotSpace.xs))
                    }
                    items(day.airings.size, key = { day.airings[it].id }) { idx ->
                        val a = day.airings[idx]
                        val state = Browse.state(a, channel, now)
                        val isFollowed = a.id in followed
                        val time = TimeLabels.clock(a.start, zone)
                        val tag = when (state) {
                            AiringState.Live -> "live"
                            AiringState.CatchUp -> "catch-up available"
                            AiringState.Past -> "ended"
                            AiringState.Upcoming -> ""
                        }
                        ListRow(
                            onClick = { onSelect(a) },
                            description = listOf(a.title, time, tag, if (isFollowed) "following" else "").filter { it.isNotEmpty() }.joinToString(". "),
                            modifier = if (a.id == target?.id) Modifier.focusRequester(focus) else Modifier,
                            dim = state == AiringState.Past,
                        ) {
                            Text(time, style = LotType.Label, color = LotSurface.TextSecondary, modifier = Modifier.width(96.dp), maxLines = 1)
                            Text(a.title, style = LotType.BodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            if (isFollowed) Badge("Following")
                            when (state) {
                                AiringState.Live -> Badge("LIVE", accent = true)
                                AiringState.CatchUp -> Badge("Catch-up")
                                else -> {}
                            }
                        }
                    }
                }
            }
        }
    }
}
