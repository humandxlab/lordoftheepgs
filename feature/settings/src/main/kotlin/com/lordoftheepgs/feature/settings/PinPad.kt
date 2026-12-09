package com.lordoftheepgs.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.GlassPanel
import com.lordoftheepgs.core.designsystem.LocalGuideColors
import com.lordoftheepgs.core.designsystem.LotFocus
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.model.ParentalLock

private const val CLEAR = "×"
private const val BACK = "←"

/** Four-digit PIN entry driven by the D-pad, on a glass panel. Calls [onDone] with the digits once the fourth is entered. */
@Composable
fun PinPad(onDone: (String) -> Unit, modifier: Modifier = Modifier, title: String = "Enter PIN") {
    var digits by remember { mutableStateOf("") }
    val len = ParentalLock.PIN_LENGTH
    val start = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { start.requestFocus() } }
    GlassPanel(modifier, padding = LotSpace.xxl) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(LotSpace.m)) {
            Text(title, style = LotType.Headline, color = LotSurface.TextPrimary, textAlign = TextAlign.Center)
            Row(
                Modifier.padding(vertical = LotSpace.s).semantics { contentDescription = "${digits.length} of $len digits entered" },
                horizontalArrangement = Arrangement.spacedBy(LotSpace.l),
            ) {
                repeat(len) { i ->
                    val filled = i < digits.length
                    Box(
                        Modifier.size(16.dp)
                            .background(if (filled) LotFocus.Border else Color.Transparent, LotShape.Pill)
                            .border(2.dp, if (filled) LotFocus.Border else LotSurface.TextTertiary, LotShape.Pill),
                    )
                }
            }
            val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf(CLEAR, "0", BACK))
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(LotSpace.m)) {
                    row.forEach { key ->
                        PadKey(
                            key,
                            description = when (key) { CLEAR -> "Clear"; BACK -> "Delete last digit"; else -> key },
                            modifier = if (key == "5") Modifier.focusRequester(start) else Modifier,
                        ) {
                            when (key) {
                                CLEAR -> digits = ""
                                BACK -> digits = digits.dropLast(1)
                                else -> if (digits.length < len) {
                                    digits += key
                                    if (digits.length == len) {
                                        val done = digits
                                        digits = ""
                                        onDone(done)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PadKey(label: String, description: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = LocalGuideColors.current
    Surface(
        onClick = onClick,
        modifier = modifier.size(width = 88.dp, height = 72.dp).semantics { contentDescription = description },
        shape = ClickableSurfaceDefaults.shape(LotShape.Card),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = LotSurface.Ink.copy(alpha = 0.08f),
            contentColor = LotSurface.TextPrimary,
            focusedContainerColor = colors.focusedCell,
            focusedContentColor = LotSurface.OnFocused,
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border.None,
            focusedBorder = Border(BorderStroke(LotFocus.BorderWidth, LotFocus.Border), shape = LotShape.Card),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = LotFocus.CellScale),
    ) {
        Box(Modifier.size(width = 88.dp, height = 72.dp), contentAlignment = Alignment.Center) {
            Text(label, style = LotType.Title)
        }
    }
}
