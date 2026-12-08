package com.lordoftheepgs.feature.vod

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.lordoftheepgs.core.ingest.Episode
import com.lordoftheepgs.core.ingest.ResumePoint
import com.lordoftheepgs.core.ingest.Series
import com.lordoftheepgs.core.ingest.SeriesInfo
import com.lordoftheepgs.core.ingest.VodBrowser
import com.lordoftheepgs.core.ingest.VodInfo
import com.lordoftheepgs.core.ingest.VodStream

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
    Row(modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
        PosterArt(movie.name, movie.icon, Modifier.width(260.dp).height(390.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(movie.name, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            val meta = listOfNotNull(
                info?.releaseDate,
                info?.genre,
                movie.rating?.takeIf { it > 0 }?.let { "Rating %.1f".format(it) },
                info?.durationSecs?.let { "${it / 60} min" },
            ).joinToString("  |  ")
            if (meta.isNotEmpty()) Text(meta, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
            info?.plot?.let { Text(it, fontSize = 17.sp, maxLines = 6, overflow = TextOverflow.Ellipsis) }
            info?.cast?.let { Text("Cast: $it", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
                val canResume = resume != null && resume.shouldResume()
                if (canResume) {
                    ActionButton("Resume from ${formatTime(resume!!.positionMs)}", { onPlay(resume.positionMs) }, primary = true)
                    ActionButton("Play from start", { onPlay(0L) })
                } else {
                    ActionButton("Play", { onPlay(0L) }, primary = true)
                }
                ActionButton(if (isFavorite) "Remove from favourites" else "Add to favourites", onFavorite)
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

    Row(modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
        PosterArt(series.name, series.cover, Modifier.width(220.dp).height(330.dp))
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(series.name, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            series.plot?.let { Text(it, fontSize = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis) }
            if (next != null) {
                val p = resume[next.id]
                val from = if (p != null && p.shouldResume()) p.positionMs else 0L
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ActionButton(
                        label = (if (from > 0) "Resume" else "Play") + " Season ${next.season} Episode ${next.number}",
                        primary = true,
                        onClick = { onPlayEpisode(next, from) },
                    )
                }
            }
            LazyColumn(Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp)) {
                item {
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                        items(seasons, key = { it.number }) { s ->
                            ActionButton("Season ${s.number}", { selected = s.number }, primary = s.number == selected)
                        }
                    }
                }
                items(episodes, key = { it.id }) { ep ->
                    EpisodeRow(ep, resume[ep.id], onPlayEpisode)
                }
            }
        }
    }
}

@Composable
private fun EpisodeRow(ep: Episode, point: ResumePoint?, onPlayEpisode: (Episode, Long) -> Unit) {
    val watched = point != null && VodBrowser.isFinished(point)
    val from = if (point != null && point.shouldResume()) point.positionMs else 0L
    val status = when {
        watched -> "Watched"
        from > 0 -> "Resume ${formatTime(from)}"
        else -> null
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        ActionButton(
            label = "Episode ${ep.number}  ${ep.title}".trim(),
            onClick = { onPlayEpisode(ep, from) },
            modifier = Modifier.weight(1f),
        )
        if (status != null) Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
        if (from > 0) ActionButton("Play from start", { onPlayEpisode(ep, 0L) })
    }
}
