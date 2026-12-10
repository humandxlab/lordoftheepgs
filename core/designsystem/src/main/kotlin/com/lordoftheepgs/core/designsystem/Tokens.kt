package com.lordoftheepgs.core.designsystem

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Typography

/**
 * Design tokens for a 10-foot screen. One accent, used rarely: violet marks focus, the now line and
 * the main action. Everything else is near-black with three tones of white text.
 */
object LotType {
    val Display = TextStyle(fontSize = 40.sp, lineHeight = 48.sp, fontWeight = FontWeight.Bold)
    val Title = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold)
    val Headline = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold)
    val Body = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Normal)
    val BodyStrong = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
    val Label = TextStyle(fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
    /** Badges and the time ruler only; nothing smaller than this anywhere. */
    val Caption = TextStyle(fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
}

object LotSpace {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val xxxl = 48.dp

    /** TV safe area: keep content clear of overscan on every screen. */
    val SafeHorizontal = 48.dp
    val SafeVertical = 27.dp
    val Safe = PaddingValues(horizontal = SafeHorizontal, vertical = SafeVertical)
}

/** Rectangles with slightly rounded corners everywhere (TV-guide style); no circles or pills for focus. */
object LotShape {
    val Cell = RoundedCornerShape(4.dp)
    val Card = RoundedCornerShape(6.dp)
    val Panel = RoundedCornerShape(8.dp)
    /** Buttons, chips and tags. The name stays for existing callers; the shape is a rectangle now. */
    val Pill = RoundedCornerShape(6.dp)
}

object LotFocus {
    // Flat focus: a filled rectangle, no lift on buttons or guide cells (posters keep a small one).
    const val CardScale = 1.04f
    const val ButtonScale = 1.0f
    const val CellScale = 1.0f
    val Border get() = LotPalette.current.accent
    val BorderWidth = 2.dp
    val Glow get() = LotPalette.current.primary.copy(alpha = if (LotPalette.current.isLight) 0.30f else 0.45f)
    /** No glow or shadow under focused items. */
    val GlowElevation = 0.dp
}

object LotSurface {
    val Background get() = Purple.Background
    val Surface get() = Purple.Surface
    val Raised get() = Purple.SurfaceRaised
    /** Frosted panel colour for overlays drawn over video or content. */
    val Glass get() = Purple.Surface.copy(alpha = if (LotPalette.current.isLight) 0.94f else 0.88f)
    val Scrim = Color.Black.copy(alpha = 0.6f)
    val TextPrimary get() = Purple.TextPrimary
    val TextSecondary get() = Purple.TextSecondary
    val TextTertiary get() = Purple.TextSecondary.copy(alpha = 0.8f)
    /** Faint fills and dividers: white on dark themes, near-black on light ones. Use with alpha. */
    val Ink get() = LotPalette.current.ink
    /** Text and icons on a focused row, cell or button. */
    val OnFocused get() = LotPalette.current.onFocused
    val OnPrimary get() = LotPalette.current.onPrimary
}

internal val LotTypography = Typography(
    displaySmall = LotType.Display,
    headlineLarge = LotType.Title,
    headlineMedium = LotType.Title,
    headlineSmall = LotType.Headline,
    titleLarge = LotType.Headline,
    titleMedium = LotType.BodyStrong,
    titleSmall = LotType.Label,
    bodyLarge = LotType.Body,
    bodyMedium = LotType.Body,
    bodySmall = LotType.Label,
    labelLarge = LotType.Label,
    labelMedium = LotType.Label,
    labelSmall = LotType.Caption,
)
