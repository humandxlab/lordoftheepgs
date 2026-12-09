package com.lordoftheepgs.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LotFocus
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.model.MultiviewLayout

/** What a tile shows under its video. */
data class MultiviewTile(val channelName: String, val nowTitle: String?)

/**
 * Multiview. D-pad moves focus between tiles (the focused tile has sound and a border), OK calls
 * [onFullscreen], Menu calls [onPickChannel] for the focused tile (or for the next free slot when
 * there is room and nothing is focused to replace), Back calls [onExit].
 */
@Composable
fun MultiviewScreen(
    controller: MultiviewController,
    tiles: List<MultiviewTile>,
    onPickChannel: (index: Int) -> Unit,
    onExit: () -> Unit,
    onFullscreen: (index: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) { requester.requestFocus() }
    val entries = controller.entries
    val rects = MultiviewLayout.rects(entries.size)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(requester)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val i = controller.focusedIndex
                fun move(dx: Int, dy: Int): Boolean {
                    controller.focus(MultiviewLayout.move(entries.size, i, dx, dy))
                    return true
                }
                when (ev.key) {
                    Key.DirectionLeft -> move(-1, 0)
                    Key.DirectionRight -> move(1, 0)
                    Key.DirectionUp -> move(0, -1)
                    Key.DirectionDown -> move(0, 1)
                    Key.DirectionCenter, Key.Enter -> { if (entries.isNotEmpty()) onFullscreen(i); true }
                    Key.Menu -> { onPickChannel(if (entries.isEmpty()) 0 else i); true }
                    Key.Back, Key.Escape -> { onExit(); true }
                    else -> false
                }
            },
    ) {
        val w = maxWidth
        val h = maxHeight
        entries.forEachIndexed { i, entry ->
            val r = rects.getOrNull(i) ?: return@forEachIndexed
            val focused = i == controller.focusedIndex
            val tile = tiles.getOrNull(i)
            val shape = LotShape.Card
            Box(
                Modifier
                    .offset(w * r.left, h * r.top)
                    .size(w * r.width, h * r.height)
                    .padding(4.dp) // 8dp gap between neighbouring tiles
                    .then(
                        if (focused) Modifier.shadow(LotFocus.GlowElevation, shape, ambientColor = LotFocus.Glow, spotColor = LotFocus.Glow) else Modifier,
                    )
                    .clip(shape)
                    .background(Color.Black)
                    .then(
                        if (focused) Modifier.border(LotFocus.BorderWidth, LotFocus.Border, shape) else Modifier,
                    ),
            ) {
                VideoSurface(entry.player, Modifier.fillMaxSize())
                if (tile != null) {
                    Row(
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(LotSpace.m)
                            .background(LotSurface.Glass, LotShape.Pill)
                            .padding(horizontal = LotSpace.l, vertical = LotSpace.s),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(LotSpace.s),
                    ) {
                        Text(
                            tile.channelName,
                            color = LotSurface.TextPrimary,
                            style = LotType.BodyStrong,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        tile.nowTitle?.let {
                            Text(
                                "\u00B7 $it",
                                color = LotSurface.TextSecondary,
                                style = LotType.Label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                }
            }
        }
    }
}
