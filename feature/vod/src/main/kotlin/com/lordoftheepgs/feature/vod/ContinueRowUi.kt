@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.lordoftheepgs.feature.vod

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LotFocus
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.ingest.ContinueEntry

private fun ContinueEntry.title(): String = when (this) {
    is ContinueEntry.Channel -> recent.name
    is ContinueEntry.Movie -> item.movie.name
    is ContinueEntry.Episode -> item.ref.series.name
    is ContinueEntry.Recording -> resume.title
}

private fun ContinueEntry.subtitle(): String = when (this) {
    is ContinueEntry.Channel -> listOfNotNull("Live", recent.number).joinToString(" · ")
    is ContinueEntry.Movie -> "Movie"
    is ContinueEntry.Episode -> "S${item.ref.episode.season} E${item.ref.episode.number} · ${item.ref.episode.title}"
    is ContinueEntry.Recording -> "Recording · ${resume.channelName}"
}

private fun ContinueEntry.image(): String? = when (this) {
    is ContinueEntry.Channel -> recent.logoUrl
    is ContinueEntry.Movie -> item.movie.icon
    is ContinueEntry.Episode -> item.ref.episode.image ?: item.ref.series.cover
    is ContinueEntry.Recording -> null
}

/**
 * One horizontal row of 16:9 cards for everything the viewer can pick back up: live channels,
 * movies, episodes and recordings, newest first (see [com.lordoftheepgs.core.ingest.ContinueRow.merge]).
 * Draws nothing when [entries] is empty. Cards with progress show a thin violet bar at the bottom.
 * The row applies no outer safe-area padding: put it inside a screen that already has it.
 */
@Composable
fun ContinueRow(
    entries: List<ContinueEntry>,
    onOpen: (ContinueEntry) -> Unit,
    modifier: Modifier = Modifier,
    title: String? = "Continue",
    cardWidth: androidx.compose.ui.unit.Dp = 280.dp,
) {
    if (entries.isEmpty()) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(LotSpace.m)) {
        if (title != null) Text(title, style = LotType.Headline, color = LotSurface.TextPrimary)
        LazyRow(
            modifier = Modifier.fillMaxWidth().focusRestorer(),
            horizontalArrangement = Arrangement.spacedBy(LotSpace.l),
            contentPadding = PaddingValues(vertical = LotSpace.l, horizontal = LotSpace.s),
        ) {
            items(entries, key = { it.key }) { e -> ContinueCard(e, { onOpen(e) }, cardWidth) }
        }
    }
}

@Composable
private fun ContinueCard(entry: ContinueEntry, onClick: () -> Unit, width: androidx.compose.ui.unit.Dp) {
    val title = entry.title()
    val subtitle = entry.subtitle()
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(LotShape.Card),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = LotSurface.Surface,
            focusedContainerColor = LotSurface.Raised,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = LotFocus.CardScale),
        glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(LotFocus.Glow, LotFocus.GlowElevation)),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(LotFocus.BorderWidth, LotFocus.Border), shape = LotShape.Card),
        ),
        modifier = Modifier.width(width).aspectRatio(16f / 9f).semantics { contentDescription = "$title, $subtitle" },
    ) {
        Box(Modifier.fillMaxSize()) {
            PosterArt(title, entry.image(), Modifier.fillMaxSize())
            Column(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(LotSpace.m),
                verticalArrangement = Arrangement.spacedBy(LotSpace.xs),
            ) {
                Text(title, style = LotType.BodyStrong, color = LotSurface.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = LotType.Label, color = LotSurface.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            entry.progress?.let { ProgressBar(it, Modifier.align(Alignment.BottomStart)) }
        }
    }
}
