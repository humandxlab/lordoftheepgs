package com.lordoftheepgs.feature.guide

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.EmptyState
import com.lordoftheepgs.core.designsystem.LocalGuideColors
import com.lordoftheepgs.core.designsystem.LotFocus
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.Browse
import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ChannelId
import com.lordoftheepgs.core.model.TimeLabels
import java.time.Instant
import java.time.ZoneId

/** Search: channels by name or number, programmes by title. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SearchScreen(
    channels: List<Channel>,
    schedules: Map<ChannelId, List<Airing>>,
    now: Instant,
    zone: ZoneId,
    onChannel: (Channel) -> Unit,
    onProgramme: (Airing) -> Unit,
    modifier: Modifier = Modifier,
    /** Recent searches, newest first, shown while the box is empty. */
    history: List<String> = emptyList(),
    /** Called with the query when the user opens a result from it. */
    onQuery: (String) -> Unit = {},
) {
    var query by remember { mutableStateOf("") }
    var fieldFocused by remember { mutableStateOf(false) }
    val colors = LocalGuideColors.current
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val channelHits = remember(query, channels) { Browse.searchChannels(query, channels).take(20) }
    val programmeHits = remember(query, schedules, now) { Browse.searchProgrammes(query, schedules, now, 30) }
    val names = remember(channels) { channels.associateBy { it.id } }
    val searching = query.isNotBlank()

    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(LotSpace.xl)) {
        BasicTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            textStyle = LotType.Headline.copy(color = LotSurface.TextPrimary),
            cursorBrush = SolidColor(colors.nowLine),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Search,
            ),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .focusRequester(focus)
                .onFocusChanged { fieldFocused = it.isFocused }
                .background(if (fieldFocused) colors.focusedCell else colors.cell, LotShape.Card)
                .border(
                    if (fieldFocused) BorderStroke(LotFocus.BorderWidth, LotFocus.Border) else BorderStroke(0.dp, Color.Transparent),
                    LotShape.Card,
                )
                .padding(horizontal = LotSpace.xl),
            decorationBox = { inner ->
                androidx.compose.foundation.layout.Box(contentAlignment = androidx.compose.ui.Alignment.CenterStart, modifier = Modifier.fillMaxSize()) {
                    if (query.isEmpty()) Text("Search channels and programmes", style = LotType.Headline, color = LotSurface.TextTertiary)
                    inner()
                }
            },
        )
        when {
            searching && channelHits.isEmpty() && programmeHits.isEmpty() ->
                EmptyState("No results", "Nothing matches \"$query\". Try a channel name, a number or part of a title.", Modifier.weight(1f))
            !searching && history.isEmpty() ->
                EmptyState("Search the guide", "Type a channel name, a number or a programme title.", Modifier.weight(1f))
            !searching -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(LotSpace.s)) {
                Text("Recent searches", style = LotType.Label, color = LotSurface.TextTertiary)
                LazyColumn(Modifier.focusRestorer(), verticalArrangement = Arrangement.spacedBy(LotSpace.s), contentPadding = PaddingValues(LotSpace.s)) {
                    items(history.take(5), key = { it }) { q -> ResultRow(q, "") { query = q } }
                }
            }
            else -> Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(LotSpace.xl)) {
                ResultColumn("Channels", Modifier.weight(1f)) {
                    items(channelHits, key = { it.id.value }) { c ->
                        ResultRow("${c.displayNumber.orEmpty()}  ${c.name}".trim(), c.groups.firstOrNull().orEmpty()) { onQuery(query); onChannel(c) }
                    }
                }
                ResultColumn("Programmes", Modifier.weight(1f)) {
                    items(programmeHits, key = { it.id }) { a ->
                        ResultRow(a.title, "${names[a.channelId]?.name.orEmpty()} · ${TimeLabels.clock(a.start, zone)}") { onQuery(query); onProgramme(a) }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ResultColumn(title: String, modifier: Modifier, content: LazyListScope.() -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(LotSpace.s)) {
        Text(title, style = LotType.Label, color = LotSurface.TextTertiary)
        LazyColumn(
            Modifier.focusRestorer(),
            verticalArrangement = Arrangement.spacedBy(LotSpace.s),
            contentPadding = PaddingValues(LotSpace.s),
            content = content,
        )
    }
}

@Composable
private fun ResultRow(title: String, subtitle: String, onClick: () -> Unit) {
    val colors = LocalGuideColors.current
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(64.dp),
        shape = ClickableSurfaceDefaults.shape(LotShape.Card),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = colors.cell,
            focusedContainerColor = colors.focusedCell,
            contentColor = LotSurface.TextPrimary,
            focusedContentColor = LotSurface.OnFocused,
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border.None,
            focusedBorder = Border(BorderStroke(LotFocus.BorderWidth, LotFocus.Border), shape = LotShape.Card),
        ),
        glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(LotFocus.Glow, LotFocus.GlowElevation)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = LotFocus.CellScale),
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = LotSpace.l), verticalArrangement = Arrangement.Center) {
            Text(title, style = LotType.BodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotEmpty()) Text(subtitle, style = LotType.Label, color = LotSurface.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
