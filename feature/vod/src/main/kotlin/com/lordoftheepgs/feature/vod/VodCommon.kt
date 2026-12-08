package com.lordoftheepgs.feature.vod

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.lordoftheepgs.core.designsystem.LocalGuideColors

internal fun initials(title: String): String {
    val words = title.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        words.isEmpty() -> "?"
        words.size == 1 -> words[0].take(2).uppercase()
        else -> "${words[0].first()}${words[1].first()}".uppercase()
    }
}

/** Poster image over an initials tile; the tile shows while loading or if the image fails. */
@Composable
internal fun PosterArt(title: String, imageUrl: String?, modifier: Modifier = Modifier) {
    val colors = LocalGuideColors.current
    Box(modifier.background(colors.cell), contentAlignment = Alignment.Center) {
        Text(
            initials(title),
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
internal fun PosterCard(
    title: String,
    imageUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    width: Dp = 150.dp,
) {
    val colors = LocalGuideColors.current
    Column(modifier.size(width = width, height = width * 1.5f + 44.dp)) {
        Surface(
            onClick = onClick,
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = colors.cell,
                focusedContainerColor = colors.focusedCell,
            ),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(
                    BorderStroke(3.dp, colors.focusRing),
                    shape = RoundedCornerShape(8.dp),
                ),
            ),
            modifier = Modifier.size(width = width, height = width * 1.5f),
        ) {
            Box(Modifier.fillMaxSize()) {
                PosterArt(title, imageUrl, Modifier.fillMaxSize())
                if (progress != null) {
                    Box(
                        Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(5.dp)
                            .background(colors.pastCell),
                    ) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progress.coerceIn(0f, 1f))
                                .background(colors.nowLine),
                        )
                    }
                }
            }
        }
        Text(
            title,
            fontSize = 14.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** Focusable pill button used on the details screens. */
@Composable
internal fun ActionButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false) {
    val colors = LocalGuideColors.current
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (primary) MaterialTheme.colorScheme.primary else colors.cell,
            contentColor = MaterialTheme.colorScheme.onSurface,
            focusedContainerColor = if (primary) MaterialTheme.colorScheme.primary else colors.focusedCell,
            focusedContentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                BorderStroke(1.dp, colors.gapOutline),
                shape = RoundedCornerShape(8.dp),
            ),
            focusedBorder = Border(
                BorderStroke(3.dp, colors.focusRing),
                shape = RoundedCornerShape(8.dp),
            ),
        ),
        modifier = modifier,
    ) {
        Text(label, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
    }
}

internal fun formatTime(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
