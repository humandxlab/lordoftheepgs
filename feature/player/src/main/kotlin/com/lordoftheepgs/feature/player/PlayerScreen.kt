package com.lordoftheepgs.feature.player

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LocalGuideColors
import com.lordoftheepgs.core.model.ResizeMode

/**
 * Video only: no on-screen controls, the remote drives everything. [resizeMode] Fit/Fill/Zoom map to
 * the PlayerView modes; the two stretch modes fill a centred 16:9 or 4:3 frame.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoSurface(player: ExoPlayer, modifier: Modifier = Modifier, resizeMode: ResizeMode = ResizeMode.Fit) {
    val viewMode = when (resizeMode) {
        ResizeMode.Fit -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        ResizeMode.Zoom -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        ResizeMode.Fill, ResizeMode.Stretch16x9, ResizeMode.Stretch4x3 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    }
    val frame = when (resizeMode) {
        ResizeMode.Stretch16x9 -> Modifier.aspectRatio(16f / 9f)
        ResizeMode.Stretch4x3 -> Modifier.aspectRatio(4f / 3f)
        else -> Modifier.fillMaxSize()
    }
    Box(modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        AndroidView(
            modifier = frame,
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    this.resizeMode = viewMode
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    this.player = player
                }
            },
            update = {
                it.player = player
                it.resizeMode = viewMode
            },
        )
    }
}

/** What the channel banner shows. Times arrive already formatted for the viewer's zone. */
data class BannerInfo(
    val number: String?,
    val name: String,
    val nowTitle: String?,
    val nowTimes: String?,
    /** 0f to 1f through the current programme, null when there's no listing. */
    val progress: Float?,
    val nextTitle: String?,
    val nextTime: String?,
    val catchup: Boolean,
)

/** The banner shown on every channel change and on OK: number, name, Now and Next. */
@Composable
fun ChannelBanner(info: BannerInfo, modifier: Modifier = Modifier, streamInfo: String? = null) {
    val colors = LocalGuideColors.current
    Column(
        modifier
            .fillMaxWidth()
            .background(colors.channelColumn.copy(alpha = 0.92f), RoundedCornerShape(10.dp))
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            info.number?.let { Text(it, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) }
            Text(info.name, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (info.catchup) Text("Catch-up", fontSize = 13.sp, color = colors.catchUp)
            if (streamInfo != null) {
                Text(
                    streamInfo,
                    Modifier.weight(1f),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                )
            }
        }
        if (info.nowTitle != null) {
            Text("${info.nowTitle}  ·  ${info.nowTimes.orEmpty()}", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            info.progress?.let { p ->
                Box(Modifier.fillMaxWidth().height(4.dp).background(colors.gapOutline.copy(alpha = 0.4f), RoundedCornerShape(2.dp))) {
                    Box(Modifier.fillMaxWidth(p.coerceIn(0f, 1f)).height(4.dp).background(colors.nowLine, RoundedCornerShape(2.dp)))
                }
            }
        } else {
            Text("Listings unavailable · Channel still plays", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        info.nextTitle?.let { Text("Next: $it  ·  ${info.nextTime.orEmpty()}", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

/** The digits being typed on the remote, top right, like a cable box. */
@Composable
fun NumberEntryBadge(digits: String, modifier: Modifier = Modifier) {
    if (digits.isEmpty()) return
    Box(
        modifier.background(LocalGuideColors.current.channelColumn.copy(alpha = 0.92f), RoundedCornerShape(8.dp)).padding(horizontal = 18.dp, vertical = 8.dp),
    ) {
        Text(digits, fontSize = 34.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** Shown when a tune fails: what happened, and that the previous channel kept playing. */
@Composable
fun TuneFailedPanel(channelName: String, stillPlaying: String?, modifier: Modifier = Modifier) {
    Column(
        modifier.width(420.dp).background(LocalGuideColors.current.channelColumn.copy(alpha = 0.95f), RoundedCornerShape(10.dp)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Couldn't play $channelName", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        Text(
            if (stillPlaying != null) "Still on $stillPlaying. Press OK to retry or Back to dismiss." else "Press OK to retry or Back to go to the TV Guide.",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
