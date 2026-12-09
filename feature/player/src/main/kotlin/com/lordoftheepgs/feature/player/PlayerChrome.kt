package com.lordoftheepgs.feature.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.lordoftheepgs.core.designsystem.Purple

/**
 * A 56dp list row for glass sheets. No outline at rest; focus lifts it onto a brighter surface with the
 * light violet border and glow. [selected] tints the resting surface (the playing channel, a chosen track).
 */
@Composable
fun LotRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
        shape = ClickableSurfaceDefaults.shape(LotShape.Card),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) LotSurface.Ink.copy(alpha = 0.12f) else LotSurface.Ink.copy(alpha = 0.04f),
            contentColor = LotSurface.TextPrimary,
            focusedContainerColor = Purple.Focused,
            focusedContentColor = LotSurface.OnFocused,
            pressedContainerColor = Purple.Primary,
            pressedContentColor = LotSurface.OnFocused,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = LotFocus.CellScale),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(LotFocus.BorderWidth, LotFocus.Border), shape = LotShape.Card),
        ),
        glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(LotFocus.Glow, LotFocus.GlowElevation)),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = LotSpace.l, vertical = LotSpace.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(LotSpace.m),
            content = content,
        )
    }
}

/** Thin progress bar: violet on white 20%, optional scrubber dot at the head. */
@Composable
internal fun LotProgress(fraction: Float, modifier: Modifier = Modifier, height: androidx.compose.ui.unit.Dp = 4.dp, scrubber: Boolean = false) {
    val f = fraction.coerceIn(0f, 1f)
    val track = LotSurface.Ink.copy(alpha = 0.2f)
    if (!scrubber) {
        Box(modifier.fillMaxWidth().height(height).background(track, CircleShape)) {
            if (f > 0f) Box(Modifier.fillMaxWidth(f).height(height).background(Purple.Accent, CircleShape))
        }
    } else {
        val dot = 16.dp
        Box(modifier.fillMaxWidth().height(dot), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.fillMaxWidth().height(height).background(track, CircleShape))
            Box(Modifier.fillMaxWidth(f).height(height).background(Purple.Accent, CircleShape))
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(f.coerceAtLeast(0.0001f)))
                Box(Modifier.size(dot).background(LotSurface.TextPrimary, CircleShape))
                Spacer(Modifier.weight((1f - f).coerceAtLeast(0.0001f)))
            }
        }
    }
}

/** Red dot plus "LIVE" in Caption, for the banner and transport. */
@Composable
internal fun LiveBadge(modifier: Modifier = Modifier, text: String = "LIVE") {
    Row(
        modifier.background(Purple.Live, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(6.dp).background(Color.White, CircleShape))
        Text(text, style = LotType.Caption, color = Color.White)
    }
}
