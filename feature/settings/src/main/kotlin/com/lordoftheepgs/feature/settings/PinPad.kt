package com.lordoftheepgs.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LocalGuideColors
import com.lordoftheepgs.core.model.ParentalLock

/** Four-digit PIN entry driven by the D-pad. Calls [onDone] with the digits once the fourth is entered. */
@Composable
fun PinPad(onDone: (String) -> Unit, modifier: Modifier = Modifier, title: String = "Enter PIN") {
    var digits by remember { mutableStateOf("") }
    val len = ParentalLock.PIN_LENGTH
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Text(
            List(len) { if (it < digits.length) "●" else "○" }.joinToString("  "),
            fontSize = 28.sp,
            color = MaterialTheme.colorScheme.secondary,
        )
        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("Clear", "0", "Back"))
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { key ->
                    PadKey(key) {
                        when (key) {
                            "Clear" -> digits = ""
                            "Back" -> digits = digits.dropLast(1)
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

@Composable
private fun PadKey(label: String, onClick: () -> Unit) {
    val colors = LocalGuideColors.current
    Surface(
        onClick = onClick,
        modifier = Modifier.width(88.dp).size(width = 88.dp, height = 56.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(containerColor = colors.cell, focusedContainerColor = colors.focusedCell),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Column(Modifier.size(width = 88.dp, height = 56.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, fontSize = if (label.length > 1) 14.sp else 22.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
