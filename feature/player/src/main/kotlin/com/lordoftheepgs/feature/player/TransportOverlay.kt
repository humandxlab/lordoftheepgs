package com.lordoftheepgs.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LocalGuideColors
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.model.SeekSteps

/**
 * Seek bar and transport hints for catch-up (and for live streams paused behind the live edge).
 * Left/Right step 10 seconds; holding the key steps 30. OK or Play/Pause calls [onTogglePause].
 *
 * Catch-up: [isLive] false, [positionMs] and [durationMs] are the item's. Live/timeshift: [isLive]
 * true, [behindLiveMs] is shown as the offset from live and [onGoLive] jumps back.
 */
@Composable
fun TransportOverlay(
    positionMs: Long,
    durationMs: Long,
    isLive: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    paused: Boolean = false,
    behindLiveMs: Long = 0,
    onTogglePause: (() -> Unit)? = null,
    onGoLive: (() -> Unit)? = null,
) {
    val colors = LocalGuideColors.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    // Show the requested position until the player reports it, so quick presses add up.
    var requested by remember { mutableLongStateOf(-1L) }
    var requestedAt by remember { mutableLongStateOf(0L) }
    val now = System.currentTimeMillis()
    val shown = if (requested >= 0 && now - requestedAt < 1_500) requested else positionMs

    val fraction = if (durationMs > 0) (shown.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    Column(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, LotSurface.Background.copy(alpha = 0.9f))))
            .padding(top = 72.dp)
            .padding(LotSpace.Safe)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val held = e.nativeKeyEvent.repeatCount > 0
                when (e.key) {
                    Key.DirectionLeft, Key.MediaRewind, Key.DirectionRight, Key.MediaFastForward -> {
                        val forward = e.key == Key.DirectionRight || e.key == Key.MediaFastForward
                        val limit = if (isLive) 0L else durationMs
                        val target = SeekSteps.target(shown, limit, forward, held)
                        requested = target
                        requestedAt = System.currentTimeMillis()
                        onSeek(target)
                        true
                    }
                    Key.DirectionCenter, Key.Enter, Key.MediaPlayPause -> {
                        onTogglePause?.invoke()
                        onTogglePause != null
                    }
                    Key.DirectionDown -> {
                        onGoLive?.invoke()
                        onGoLive != null
                    }
                    else -> false
                }
            },
        verticalArrangement = Arrangement.spacedBy(LotSpace.s),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LotSpace.m)) {
            if (title != null) {
                Text(title, Modifier.weight(1f, fill = false), style = LotType.Headline, color = LotSurface.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            when {
                isLive && behindLiveMs <= 1_000 -> LiveBadge()
                isLive -> Text("Pause live", style = LotType.Label, color = colors.catchUp)
                else -> Text("Catch-up", style = LotType.Label, color = colors.catchUp)
            }
            if (paused) {
                Text(
                    "Paused",
                    style = LotType.Label,
                    color = LotSurface.TextPrimary,
                    modifier = Modifier.background(LotSurface.Ink.copy(alpha = 0.12f), LotShape.Pill).padding(horizontal = LotSpace.m, vertical = LotSpace.xs),
                )
            }
        }
        if (isLive) {
            Text(
                if (behindLiveMs > 1_000) "-${SeekSteps.clock(behindLiveMs)} behind live" else "At the live edge",
                style = LotType.Label,
                color = LotSurface.TextPrimary,
            )
            if (onGoLive != null && behindLiveMs > 1_000) {
                Text("Press Down to return to live", style = LotType.Label, color = LotSurface.TextSecondary)
            }
        } else {
            LotProgress(fraction, scrubber = true)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(SeekSteps.clock(shown), style = LotType.Label, color = LotSurface.TextPrimary)
                Text(
                    if (durationMs > 0) "-${SeekSteps.clock((durationMs - shown).coerceAtLeast(0))}" else "",
                    style = LotType.Label,
                    color = LotSurface.TextSecondary,
                )
            }
        }
    }
}
