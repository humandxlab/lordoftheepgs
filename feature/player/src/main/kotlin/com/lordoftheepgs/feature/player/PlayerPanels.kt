package com.lordoftheepgs.feature.player

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.tv.material3.Button
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LocalGuideColors
import com.lordoftheepgs.core.model.ChannelId
import com.lordoftheepgs.core.model.NowNextRow
import com.lordoftheepgs.core.model.ResizeMode
import com.lordoftheepgs.core.model.TimeLabels
import java.time.ZoneId

/** Playback statistics for diagnosing a stream, top left over the video. */
@Composable
fun StatsOverlay(stats: PlaybackStats, modifier: Modifier = Modifier) {
    val colors = LocalGuideColors.current
    Column(
        modifier.background(colors.channelColumn.copy(alpha = 0.85f), RoundedCornerShape(8.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val lines = listOf(
            "Video" to (stats.videoFormat ?: "unknown"),
            "Audio" to (stats.audio ?: "unknown"),
            "Bitrate" to (stats.bitrateKbps?.let { "$it kbps" } ?: "unknown"),
            "Buffer" to "${stats.bufferedMs / 1000}.${(stats.bufferedMs % 1000) / 100} s",
            "Dropped" to "${stats.droppedFrames} frames",
            "Decoder" to (stats.decoderName ?: "unknown"),
        )
        lines.forEach { (k, v) ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(k, Modifier.width(64.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(v, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * A left-side channel list over live video. Opens on the playing channel; Up/Down move, OK tunes
 * [onSelect], Back calls [onDismiss].
 */
@Composable
fun MiniGuide(
    rows: List<NowNextRow>,
    zone: ZoneId,
    playing: ChannelId?,
    onSelect: (NowNextRow) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGuideColors.current
    val start = rows.indexOfFirst { it.channel.id == playing }.coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = start)
    val initialFocus = remember { FocusRequester() }
    LaunchedEffect(rows.isEmpty()) {
        if (rows.isNotEmpty()) runCatching { initialFocus.requestFocus() }
    }
    Column(
        modifier
            .width(420.dp)
            .fillMaxHeight()
            .background(colors.channelColumn.copy(alpha = 0.88f))
            .padding(12.dp)
            .onPreviewKeyEvent { e ->
                if (e.key == Key.Back || e.key == Key.Escape) {
                    if (e.type == KeyEventType.KeyUp) onDismiss()
                    true
                } else false
            },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Channels", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(rows, key = { _, r -> r.channel.id.value }) { i, row ->
                Surface(
                    onClick = { onSelect(row) },
                    modifier = Modifier.fillMaxWidth().then(if (i == start) Modifier.focusRequester(initialFocus) else Modifier),
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(6.dp)),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = if (row.channel.id == playing) colors.focusedCell.copy(alpha = 0.5f) else colors.cell.copy(alpha = 0.6f),
                        focusedContainerColor = colors.focusedCell,
                    ),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(row.channel.displayNumber.orEmpty(), Modifier.width(36.dp), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(row.channel.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        val now = row.now
                        Text(
                            now?.title ?: "Listings unavailable",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        row.progress?.let { p ->
                            Box(Modifier.fillMaxWidth().height(3.dp).background(colors.gapOutline.copy(alpha = 0.4f), RoundedCornerShape(2.dp))) {
                                Box(Modifier.fillMaxWidth(p.coerceIn(0f, 1f)).height(3.dp).background(colors.nowLine, RoundedCornerShape(2.dp)))
                            }
                        }
                        row.next?.let {
                            Text(
                                "Next ${TimeLabels.clock(it.start, zone)}  ${it.title}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A small live video window for the top of the guide. Sized by the caller; defaults to 16:9 at 320dp wide. */
@OptIn(UnstableApi::class)
@Composable
fun GuidePreview(player: ExoPlayer, modifier: Modifier = Modifier.width(320.dp).height(180.dp)) {
    Box(modifier.background(androidx.compose.ui.graphics.Color.Black, RoundedCornerShape(8.dp))) {
        VideoSurface(player, Modifier.fillMaxWidth().fillMaxHeight(), ResizeMode.Fit)
    }
}

/** Tune failure with choices: Retry, next channel, or back. */
@Composable
fun TuneFailedActions(
    channelName: String,
    onRetry: () -> Unit,
    onNextChannel: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column(
        modifier.width(460.dp).background(LocalGuideColors.current.channelColumn.copy(alpha = 0.95f), RoundedCornerShape(10.dp)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Couldn't play $channelName", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onRetry, modifier = Modifier.focusRequester(focus)) { Text("Retry") }
            OutlinedButton(onClick = onNextChannel) { Text("Next channel") }
            OutlinedButton(onClick = onBack) { Text("Back") }
        }
    }
}

/** "Exit the app?" with Stay focused by default, so a stray OK doesn't quit. */
@Composable
fun ExitConfirm(onExit: () -> Unit, onStay: () -> Unit, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column(
        modifier
            .width(420.dp)
            .background(LocalGuideColors.current.channelColumn.copy(alpha = 0.97f), RoundedCornerShape(12.dp))
            .padding(24.dp)
            .onPreviewKeyEvent { e ->
                if (e.key == Key.Back && e.type == KeyEventType.KeyUp) { onStay(); true } else false
            },
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Exit the app?", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onStay, modifier = Modifier.focusRequester(focus)) { Text("Stay") }
            OutlinedButton(onClick = onExit) { Text("Exit") }
        }
    }
}
