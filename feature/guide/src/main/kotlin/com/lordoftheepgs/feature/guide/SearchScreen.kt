package com.lordoftheepgs.feature.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LocalGuideColors
import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.Browse
import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ChannelId
import com.lordoftheepgs.core.model.TimeLabels
import java.time.Instant
import java.time.ZoneId

/** Search: channels by name or number, programmes by title. */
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
    val colors = LocalGuideColors.current
    val focus = remember { FocusRequester() }
    val channelHits = remember(query, channels) { Browse.searchChannels(query, channels).take(20) }
    val programmeHits = remember(query, schedules, now) { Browse.searchProgrammes(query, schedules, now, 30) }
    val names = remember(channels) { channels.associateBy { it.id } }

    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Search", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        BasicTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 20.sp),
            cursorBrush = SolidColor(colors.nowLine),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus)
                .background(colors.cell, RoundedCornerShape(8.dp))
                .border(2.dp, colors.gapOutline, RoundedCornerShape(8.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            decorationBox = { inner ->
                if (query.isEmpty()) Text("Channel name, number or programme", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 20.sp)
                inner()
            },
        )
        if (query.isBlank() && history.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Recent searches", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                history.take(5).forEach { q -> ResultRow(q, "") { query = q } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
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
        if (query.isNotBlank() && channelHits.isEmpty() && programmeHits.isEmpty()) {
            Text("No channels or programmes match \"$query\".", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

@Composable
private fun ResultColumn(title: String, modifier: Modifier, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
    }
}

@Composable
private fun ResultRow(title: String, subtitle: String, onClick: () -> Unit) {
    val colors = LocalGuideColors.current
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(6.dp)),
        colors = ClickableSurfaceDefaults.colors(containerColor = colors.cell, focusedContainerColor = colors.focusedCell),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), verticalArrangement = Arrangement.Center) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            if (subtitle.isNotEmpty()) Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
