@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.lordoftheepgs.feature.vod

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.designsystem.Purple

// Compiled once (each Regex holds native ICU memory freed only by a GC finaliser; these run per item).
private val VODCOMMON_RX0 = Regex("\\s+")

internal fun initials(title: String): String {
    val words = title.trim().split(VODCOMMON_RX0).filter { it.isNotEmpty() }
    return when {
        words.isEmpty() -> "?"
        words.size == 1 -> words[0].take(2).uppercase()
        else -> "${words[0].first()}${words[1].first()}".uppercase()
    }
}

/** Poster image over an initials tile; the tile shows while loading or if the image fails. */
@Composable
internal fun PosterArt(
    title: String,
    imageUrl: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    Box(modifier.background(LotSurface.Surface), contentAlignment = Alignment.Center) {
        Text(initials(title), style = LotType.Title, color = LotSurface.TextSecondary)
        if (!imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** A thin watched-progress bar; violet fill on a dark track. */
@Composable
internal fun ProgressBar(progress: Float, modifier: Modifier = Modifier, height: Dp = 4.dp) {
    Box(modifier.fillMaxWidth().height(height).background(Color.Black.copy(alpha = 0.55f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).background(LotFocus.Border))
    }
}


/**
 * 2:3 poster. The focused poster lifts, takes the light violet border and glow, and shows its title below;
 * unfocused posters carry no text and no outline.
 */
@Composable
internal fun PosterCard(
    title: String,
    imageUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    width: Dp = 150.dp,
) {
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier.size(width = width, height = width * 1.5f + 32.dp).onFocusChanged { focused = it.hasFocus },
    ) {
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
            modifier = Modifier
                .size(width = width, height = width * 1.5f)
                .semantics { contentDescription = title },
        ) {
            Box(Modifier.fillMaxSize()) {
                PosterArt(title, imageUrl, Modifier.fillMaxSize())
                if (progress != null) ProgressBar(progress, Modifier.align(Alignment.BottomStart))
            }
        }
        if (focused) {
            Text(
                title,
                style = LotType.Label,
                color = LotSurface.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

/** Action on the details screens: the shared pill button. */
@Composable
internal fun ActionButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false) {
    LotButton(label, onClick, modifier, primary = primary)
}

/** Quiet text tab: no fill at rest, a soft fill when selected, the standard lift and border on focus. */
@Composable
internal fun TextPill(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(LotShape.Pill),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) LotSurface.Ink.copy(alpha = 0.10f) else Color.Transparent,
            contentColor = if (selected) LotSurface.TextPrimary else LotSurface.TextSecondary,
            focusedContainerColor = Purple.Focused,
            focusedContentColor = LotSurface.OnFocused,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = LotFocus.ButtonScale),
        glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(LotFocus.Glow, LotFocus.GlowElevation)),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(LotFocus.BorderWidth, LotFocus.Border), shape = LotShape.Pill),
        ),
    ) {
        Text(label, style = LotType.BodyStrong, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
    }
}

internal fun formatTime(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** Requests focus once the target is attached; lazy items appear a frame or two after composition. */
internal suspend fun androidx.compose.ui.focus.FocusRequester.requestWhenReady() {
    repeat(12) {
        if (runCatching { requestFocus() }.isSuccess) return
        androidx.compose.runtime.withFrameNanos { }
    }
}
