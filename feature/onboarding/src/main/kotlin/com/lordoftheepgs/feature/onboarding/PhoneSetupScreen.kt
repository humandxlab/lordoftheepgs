package com.lordoftheepgs.feature.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LotButton
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.pairing.QrMatrix

private const val QUIET_ZONE = 4

/** Shows a QR code and one-time code so a phone can send the login straight to this TV. */
@Composable
fun PhoneSetupScreen(
    qr: QrMatrix,
    url: String,
    code: String,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    problem: String? = null,
) {
    val focus = remember { FocusRequester() }
    Row(
        modifier.fillMaxSize().padding(LotSpace.Safe),
        horizontalArrangement = Arrangement.spacedBy(LotSpace.xxxl),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QrCode(qr, Modifier.size(320.dp))
        Column(Modifier.width(480.dp), verticalArrangement = Arrangement.spacedBy(LotSpace.m)) {
            Text("Set up from your phone", style = LotType.Title, color = LotSurface.TextPrimary)
            Text(
                "Scan the code with your phone's camera and type your login there. Your phone locks it so only this TV can open it, and passes it through matriarch.humandx.ca.",
                style = LotType.Body,
                color = LotSurface.TextSecondary,
            )
            Text(problem ?: "Waiting for your phone… A new code appears every five minutes.", style = LotType.BodyStrong, color = LotSurface.TextPrimary, modifier = Modifier.padding(top = LotSpace.s))
            Text("Check that your phone shows this code", style = LotType.Label, color = LotSurface.TextSecondary, modifier = Modifier.padding(top = LotSpace.s))
            Text(code, style = LotType.Display, fontFamily = FontFamily.Monospace, color = LotSurface.TextPrimary)
            LotButton("Cancel", onCancel, Modifier.padding(top = LotSpace.l).width(200.dp).focusRequester(focus))
        }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

/** Dark modules on a white tile with a quiet zone, so phone cameras read it reliably. */
@Composable
private fun QrCode(qr: QrMatrix, modifier: Modifier = Modifier) {
    Box(modifier.background(Color.White, LotShape.Panel)) {
        Canvas(Modifier.fillMaxSize()) {
            val cells = qr.size + QUIET_ZONE * 2
            val cell = size.minDimension / cells
            for (y in 0 until qr.size) {
                for (x in 0 until qr.size) {
                    if (qr[x, y]) {
                        drawRect(
                            color = Color.Black,
                            topLeft = Offset((x + QUIET_ZONE) * cell, (y + QUIET_ZONE) * cell),
                            size = Size(cell + 0.5f, cell + 0.5f),
                        )
                    }
                }
            }
        }
    }
}
