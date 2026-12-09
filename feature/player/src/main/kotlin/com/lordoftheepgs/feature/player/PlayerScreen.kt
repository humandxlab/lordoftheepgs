package com.lordoftheepgs.feature.player

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.GlassPanel
import com.lordoftheepgs.core.designsystem.LocalGuideColors
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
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

/** The banner shown on every channel change and on OK: logo, number, name, Now and Next. */
@Composable
fun ChannelBanner(
    info: BannerInfo,
    modifier: Modifier = Modifier,
    streamInfo: String? = null,
    /** True when [PlayerEngine.hasDescribedAudio]; shows the AD badge. */
    describedAudio: Boolean = false,
) {
    Box(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, LotSurface.Background.copy(alpha = 0.9f))))
            .padding(top = 72.dp)
            .padding(LotSpace.Safe),
    ) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(LotSpace.xl)) {
            Box(
                Modifier.size(88.dp).background(LotSurface.Raised, LotShape.Card),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    info.name.split(' ').filter { it.isNotBlank() }.take(3).joinToString("") { it.first().uppercase() },
                    style = LotType.Title,
                    color = LotSurface.TextPrimary,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(LotSpace.xs)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LotSpace.m)) {
                    Text(
                        listOfNotNull(info.number, info.name).joinToString(" "),
                        style = LotType.BodyStrong,
                        color = LotSurface.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    LiveBadge()
                    if (info.catchup) Text("Catch-up", style = LotType.Label, color = LocalGuideColors.current.catchUp)
                    if (describedAudio) {
                        Text(
                            "AD",
                            Modifier
                                .background(LotSurface.Raised, LotShape.Cell)
                                .padding(horizontal = LotSpace.s, vertical = LotSpace.xs)
                                .semantics { contentDescription = "Audio description available" },
                            style = LotType.Caption,
                            color = LotSurface.TextPrimary,
                        )
                    }
                    if (streamInfo != null) {
                        Text(
                            streamInfo,
                            Modifier.weight(1f),
                            style = LotType.Caption,
                            color = LotSurface.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.End,
                        )
                    }
                }
                if (info.nowTitle != null) {
                    Text(info.nowTitle, style = LotType.Title, color = LotSurface.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(
                        Modifier.padding(top = LotSpace.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(LotSpace.m),
                    ) {
                        info.nowTimes?.let { Text(it, style = LotType.Label, color = LotSurface.TextSecondary, maxLines = 1) }
                        info.progress?.let { LotProgress(it, Modifier.weight(1f)) }
                    }
                } else {
                    Text("Listings unavailable · Channel still plays", style = LotType.Body, color = LotSurface.TextSecondary)
                }
                info.nextTitle?.let {
                    Text(
                        "Up next · $it · ${info.nextTime.orEmpty()}",
                        style = LotType.Body,
                        color = LotSurface.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** The digits being typed on the remote, top right, like a cable box. The caller supplies the safe-area padding. */
@Composable
fun NumberEntryBadge(digits: String, modifier: Modifier = Modifier) {
    if (digits.isEmpty()) return
    Box(
        modifier.background(LotSurface.Glass, LotShape.Card).padding(horizontal = LotSpace.xl, vertical = LotSpace.m),
    ) {
        Text(digits, style = LotType.Display, color = LotSurface.TextPrimary, maxLines = 1)
    }
}

/** Glass toast at top centre. Fills the space it is given so it can centre itself; the host supplies the safe-area padding. */
@Composable
internal fun GlassToast(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        GlassPanel(Modifier.width(560.dp), padding = LotSpace.xl, content = content)
    }
}

/** Shown when a tune fails: what happened, and that the previous channel kept playing. */
@Composable
fun TuneFailedPanel(channelName: String, stillPlaying: String?, modifier: Modifier = Modifier) {
    GlassToast(modifier) {
        Text("Couldn't play $channelName", style = LotType.Headline, color = LotSurface.TextPrimary)
        Text(
            if (stillPlaying != null) "Still on $stillPlaying. Press OK to retry or Back to dismiss." else "Press OK to retry or Back to go to the TV Guide.",
            style = LotType.Body,
            color = LotSurface.TextSecondary,
        )
    }
}
