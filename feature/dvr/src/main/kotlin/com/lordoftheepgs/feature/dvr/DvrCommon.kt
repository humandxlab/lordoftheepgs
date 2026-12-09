package com.lordoftheepgs.feature.dvr

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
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
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.designsystem.Purple
import com.lordoftheepgs.core.model.TimeLabels
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayFormat = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())

/** "Fri 7 Mar · 8:30 PM": the same clock format as the guide. */
internal fun formatWhen(at: Instant, zone: ZoneId = ZoneId.systemDefault()): String =
    dayFormat.format(at.atZone(zone)) + " · " + TimeLabels.clock(at, zone)

/** "1 h 30 min", "45 min". */
internal fun formatLength(start: Instant, end: Instant): String {
    val minutes = Duration.between(start, end).toMinutes().coerceAtLeast(0)
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0L -> "$m min"
        m == 0L -> "$h h"
        else -> "$h h $m min"
    }
}

/** Quiet text tab: no fill at rest, a soft fill when selected, the standard lift, border and glow on focus. */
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

/** Requests focus once the target is attached; lazy items appear a frame or two after composition. */
internal suspend fun androidx.compose.ui.focus.FocusRequester.requestWhenReady() {
    repeat(12) {
        if (runCatching { requestFocus() }.isSuccess) return
        androidx.compose.runtime.withFrameNanos { }
    }
}
