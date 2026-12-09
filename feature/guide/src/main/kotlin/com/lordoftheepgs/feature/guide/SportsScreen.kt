@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.lordoftheepgs.feature.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.lordoftheepgs.core.model.SportsEvent
import com.lordoftheepgs.core.model.TimeLabels
import java.time.Instant
import java.time.ZoneId

/**
 * Live and upcoming sports, live first (the order [com.lordoftheepgs.core.model.SportsView.events] returns).
 * Events with a favourite team show a "Favourite" tag. [onSelect] should tune a live event or open programme details.
 * Standalone full screen: it applies the safe area itself.
 */
@Composable
fun SportsScreen(
    events: List<SportsEvent>,
    now: Instant,
    zone: ZoneId,
    onSelect: (SportsEvent) -> Unit,
    modifier: Modifier = Modifier,
    onManageTeams: (() -> Unit)? = null,
    onBrowseGuide: (() -> Unit)? = null,
) {
    if (events.isEmpty()) {
        EmptyState(
            "No sports on right now", "Live games and matches in the next two days will show here.", modifier,
            actionLabel = onBrowseGuide?.let { "Browse the guide" }, onAction = onBrowseGuide,
        )
        return
    }
    val first = remember { FocusRequester() }
    LaunchedEffect(events.firstOrNull()?.airing?.id) {
        repeat(12) {
            if (runCatching { first.requestFocus() }.isSuccess) return@LaunchedEffect
            withFrameNanos { }
        }
    }
    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(LotSpace.l)) {
        Text("Sports", style = LotType.Title, color = LotSurface.TextPrimary)
        LazyColumn(Modifier.fillMaxWidth().weight(1f).focusRestorer(), verticalArrangement = Arrangement.spacedBy(LotSpace.s), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = LotSpace.s)) {
            items(events, key = { it.airing.id + "|" + it.channel.id.value }) { e ->
                val a = e.airing
                val time = if (e.live) "Live" else TimeLabels.clock(a.start, zone)
                val ch = channelLabel(e.channel.displayNumber, e.channel.name)
                ListRow(
                    onClick = { onSelect(e) },
                    description = listOfNotNull(a.title, ch, time, e.favourite?.let { "favorite team $it" }).joinToString(". "),
                    modifier = if (e === events.first()) Modifier.focusRequester(first) else Modifier,
                ) {
                    Text(time, style = if (e.live) LotType.BodyStrong else LotType.Label, color = if (e.live) com.lordoftheepgs.core.designsystem.Purple.Live else LotSurface.TextSecondary, modifier = Modifier.width(96.dp), maxLines = 1)
                    Column(Modifier.weight(1f)) {
                        Text(a.title, style = LotType.BodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(ch, style = LotType.Label, color = LotSurface.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (e.favourite != null) Badge("Favorite")
                    // The time column already reads "Live", so no second LIVE badge (one signal, Apple-style).
                }
            }
        }
        onManageTeams?.let { com.lordoftheepgs.core.designsystem.LotButton("Favorite teams", it) }
    }
}
