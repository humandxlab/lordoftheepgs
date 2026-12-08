package com.lordoftheepgs.core.data.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.lordoftheepgs.core.data.LogoCache
import com.lordoftheepgs.core.data.LogoImage
import com.lordoftheepgs.core.designsystem.LocalGuideColors
import com.lordoftheepgs.core.model.Initials
import com.lordoftheepgs.core.model.LogoTreatment

/** Provide once near the root so every [ChannelLogo] shares one cache. */
val LocalLogoCache = staticCompositionLocalOf<LogoCache?> { null }

/**
 * A channel's logo on a square tile. Dark logos get a light plate, single-colour dark logos can be
 * inverted (see [LogoCache]'s allowInvert), everything else sits on the tile as is. No URL, no
 * cache, or a failed download shows the initials tile instead. [seed] picks the initials tile
 * colour; pass the channel id so it stays stable.
 */
@Composable
fun ChannelLogo(
    url: String?,
    name: String,
    size: Dp,
    modifier: Modifier = Modifier,
    seed: String = name,
) {
    val cache = LocalLogoCache.current
    val loaded by produceState<LogoImage?>(initialValue = null, url, cache) {
        value = if (url.isNullOrBlank() || cache == null) null else cache.load(url)
    }
    val shape = RoundedCornerShape(6.dp)
    val image = loaded
    Box(modifier.size(size).clip(shape), contentAlignment = Alignment.Center) {
        if (image == null) {
            Box(Modifier.size(size).background(Color(Initials.color(seed))), contentAlignment = Alignment.Center) {
                Text(
                    Initials.of(name),
                    fontSize = (size.value * 0.34f).sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        } else {
            val plate = when (image.analysis.treatment) {
                LogoTreatment.LightPlate -> MaterialTheme.colorScheme.onSurface
                else -> LocalGuideColors.current.channelColumn
            }
            val tint = if (image.analysis.treatment == LogoTreatment.Inverted) {
                ColorFilter.tint(MaterialTheme.colorScheme.onSurface, BlendMode.SrcIn)
            } else null
            Box(Modifier.size(size).background(plate), contentAlignment = Alignment.Center) {
                Image(
                    bitmap = image.bitmap.asImageBitmap(),
                    contentDescription = name,
                    contentScale = ContentScale.Fit,
                    colorFilter = tint,
                    modifier = Modifier.size(size).padding(size * 0.1f),
                )
            }
        }
    }
}
