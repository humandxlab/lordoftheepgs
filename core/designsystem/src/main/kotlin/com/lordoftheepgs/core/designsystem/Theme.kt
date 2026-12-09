package com.lordoftheepgs.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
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

/** Accent variants, all in the purple family: (accent, primary, focused cell). */
private fun accentColors(name: String): Triple<Color, Color, Color> = when (name) {
    "Violet" -> Triple(Color(0xFFC4A6FF), Color(0xFF8B5CF6), Color(0xFF45306E))
    "Orchid" -> Triple(Color(0xFFE9A8F2), Color(0xFFA855C7), Color(0xFF4A2A5C))
    "Indigo" -> Triple(Color(0xFF9DA8FF), Color(0xFF5B4BDB), Color(0xFF2E2D66))
    else -> Triple(Purple.Accent, Purple.Primary, Purple.Focused)
}

/**
 * [accent] is an AccentColor name (Purple, Violet, Orchid, Indigo); unknown names use Purple.
 * [fontScale] multiplies the system font scale, so sp text grows with it.
 */
@Composable
fun LotEpgTheme(accent: String = "Purple", fontScale: Float = 1f, content: @Composable () -> Unit) {
    val (accentColor, primary, focused) = accentColors(accent)
    val density = LocalDensity.current
    val scaled = Density(density.density, density.fontScale * fontScale.coerceIn(0.5f, 2f))
    CompositionLocalProvider(
        LocalGuideColors provides GuideColors(nowLine = accentColor, focusedCell = focused),
        LocalDensity provides scaled,
    ) {
        MaterialTheme(colorScheme = PurpleScheme.copy(primary = primary, secondary = accentColor), typography = LotTypography) {
            // Text outside a Surface would otherwise default to black on our dark background.
            CompositionLocalProvider(androidx.tv.material3.LocalContentColor provides PurpleScheme.onSurface, content = content)
        }
    }
}

@Composable
fun LotEpgTheme(content: @Composable () -> Unit) = LotEpgTheme("Purple", 1f, content)
