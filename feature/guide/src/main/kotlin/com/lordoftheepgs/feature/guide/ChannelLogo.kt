package com.lordoftheepgs.feature.guide

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.transformations
import coil3.size.Size
import coil3.transform.Transformation
import com.lordoftheepgs.core.designsystem.LotPalette
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.LogoStyle

// Compiled once (each Regex holds native ICU memory freed only by a GC finaliser; these run per item).
private val CHANNELLOGO_RX0 = Regex("^\\s*[\\[(]?[A-Za-z]{2,3}[\\])]?\\s*[|:\\-]+\\s*")
private val CHANNELLOGO_RX1 = Regex("^\\s*\\[[^\\]]*\\]\\s*")
private val CHANNELLOGO_RX2 = Regex("[^\\p{L}\\p{N}]+")

/** How channel logos show: on or off, and how they sit on the theme's tiles. Provided at the app root. */
data class LogoPrefs(val show: Boolean = true, val style: LogoStyle = LogoStyle.Auto)

val LocalLogoPrefs = staticCompositionLocalOf { LogoPrefs() }

/**
 * A channel's logo in a 48x32 tile. Logos that would vanish on the theme (a black logo on a dark
 * tile, a white one on a light tile) are inverted automatically, keeping their transparency; the
 * result is cached per theme. Initials show while loading, when there is no logo, when it fails,
 * and when logos are turned off, so no row is ever blank.
 */
@Composable
internal fun ChannelLogoTile(channel: Channel) {
    val prefs = LocalLogoPrefs.current
    val light = LotPalette.current.isLight
    val initials = remember(channel.name) { initialsOf(channel.name) }
    val plate = prefs.style == LogoStyle.LightPlate
    var loaded by remember(channel.logoUrl) { mutableStateOf(false) }
    Box(
        Modifier.size(width = 48.dp, height = 32.dp)
            // Light themes put loaded logos on a dark plate: most channel logos are drawn for dark screens, and a
            // white logo on a pale tile vanishes (R-48). Dark single-colour logos are still inverted on it.
            .background(
                when {
                    plate && loaded -> Color(0xFFF2F0F6)
                    light && loaded -> Color(0xFF2A2236)
                    else -> LotSurface.Raised
                },
                RoundedCornerShape(6.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (!loaded) Text(initials, style = LotType.Caption, color = LotSurface.TextSecondary, maxLines = 1)
        val url = channel.logoUrl
        if (prefs.show && !url.isNullOrBlank()) {
            val context = LocalContext.current
            val request = remember(url, light, prefs.style) {
                val tf = when (prefs.style) {
                    LogoStyle.Plain, LogoStyle.LightPlate -> null
                    LogoStyle.Inverted -> LogoContrast(darkTile = true, always = true)
                    LogoStyle.Auto -> LogoContrast(darkTile = true, always = false)
                }
                ImageRequest.Builder(context).data(url).apply { if (tf != null) transformations(tf) }.build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(width = 44.dp, height = 28.dp).padding(1.dp),
                onSuccess = { loaded = true },
                onError = { loaded = false },
            )
        }
    }
}

/**
 * Inverts a logo's colours, keeping alpha, when it would disappear on the tile: on a dark tile a
 * logo whose visible pixels are mostly dark, on a light tile one whose visible pixels are mostly
 * light. Colourful logos (high saturation) are left alone; they read on either.
 */
class LogoContrast(private val darkTile: Boolean, private val always: Boolean) : Transformation() {
    override val cacheKey: String = "logo-contrast-$darkTile-$always"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        if (!always && !needsInvert(input)) return input
        val out = Bitmap.createBitmap(input.width, input.height, Bitmap.Config.ARGB_8888)
        val invert = ColorMatrix(floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f,
        ))
        Canvas(out).drawBitmap(input, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(invert) })
        return out
    }

    private fun needsInvert(b: Bitmap): Boolean {
        val step = maxOf(1, minOf(b.width, b.height) / 48)
        var weight = 0.0; var lum = 0.0; var sat = 0.0
        val bmp = if (android.os.Build.VERSION.SDK_INT >= 26 && b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false) else b
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) {
                val c = bmp.getPixel(x, y)
                val a = (c ushr 24 and 0xFF) / 255.0
                if (a > 0.1) {
                    val r = (c shr 16 and 0xFF) / 255.0; val g = (c shr 8 and 0xFF) / 255.0; val bl = (c and 0xFF) / 255.0
                    val mx = maxOf(r, g, bl); val mn = minOf(r, g, bl)
                    lum += a * (0.2126 * r + 0.7152 * g + 0.0722 * bl)
                    sat += a * (if (mx == 0.0) 0.0 else (mx - mn) / mx)
                    weight += a
                }
                x += step
            }
            y += step
        }
        if (weight == 0.0) return false
        val l = lum / weight; val s = sat / weight
        // A logo with an opaque background of its own (a full tile) is left as it is.
        val coverage = weight / (((bmp.width + step - 1) / step) * ((bmp.height + step - 1) / step)).toDouble()
        if (coverage > 0.92) return false
        // On a dark tile only near-monochrome dark logos flip. On a light tile a mostly white logo vanishes even
        // with a little colour in it, so the bar there is lower.
        return if (darkTile) s <= 0.35 && l < 0.28 else s <= 0.5 && l > 0.62
    }
}

/**
 * Up to three letters for a channel, from its words, after dropping the provider's prefixes such
 * as "CA |", "US:" or "[UK]" and quality tags: "CA | CBC News HD" gives "CN".
 */
internal fun initialsOf(name: String): String {
    var n = name.trim()
    n = n.replace(CHANNELLOGO_RX0, "")
    n = n.replace(CHANNELLOGO_RX1, "")
    val words = n.split(CHANNELLOGO_RX2).filter { it.isNotBlank() }
        .filterNot { it.uppercase() in setOf("HD", "FHD", "UHD", "SD", "4K", "HEVC", "H265") }
    val letters = words.take(3).joinToString("") { it.first().uppercase() }
    return letters.ifEmpty { name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "TV" }
}
