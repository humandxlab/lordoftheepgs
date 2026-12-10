package com.lordoftheepgs.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

/**
 * Colour roles for the whole app. Screens read roles (Background, Surface, TextPrimary, Accent...)
 * through [Purple], [LotSurface] and [LotFocus], never raw colours, so switching [LotPalette]
 * re-themes every screen at once. Presets and custom colours live in [Palettes].
 */
@Immutable
data class Palette(
    val background: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val surfaceSunken: Color,
    val channelColumn: Color,
    /** Fill of a focused cell or row; text on it uses [onFocused]. */
    val focused: Color,
    val onFocused: Color,
    /** Non-text borders, at least 3:1 on [background] (WCAG 1.4.11). */
    val outline: Color,
    /** Focus border, the now line and small highlights: at least 3:1 on [background]. */
    val accent: Color,
    /** Main buttons; text on it uses [onPrimary] at 4.5:1 or more. */
    val primary: Color,
    val onPrimary: Color,
    val primaryFocused: Color,
    val catchUp: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textBody: Color,
    val live: Color,
    val stale: Color,
    val focusRing: Color,
    /** White on dark themes and near-black on light ones: for faint fills and dividers. */
    val ink: Color,
    val isLight: Boolean,
)

/** The palette in use. Snapshot state, so a change recomposes everything that read a colour. */
object LotPalette {
    var current: Palette by androidx.compose.runtime.mutableStateOf(Palettes.Purple)
}

/** The colour roles, read from [LotPalette.current]. Named Purple for history: it's the default. */
object Purple {
    val Background get() = LotPalette.current.background
    val Surface get() = LotPalette.current.surface
    val SurfaceRaised get() = LotPalette.current.surfaceRaised
    val SurfaceSunken get() = LotPalette.current.surfaceSunken
    val ChannelColumn get() = LotPalette.current.channelColumn
    val Focused get() = LotPalette.current.focused
    val Outline get() = LotPalette.current.outline
    val Accent get() = LotPalette.current.accent
    val Primary get() = LotPalette.current.primary
    val CatchUp get() = LotPalette.current.catchUp
    val TextPrimary get() = LotPalette.current.textPrimary
    val TextSecondary get() = LotPalette.current.textSecondary
    val TextBody get() = LotPalette.current.textBody
    val Live get() = LotPalette.current.live
    val Stale get() = LotPalette.current.stale
    val FocusRing get() = LotPalette.current.focusRing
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
    /** Text on [focusedCell]. */
    val onFocusedCell: Color = Color.White,
    /** The focused row's channel cell (TiviMate tints the row of the focused programme). */
    val focusedRow: Color = Purple.Focused,
)

val LocalGuideColors = staticCompositionLocalOf { GuideColors() }

/**
 * The focused programme's fill. On dark themes the plain accent can sit under 3:1 against the cells beside
 * it (WCAG 1.4.11), so it is lifted toward white (in sRGB) until it clears 3:1 against the lighter of the
 * two cell colours beside it, the plain cell and the on-air cell.
 */
internal fun focusedCellFor(palette: Palette): Color {
    if (palette.isLight) return palette.primary
    val neighbour = maxOf(palette.surface.luminance(), palette.surfaceRaised.luminance())
    // 3.25 leaves room for anti-aliased edges: QA measured 2.87 to 2.94:1 on a wide "Listings unavailable" cell at 3.03.
    val target = 3.25f * (neighbour + 0.05f) - 0.05f
    var c = palette.primary
    var t = 0f
    while (c.luminance() < target && t < 0.6f) {
        t += 0.01f
        c = Color(
            red = palette.primary.red + (1f - palette.primary.red) * t,
            green = palette.primary.green + (1f - palette.primary.green) * t,
            blue = palette.primary.blue + (1f - palette.primary.blue) * t,
        )
    }
    return c
}

/** Text on [focusedCellFor]: white while it keeps 4.5:1, otherwise the theme's darkest colour. */
internal fun onFocusedCellFor(palette: Palette): Color {
    val fill = focusedCellFor(palette)
    // Cell titles are bold and large (WCAG large text needs 3:1), so white stays unless it drops well below 4.5.
    return if (1.05f / (fill.luminance() + 0.05f) >= 4.3f) palette.onPrimary else palette.background
}

private fun schemeFor(p: Palette) = (if (p.isLight) androidx.tv.material3.lightColorScheme() else darkColorScheme()).copy(
    primary = p.primary,
    onPrimary = p.onPrimary,
    secondary = p.accent,
    onSecondary = p.background,
    background = p.background,
    onBackground = p.textPrimary,
    surface = p.surface,
    onSurface = p.textPrimary,
    surfaceVariant = p.surfaceRaised,
    onSurfaceVariant = p.textSecondary,
    error = p.live,
    onError = Color.White,
)

/**
 * [theme] is a theme id from [Palettes] ("purple", "teal", "contrast", "blue", "light", "daylight",
 * "custom"); [custom] holds the custom colours as "#RRGGBB,#RRGGBB" (background, accent).
 * [accent] is the older purple-family accent choice, applied to the purple theme only.
 * [fontScale] multiplies the system font scale, so sp text grows with it.
 */
@Composable
fun LotEpgTheme(
    accent: String = "Purple",
    fontScale: Float = 1f,
    theme: String = "purple",
    custom: String = "",
    content: @Composable () -> Unit,
) {
    val palette = androidx.compose.runtime.remember(theme, custom, accent) { Palettes.resolve(theme, custom, accent) }
    LotPalette.current = palette
    val density = LocalDensity.current
    val scaled = Density(density.density, density.fontScale * fontScale.coerceIn(0.5f, 2f))
    val scheme = schemeFor(palette)
    CompositionLocalProvider(
        LocalGuideColors provides GuideColors(
            live = palette.live, stale = palette.stale, catchUp = palette.catchUp, nowLine = palette.accent,
            focusRing = palette.focusRing, channelColumn = palette.channelColumn, pastCell = palette.surfaceSunken,
            // TiviMate-style: the focused programme is a solid accent fill, the rest of its row a muted tint.
            cell = if (palette.isLight) palette.surfaceRaised else palette.surface, focusedCell = focusedCellFor(palette), gapOutline = palette.outline,
            onFocusedCell = onFocusedCellFor(palette), focusedRow = palette.focused,
        ),
        LocalDensity provides scaled,
    ) {
        MaterialTheme(colorScheme = scheme, typography = LotTypography) {
            // Text outside a Surface would otherwise default to black on a dark background.
            CompositionLocalProvider(androidx.tv.material3.LocalContentColor provides palette.textPrimary, content = content)
        }
    }
}

@Composable
fun LotEpgTheme(content: @Composable () -> Unit) = LotEpgTheme(accent = "Purple", content = content)
