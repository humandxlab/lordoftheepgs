@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.lordoftheepgs.feature.vod

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.lordoftheepgs.core.designsystem.LotButton
import com.lordoftheepgs.core.designsystem.LotFocus
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.ingest.Episode
import com.lordoftheepgs.core.ingest.ResumePoint
import com.lordoftheepgs.core.ingest.Series
import com.lordoftheepgs.core.ingest.SeriesInfo
import com.lordoftheepgs.core.ingest.VodBrowser
import com.lordoftheepgs.core.ingest.VodInfo
import com.lordoftheepgs.core.ingest.VodStream

/** Full-screen backdrop with a left scrim so text stays readable over any picture. */
@Composable
private fun Backdrop(art: String?, modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(LotSurface.Background)) {
        if (!art.isNullOrBlank()) {
            AsyncImage(
                model = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopEnd,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(0f to LotSurface.Background, 0.45f to LotSurface.Background.copy(alpha = 0.92f), 1f to LotSurface.Background.copy(alpha = 0.35f)),
            ),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.6f to Color.Transparent, 1f to LotSurface.Background.copy(alpha = 0.9f)),
            ),
        )
        content()
    }
}

@Composable
fun MovieDetailsScreen(
    movie: VodStream,
    info: VodInfo?,
    resume: ResumePoint?,
    isFavorite: Boolean,
    onPlay: (fromMs: Long) -> Unit,
    onFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestWhenReady() }
    val canResume = resume != null && resume.shouldResume()
    Backdrop(info?.backdrop?.takeIf { it.isNotBlank() } ?: movie.icon, modifier) {
        Column(
            Modifier.align(Alignment.CenterStart).width(620.dp),
            verticalArrangement = Arrangement.spacedBy(LotSpace.m),
        ) {
            Text(movie.name, style = LotType.Display, color = LotSurface.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = listOfNotNull(
                info?.releaseDate?.takeIf { it.isNotBlank() },
                info?.genre?.takeIf { it.isNotBlank() },
                info?.durationSecs?.takeIf { it > 0 }?.let { "${it / 60} min" },
                movie.rating?.takeIf { it > 0 }?.let { "Rating %.1f".format(it) },
            ).joinToString(" · ")
            if (meta.isNotEmpty()) Text(meta, style = LotType.Body, color = LotSurface.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            info?.plot?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = LotType.Body, color = LotSurface.TextPrimary, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(LotSpace.m), modifier = Modifier.padding(top = LotSpace.m)) {
                if (canResume && resume != null) {
                    LotButton("Resume from ${formatTime(resume.positionMs)}", { onPlay(resume.positionMs) }, Modifier.focusRequester(focus), primary = true)
                    LotButton("Play from start", { onPlay(0L) })
                } else {
                    LotButton("Play", { onPlay(0L) }, Modifier.focusRequester(focus), primary = true)
                }
                LotButton(if (isFavorite) "Remove from Favorites" else "Add to Favorites", onFavorite)
            }
        }
    }
}

@Composable
fun SeriesDetailsScreen(
    series: Series,
    seriesInfo: SeriesInfo?,
    resume: Map<Long, ResumePoint>,
    onPlayEpisode: (episode: Episode, fromMs: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val seasons = remember(seriesInfo) { seriesInfo?.seasons.orEmpty() }
    var selected by remember(seriesInfo) { mutableIntStateOf(seasons.firstOrNull()?.number ?: 0) }
    val episodes = remember(seriesInfo, selected) { seriesInfo?.episodes?.get(selected).orEmpty() }
    val next = remember(seriesInfo, resume) { seriesInfo?.let { VodBrowser.episodeToPlay(it, resume) } }
    val focus = remember { FocusRequester() }
    LaunchedEffect(next?.id) { if (next != null) focus.requestWhenReady() }

    Backdrop(series.cover, modifier) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(LotSpace.m)) {
            Column(Modifier.width(620.dp), verticalArrangement = Arrangement.spacedBy(LotSpace.s)) {
                Text(series.name, style = LotType.Display, color = LotSurface.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val meta = listOfNotNull(
                    "Series",
                    series.genre?.takeIf { it.isNotBlank() },
                    seasons.size.takeIf { it > 0 }?.let { if (it == 1) "1 season" else "$it seasons" },
                    series.rating?.takeIf { it > 0 }?.let { "Rating %.1f".format(it) },
                ).joinToString(" · ")
                Text(meta, style = LotType.Body, color = LotSurface.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                series.plot?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = LotType.Body, color = LotSurface.TextPrimary, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                if (next != null) {
                    val p = resume[next.id]
                    val from = if (p != null && p.shouldResume()) p.positionMs else 0L
                    Row(horizontalArrangement = Arrangement.spacedBy(LotSpace.m), modifier = Modifier.padding(top = LotSpace.s)) {
                        LotButton(
                            text = (if (from > 0) "Resume" else "Play") + " Season ${next.season} Episode ${next.number}",
                            onClick = { onPlayEpisode(next, from) },
                            modifier = Modifier.focusRequester(focus),
                            primary = true,
                        )
                        if (from > 0) LotButton("Play from start", { onPlayEpisode(next, 0L) })
                    }
                }
            }
            if (seasons.size > 1) {
                LazyRow(
                    Modifier.fillMaxWidth().focusRestorer(),
                    horizontalArrangement = Arrangement.spacedBy(LotSpace.s),
                    contentPadding = PaddingValues(vertical = LotSpace.xs, horizontal = LotSpace.xs),
                ) {
                    items(seasons, key = { it.number }) { s ->
                        TextPill("Season ${s.number}", selected = s.number == selected, onClick = { selected = s.number })
                    }
                }
            }
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f).focusRestorer(),
                verticalArrangement = Arrangement.spacedBy(LotSpace.s),
                contentPadding = PaddingValues(vertical = LotSpace.s),
            ) {
                items(episodes, key = { it.id }) { ep -> EpisodeRow(ep, resume[ep.id], onPlayEpisode) }
            }
        }
    }
}

@Composable
private fun EpisodeRow(ep: Episode, point: ResumePoint?, onPlayEpisode: (Episode, Long) -> Unit) {
    val watched = point != null && VodBrowser.isFinished(point)
    val from = if (point != null && point.shouldResume()) point.positionMs else 0L
    val progress = if (point != null && !watched && point.durationMs > 0) point.positionMs.toFloat() / point.durationMs else null
    val status = when {
        watched -> "Watched"
        from > 0 -> "Resume ${formatTime(from)}"
        else -> null
    }
    val label = "Episode ${ep.number}  ${ep.title}".trim()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(LotSpace.m), verticalAlignment = Alignment.CenterVertically) {
        Surface(
            onClick = { onPlayEpisode(ep, from) },
            modifier = Modifier.weight(1f).height(72.dp).semantics { contentDescription = label },
            shape = ClickableSurfaceDefaults.shape(LotShape.Card),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = LotSurface.Ink.copy(alpha = 0.06f),
                contentColor = LotSurface.TextPrimary,
                focusedContainerColor = LotSurface.Raised,
                focusedContentColor = LotSurface.OnFocused,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = LotFocus.CellScale),
            glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(LotFocus.Glow, LotFocus.GlowElevation)),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(BorderStroke(LotFocus.BorderWidth, LotFocus.Border), shape = LotShape.Card),
            ),
        ) {
            Box(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = LotSpace.l),
                    horizontalArrangement = Arrangement.spacedBy(LotSpace.l),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${ep.number}", style = LotType.Headline, color = LotSurface.TextSecondary, modifier = Modifier.width(36.dp))
                    Column(Modifier.weight(1f)) {
                        Text(ep.title.ifBlank { "Episode ${ep.number}" }, style = LotType.BodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val sub = listOfNotNull(ep.durationSecs?.takeIf { it > 0 }?.let { "${it / 60} min" }, status).joinToString(" · ")
                        if (sub.isNotEmpty()) Text(sub, style = LotType.Label, color = LotSurface.TextSecondary, maxLines = 1)
                    }
                }
                if (progress != null) ProgressBar(progress, Modifier.align(Alignment.BottomStart))
            }
        }
        if (from > 0) LotButton("Play from start", { onPlayEpisode(ep, 0L) })
    }
}
