package com.lordoftheepgs.feature.player

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.GlassDialog
import com.lordoftheepgs.core.designsystem.GlassPanel
import com.lordoftheepgs.core.designsystem.LotButton
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.model.ChannelId
import com.lordoftheepgs.core.model.NowNextRow
import com.lordoftheepgs.core.model.ResizeMode
import java.time.ZoneId

/** Playback statistics for diagnosing a stream, top left over the video. */
@Composable
fun StatsOverlay(stats: PlaybackStats, modifier: Modifier = Modifier) {
    GlassPanel(modifier, padding = LotSpace.l) {
        val lines = listOf(
            "Video" to (stats.videoFormat ?: "unknown"),
            "Audio" to (stats.audio ?: "unknown"),
            "Bitrate" to (stats.bitrateKbps?.let { "$it kbps" } ?: "unknown"),
            "Buffer" to "${stats.bufferedMs / 1000}.${(stats.bufferedMs % 1000) / 100} s",
            "Dropped" to "${stats.droppedFrames} frames",
            "Decoder" to (stats.decoderName ?: "unknown"),
        )
        lines.forEach { (k, v) ->
            Row(horizontalArrangement = Arrangement.spacedBy(LotSpace.m)) {
                Text(k, Modifier.width(72.dp), style = LotType.Label, color = LotSurface.TextSecondary)
                Text(v, style = LotType.Label, color = LotSurface.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * A right-side glass sheet of channels over live video. Opens on the playing channel; Up/Down move, OK
 * tunes [onSelect], Back calls [onDismiss].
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
    val start = rows.indexOfFirst { it.channel.id == playing }.coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = start)
    val initialFocus = remember { FocusRequester() }
    LaunchedEffect(rows.isEmpty()) {
        if (rows.isNotEmpty()) runCatching { initialFocus.requestFocus() }
    }
    GlassPanel(
        modifier
            .width(400.dp)
            .fillMaxHeight()
            .onPreviewKeyEvent { e ->
                if (e.key == Key.Back || e.key == Key.Escape) {
                    if (e.type == KeyEventType.KeyUp) onDismiss()
                    true
                } else false
            },
        padding = LotSpace.l,
    ) {
        Text("Channels", style = LotType.Headline, color = LotSurface.TextPrimary, modifier = Modifier.padding(horizontal = LotSpace.s))
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(vertical = LotSpace.s),
            verticalArrangement = Arrangement.spacedBy(LotSpace.s),
        ) {
            itemsIndexed(rows, key = { _, r -> r.channel.id.value }) { i, row ->
                LotRow(
                    onClick = { onSelect(row) },
                    modifier = if (i == start) Modifier.focusRequester(initialFocus) else Modifier,
                    selected = row.channel.id == playing,
                ) {
                    Text(row.channel.displayNumber.orEmpty(), Modifier.width(36.dp), style = LotType.BodyStrong, maxLines = 1)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(row.channel.name, style = LotType.BodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            row.now?.title ?: "Listings unavailable",
                            style = LotType.Label,
                            color = LotSurface.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        row.progress?.let { LotProgress(it, Modifier.padding(top = 2.dp), height = 3.dp) }
                    }
                }
            }
        }
    }
}

/** A small live video window for the top of the guide: 16:9 with a 12dp radius. Sized by the caller (width). */
@OptIn(UnstableApi::class)
@Composable
fun GuidePreview(player: ExoPlayer, modifier: Modifier = Modifier.width(320.dp)) {
    Box(modifier.aspectRatio(16f / 9f).clip(LotShape.Card).background(Color.Black)) {
        VideoSurface(player, Modifier.fillMaxSize(), ResizeMode.Fit)
    }
}

/** Tune failure with choices, as a glass toast at top centre: Retry, next channel, or back. */
@Composable
fun TuneFailedActions(
    channelName: String,
    onRetry: () -> Unit,
    onNextChannel: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** Why, in plain words (e.g. the provider's one-stream limit). Media3 error codes are not shown. */
    detail: String? = null,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    GlassToast(modifier) {
        Text("Couldn't play $channelName", style = LotType.Headline, color = LotSurface.TextPrimary)
        detail?.takeIf { it.isNotBlank() && !it.startsWith("ERROR_CODE") }?.let {
            Text(it, Modifier.widthIn(max = 560.dp), style = LotType.Body, color = LotSurface.TextSecondary, maxLines = 3)
        }
        Row(Modifier.padding(top = LotSpace.xs), horizontalArrangement = Arrangement.spacedBy(LotSpace.m)) {
            LotButton("Retry", onRetry, Modifier.focusRequester(focus), primary = true)
            LotButton("Next channel", onNextChannel)
            LotButton("Back", onBack)
        }
    }
}

/** "Exit the app?" with Stay focused by default, so a stray OK doesn't quit. */
@Composable
fun ExitConfirm(onExit: () -> Unit, onStay: () -> Unit, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    GlassDialog(
        title = "Exit the app?",
        modifier = modifier.onPreviewKeyEvent { e ->
            if (e.key == Key.Back && e.type == KeyEventType.KeyUp) { onStay(); true } else false
        },
        width = 420.dp,
    ) {
        LotButton("Stay", onStay, Modifier.fillMaxWidth().focusRequester(focus), primary = true)
        LotButton("Exit", onExit, Modifier.fillMaxWidth())
    }
}
