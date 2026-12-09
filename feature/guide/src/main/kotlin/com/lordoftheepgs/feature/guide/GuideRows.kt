@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.lordoftheepgs.feature.guide

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

/** A 64dp focusable list row in the shared focus style. */
@Composable
internal fun ListRow(
    onClick: () -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    dim: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(64.dp).semantics { contentDescription = description },
        shape = ClickableSurfaceDefaults.shape(LotShape.Card),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = LotSurface.Ink.copy(alpha = if (dim) 0.03f else 0.06f),
            contentColor = if (dim) LotSurface.TextSecondary else LotSurface.TextPrimary,
            focusedContainerColor = LotSurface.Raised,
            focusedContentColor = LotSurface.OnFocused,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = LotFocus.CellScale),
        glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(LotFocus.Glow, LotFocus.GlowElevation)),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(LotFocus.BorderWidth, LotFocus.Border), shape = LotShape.Card),
        ),
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = LotSpace.l),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LotSpace.l),
            content = content,
        )
    }
}

/** Small pill label such as LIVE or Catch-up; violet when [accent]. */
@Composable
internal fun Badge(text: String, accent: Boolean = false) {
    Text(
        text,
        style = LotType.Caption,
        color = if (accent) LotSurface.TextPrimary else LotSurface.TextSecondary,
        modifier = Modifier
            .background(if (accent) LotFocus.Border.copy(alpha = 0.35f) else LotSurface.Ink.copy(alpha = 0.10f), LotShape.Pill)
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

/** "7 Harbour News": number then name. */
internal fun channelLabel(number: String?, name: String): String =
    listOfNotNull(number?.takeIf { it.isNotBlank() }, name).joinToString(" ")
