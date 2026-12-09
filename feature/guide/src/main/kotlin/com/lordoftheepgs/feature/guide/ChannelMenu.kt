@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.lordoftheepgs.feature.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.GlassPanel
import com.lordoftheepgs.core.designsystem.LotButton
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.model.Channel

/**
 * Menu for a channel, opened from the guide's channel column: a glass sheet on the right edge. Back dismisses.
 * Rows: Watch, Record, Add to / Remove from favourites, Schedule, Programme info, Lock / Unlock. A row shows only
 * when its callback is given ([onWatch], [onFavorite] and [onDismiss] are required). Each callback runs after the menu
 * has asked to close, so the caller does not need to call [onDismiss] itself.
 */
@Composable
fun ChannelMenu(
    channel: Channel,
    isFavorite: Boolean,
    isLocked: Boolean,
    onWatch: () -> Unit,
    onFavorite: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onRecord: (() -> Unit)? = null,
    onSchedule: (() -> Unit)? = null,
    onInfo: (() -> Unit)? = null,
    onLock: (() -> Unit)? = null,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        repeat(12) {
            if (runCatching { first.requestFocus() }.isSuccess) return@LaunchedEffect
            withFrameNanos { }
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(modifier.fillMaxSize().background(LotSurface.Scrim)) {
            GlassPanel(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(420.dp).padding(vertical = LotSpace.l, horizontal = LotSpace.l)) {
                Text(
                    channelLabel(channel.displayNumber, channel.name),
                    style = LotType.Title, color = LotSurface.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Column(Modifier.focusRestorer(), verticalArrangement = Arrangement.spacedBy(LotSpace.s)) {
                    MenuRow("Watch", { onDismiss(); onWatch() }, Modifier.focusRequester(first), primary = true)
                    onRecord?.let { MenuRow("Record", { onDismiss(); it() }) }
                    MenuRow(if (isFavorite) "Remove from favourites" else "Add to favourites", { onDismiss(); onFavorite() })
                    onSchedule?.let { MenuRow("Channel schedule", { onDismiss(); it() }) }
                    onInfo?.let { MenuRow("Programme info", { onDismiss(); it() }) }
                    onLock?.let { MenuRow(if (isLocked) "Unlock channel" else "Lock channel", { onDismiss(); it() }) }
                    MenuRow("Close", onDismiss)
                }
            }
        }
    }
}

@Composable
private fun MenuRow(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false) {
    LotButton(text, onClick, modifier.width(372.dp), primary = primary)
}
