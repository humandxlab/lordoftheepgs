@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.lordoftheepgs.feature.dvr

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.EmptyState
import com.lordoftheepgs.core.designsystem.GlassDialog
import com.lordoftheepgs.core.designsystem.LotButton
import com.lordoftheepgs.core.designsystem.LotFocus
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.model.ChannelId
import com.lordoftheepgs.core.model.FollowMode
import com.lordoftheepgs.core.model.FollowedShow

/** Short label for what a follow does. */
fun followModeLabel(mode: FollowMode): String = when (mode) {
    FollowMode.Flag -> "Flag in guide"
    FollowMode.Remind -> "Remind me"
    FollowMode.Record -> "Record"
}

/**
 * The shows the viewer follows. Choosing one opens its options: flag only, remind, record, or unfollow.
 * Standalone full screen: it applies the safe area itself.
 */
@Composable
fun FollowedShowsScreen(
    shows: List<FollowedShow>,
    onSetMode: (FollowedShow, FollowMode) -> Unit,
    onUnfollow: (FollowedShow) -> Unit,
    modifier: Modifier = Modifier,
    channelNames: Map<ChannelId, String> = emptyMap(),
    onBrowseGuide: (() -> Unit)? = null,
) {
    if (shows.isEmpty()) {
        EmptyState(
            "No followed shows", "Choose Follow on a programme in the guide and its future airings will be flagged here.", modifier,
            actionLabel = onBrowseGuide?.let { "Browse the guide" }, onAction = onBrowseGuide,
        )
        return
    }
    var open by remember { mutableStateOf<FollowedShow?>(null) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestWhenReady() }
    Column(modifier.fillMaxSize().padding(LotSpace.Safe), verticalArrangement = Arrangement.spacedBy(LotSpace.l)) {
        Text("Followed shows", style = LotType.Title, color = LotSurface.TextPrimary)
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f).focusRestorer(),
            verticalArrangement = Arrangement.spacedBy(LotSpace.s),
            contentPadding = PaddingValues(vertical = LotSpace.s, horizontal = LotSpace.xs),
        ) {
            items(shows, key = { it.key }) { show ->
                val where = show.channelId?.let { channelNames[it] ?: "One channel" } ?: "Any channel"
                val line = "$where · ${followModeLabel(show.mode)}"
                Surface(
                    onClick = { open = show },
                    modifier = Modifier
                        .fillMaxWidth().height(64.dp)
                        .let { if (show === shows.first()) it.focusRequester(first) else it }
                        .semantics { contentDescription = "${show.title}. $line" },
                    shape = ClickableSurfaceDefaults.shape(LotShape.Card),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = Color.White.copy(alpha = 0.06f),
                        contentColor = LotSurface.TextPrimary,
                        focusedContainerColor = LotSurface.Raised,
                        focusedContentColor = Color.White,
                    ),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = LotFocus.CellScale),
                    glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(LotFocus.Glow, LotFocus.GlowElevation)),
                    border = ClickableSurfaceDefaults.border(
                        focusedBorder = Border(BorderStroke(LotFocus.BorderWidth, LotFocus.Border), shape = LotShape.Card),
                    ),
                ) {
                    Column(Modifier.fillMaxSize().padding(horizontal = LotSpace.l), verticalArrangement = Arrangement.Center) {
                        Text(show.title, style = LotType.BodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(line, style = LotType.Label, color = LotSurface.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
    val s = open
    if (s != null) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(s.key) { focus.requestWhenReady() }
        Dialog(onDismissRequest = { open = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            GlassDialog(title = s.title, body = "What should happen when it is on?") {
                FollowMode.entries.forEach { m ->
                    val label = if (m == s.mode) followModeLabel(m) + " (current)" else followModeLabel(m)
                    LotButton(label, { open = null; onSetMode(s, m) }, if (m == s.mode) Modifier.focusRequester(focus) else Modifier, primary = m == s.mode)
                }
                LotButton("Unfollow", { open = null; onUnfollow(s) })
                LotButton("Close", { open = null })
            }
        }
    }
}
