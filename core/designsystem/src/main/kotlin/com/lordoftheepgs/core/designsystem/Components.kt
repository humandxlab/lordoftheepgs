package com.lordoftheepgs.core.designsystem

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Text

/**
 * The one button style. Primary is a violet fill; secondary is a quiet translucent fill. Neither has an
 * outline at rest: focus does the work (lift, light border, glow).
 */
@Composable
fun LotButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    LotButtonBase(onClick, modifier, primary, enabled) { Text(text, style = LotType.Label) }
}

@Composable
fun LotButtonBase(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        scale = ButtonDefaults.scale(focusedScale = LotFocus.ButtonScale),
        glow = ButtonDefaults.glow(focusedGlow = Glow(LotFocus.Glow, LotFocus.GlowElevation)),
        shape = ButtonDefaults.shape(shape = LotShape.Pill),
        colors = ButtonDefaults.colors(
            // Only the focused button is filled, so exactly one button ever looks selected (N13). The main action
            // is marked at rest by an accent outline instead of a fill.
            containerColor = LotSurface.Ink.copy(alpha = 0.08f),
            contentColor = if (primary) LotPalette.current.accent else Purple.TextPrimary,
            focusedContainerColor = LotPalette.current.primary,
            focusedContentColor = LotPalette.current.onPrimary,
            pressedContainerColor = Purple.Primary,
            pressedContentColor = LotSurface.OnPrimary,
        ),
        border = ButtonDefaults.border(
            border = if (primary) Border(BorderStroke(2.dp, LotPalette.current.accent.copy(alpha = 0.7f)), shape = LotShape.Pill) else Border.None,
            focusedBorder = Border(BorderStroke(LotFocus.BorderWidth, LotFocus.Border), shape = LotShape.Pill),
        ),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
        content = content,
    )
}

/** Frosted panel for overlays over video or content. */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    padding: Dp = 24.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.background(LotSurface.Glass, LotShape.Panel).padding(padding),
        verticalArrangement = Arrangement.spacedBy(LotSpace.m),
        content = content,
    )
}

/** A centred dialog over a dim scrim: headline, optional body, then the caller's buttons. */
@Composable
fun GlassDialog(
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    width: Dp = 520.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize().background(LotSurface.Scrim), contentAlignment = Alignment.Center) {
        GlassPanel(modifier.width(width), padding = 32.dp) {
            Text(title, style = LotType.Headline, color = LotSurface.TextPrimary)
            if (body != null) Text(body, style = LotType.Body, color = LotSurface.TextSecondary)
            Column(Modifier.padding(top = LotSpace.s), verticalArrangement = Arrangement.spacedBy(LotSpace.m), content = content)
        }
    }
}

/** Empty, loading or error state: a headline, one line of help and at most one action. */
@Composable
fun EmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier.fillMaxSize().padding(LotSpace.Safe),
        verticalArrangement = Arrangement.spacedBy(LotSpace.m, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = LotType.Headline, color = LotSurface.TextPrimary, textAlign = TextAlign.Center)
        Text(body, style = LotType.Body, color = LotSurface.TextSecondary, textAlign = TextAlign.Center, modifier = Modifier.width(560.dp))
        if (actionLabel != null && onAction != null) {
            // Focus starts on the one action, so OK does the obvious thing (Android TV: initial focus on the primary item).
            val action = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
            androidx.compose.runtime.LaunchedEffect(Unit) {
                repeat(12) {
                    if (runCatching { action.requestFocus() }.isSuccess) return@LaunchedEffect
                    androidx.compose.runtime.withFrameNanos { }
                }
            }
            LotButton(actionLabel, onAction, Modifier.padding(top = LotSpace.l).focusRequester(action), primary = true)
        }
    }
}

/** A small turning arc for anything that is loading. */
@Composable
fun Spinner(modifier: Modifier = Modifier, size: Dp = 20.dp, color: Color = LotFocus.Border) {
    val turn = androidx.compose.animation.core.rememberInfiniteTransition(label = "spinner")
    val angle = turn.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween<Float>(900, easing = androidx.compose.animation.core.LinearEasing),
        ),
        label = "angle",
    )
    androidx.compose.foundation.Canvas(modifier.size(size)) {
        val stroke = this.size.minDimension * 0.14f
        drawArc(
            color = color,
            startAngle = angle.value,
            sweepAngle = 270f,
            useCenter = false,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            topLeft = androidx.compose.ui.geometry.Offset(stroke / 2, stroke / 2),
            size = androidx.compose.ui.geometry.Size(this.size.width - stroke, this.size.height - stroke),
        )
    }
}
