package com.lordoftheepgs.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

/** The default "rich purple" palette. Matches the design mockup. */
object Purple {
    val Background = Color(0xFF0E0A16)
    val Surface = Color(0xFF1C1529)
    val SurfaceRaised = Color(0xFF241B35)
    val SurfaceSunken = Color(0xFF140F1C)
    val ChannelColumn = Color(0xFF17111F)
    val Focused = Color(0xFF3A2A5C)
    val Outline = Color(0xFF6B5C86) // 3.26:1 on Background, meets WCAG 1.4.11
    val Accent = Color(0xFFA78BFA)
    val Primary = Color(0xFF7C3AED)
    val CatchUp = Color(0xFFC4A6FF)
    val TextPrimary = Color(0xFFF1EDF7)
    val TextSecondary = Color(0xFFB3A9C4)
    val TextBody = Color(0xFFD3CCE0)
    val Live = Color(0xFFC0352A) // white text 5.55:1
    val Stale = Color(0xFFE9A8F2) // orchid: the palette avoids yellow, green and cream
    val FocusRing = Color(0xFFFFFFFF)
}

/** Guide states that need their own colour, always paired with a text label. */
@Immutable
data class GuideColors(
    val live: Color = Purple.Live,
    val stale: Color = Purple.Stale,
    val catchUp: Color = Purple.CatchUp,
    val nowLine: Color = Purple.Accent,
    val focusRing: Color = Purple.FocusRing,
    val channelColumn: Color = Purple.ChannelColumn,
    val pastCell: Color = Purple.SurfaceSunken,
    val cell: Color = Purple.Surface,
    val focusedCell: Color = Purple.Focused,
    val gapOutline: Color = Purple.Outline,
)

val LocalGuideColors = staticCompositionLocalOf { GuideColors() }

private val PurpleScheme = darkColorScheme(
    primary = Purple.Primary,
    onPrimary = Color.White,
    secondary = Purple.Accent,
    onSecondary = Purple.Background,
    background = Purple.Background,
    onBackground = Purple.TextPrimary,
    surface = Purple.Surface,
    onSurface = Purple.TextPrimary,
    surfaceVariant = Purple.SurfaceRaised,
    onSurfaceVariant = Purple.TextSecondary,
    error = Purple.Live,
    onError = Color.White,
)

@Composable
fun LotEpgTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalGuideColors provides GuideColors()) {
        MaterialTheme(colorScheme = PurpleScheme, content = content)
    }
}
