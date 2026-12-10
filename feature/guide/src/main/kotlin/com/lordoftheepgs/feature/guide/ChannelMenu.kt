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
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
 * The channel panel (long OK on the TV Guide, or OK on a channel name): a sheet on the right edge in sections,
 * as in TiviMate 5.3.3. Top: Search, Settings. Programme (headed by its title): Record, Add to My list,
 * Programme description. Channel (headed by its name): Watch, Add to / Remove from Favorites, Channel schedule.
 * A row shows only when its callback is given, so there are no dead entries. Up from the first row wraps to the
 * last and Down from the last wraps to the first. Back dismisses.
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
    programmeTitle: String? = null,
    onSearch: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    onFollow: (() -> Unit)? = null,
) {
    data class Row(val label: String, val action: () -> Unit)
    val top = listOfNotNull(onSearch?.let { Row("Search", it) }, onSettings?.let { Row("Settings", it) })
    val programme = listOfNotNull(
        onRecord?.let { Row("Record", it) },
        onFollow?.let { Row("Add to My list", it) },
        onInfo?.let { Row("Programme description", it) },
    )
    val channelRows = listOfNotNull(
        Row("Watch", onWatch),
        Row(if (isFavorite) "Remove from Favorites" else "Add to Favorites", onFavorite),
        onSchedule?.let { Row("Channel schedule", it) },
        onLock?.let { Row(if (isLocked) "Unlock channel" else "Lock channel", it) },
    )
    val all = top + programme + channelRows
    val focus = remember(all.size) { List(all.size) { FocusRequester() } }
    // Focus starts on Watch, the most likely pick.
    val start = top.size + programme.size
    LaunchedEffect(Unit) {
        repeat(12) {
            if (runCatching { focus[start].requestFocus() }.isSuccess) return@LaunchedEffect
            withFrameNanos { }
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(modifier.fillMaxSize().background(LotSurface.Scrim)) {
            GlassPanel(Modifier.align(Alignment.CenterEnd).padding(LotSpace.Safe).fillMaxHeight().width(420.dp)) {
                Column(Modifier.focusRestorer().verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(LotSpace.xs)) {
                    val sections = listOf(null to top, (if (programme.isEmpty()) null else (programmeTitle ?: "Programme")) to programme,
                        channelLabel(channel.displayNumber, channel.name) to channelRows)
                    var offset = 0
                    sections.forEach { (heading, list) ->
                        if (heading != null) Heading(heading)
                        val base = offset
                        list.forEachIndexed { j, r ->
                            val idx = base + j
                            MenuRow(r.label, { onDismiss(); r.action() }, Modifier
                                .focusRequester(focus[idx])
                                .onPreviewKeyEvent { e ->
                                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    when {
                                        e.key == Key.DirectionUp && idx == 0 -> { runCatching { focus.last().requestFocus() }; true }
                                        e.key == Key.DirectionDown && idx == all.lastIndex -> { runCatching { focus.first().requestFocus() }; true }
                                        else -> false
                                    }
                                })
                        }
                        offset += list.size
                    }
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, Modifier.padding(top = LotSpace.m, bottom = 2.dp), style = LotType.Label, color = LotSurface.TextSecondary,
        maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun MenuRow(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false) {
    LotButton(text, onClick, modifier.width(372.dp), primary = primary)
}
