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
    val Title = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold)
    val Headline = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)
    val Body = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal)
    val BodyStrong = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    val Label = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
    /** Badges and the time ruler only; nothing smaller than this anywhere. */
    val Caption = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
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

object LotShape {
    val Cell = RoundedCornerShape(8.dp)
    val Card = RoundedCornerShape(12.dp)
    val Panel = RoundedCornerShape(20.dp)
    val Pill = RoundedCornerShape(50)
}

object LotFocus {
    const val CardScale = 1.08f
    const val ButtonScale = 1.05f
    const val CellScale = 1.03f
    val Border = Color(0xFFC4A6FF)
    val BorderWidth = 2.dp
    val Glow = Color(0xFF7C3AED).copy(alpha = 0.45f)
    val GlowElevation = 12.dp
}

object LotSurface {
    val Background = Purple.Background
    val Surface = Purple.Surface
    val Raised = Purple.SurfaceRaised
    /** Frosted panel colour for overlays drawn over video or content. */
    val Glass = Purple.Surface.copy(alpha = 0.88f)
    val Scrim = Color.Black.copy(alpha = 0.6f)
    val TextPrimary = Purple.TextPrimary
    val TextSecondary = Purple.TextSecondary
    val TextTertiary = Purple.TextSecondary.copy(alpha = 0.8f)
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
