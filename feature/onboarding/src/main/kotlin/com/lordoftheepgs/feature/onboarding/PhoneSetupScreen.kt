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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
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
) {
    Row(
        modifier.fillMaxSize().padding(64.dp),
        horizontalArrangement = Arrangement.spacedBy(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QrCode(qr, Modifier.size(360.dp))
        Column(Modifier.width(560.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Set up from your phone", fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Text(
                "Scan with your phone, type your login there, and it's sent straight to this TV over your home network.",
                fontSize = 20.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text("Or open this address on your phone", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(url, fontSize = 22.sp, fontFamily = FontFamily.Monospace)
            Text("One-time code", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(code, fontSize = 40.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            OnbButton("Cancel", onCancel, modifier = Modifier.width(180.dp))
        }
    }
}

/** Dark modules on a white tile with a quiet zone, so phone cameras read it reliably. */
@Composable
private fun QrCode(qr: QrMatrix, modifier: Modifier = Modifier) {
    Box(modifier.background(Color.White)) {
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
