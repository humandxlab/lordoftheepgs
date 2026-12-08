package com.lordoftheepgs.tv

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import com.lordoftheepgs.core.model.Browse
import com.lordoftheepgs.core.model.DetailAction
import com.lordoftheepgs.core.model.TimeLabels
import com.lordoftheepgs.feature.guide.FilterChips
import com.lordoftheepgs.feature.guide.GuideCell
import com.lordoftheepgs.feature.guide.GuideScreen
import com.lordoftheepgs.feature.guide.NowNextList
import com.lordoftheepgs.feature.guide.ProgrammeDetailsPanel
import com.lordoftheepgs.feature.guide.SearchScreen
import com.lordoftheepgs.feature.player.BannerInfo
import com.lordoftheepgs.feature.player.ChannelBanner
import com.lordoftheepgs.feature.player.NumberEntryBadge
import com.lordoftheepgs.feature.player.TuneFailedPanel
import com.lordoftheepgs.feature.player.TuneState
import com.lordoftheepgs.feature.player.VideoSurface
import kotlinx.coroutines.delay
import java.time.Duration

@Composable
fun LotEpgApp(app: AppState) {

    // The store drives everything; the window spans recent catch-up to tomorrow evening.
    LaunchedEffect(Unit) {
        val start = app.now
        app.store.observe(start.minus(Duration.ofDays(7)), start.plus(Duration.ofDays(2))).collect { app.onSnapshot(it) }
    }
    LaunchedEffect(Unit) {
        while (true) {
            app.now = java.time.Instant.now()
            app.tickNumberEntry(SystemClock.uptimeMillis())
            delay(500)
        }
    }

    val rootFocus = remember { FocusRequester() }
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val t = SystemClock.uptimeMillis()
                val digit = when (e.key) {
                    Key.Zero, Key.NumPad0 -> '0'; Key.One, Key.NumPad1 -> '1'; Key.Two, Key.NumPad2 -> '2'
                    Key.Three, Key.NumPad3 -> '3'; Key.Four, Key.NumPad4 -> '4'; Key.Five, Key.NumPad5 -> '5'
                    Key.Six, Key.NumPad6 -> '6'; Key.Seven, Key.NumPad7 -> '7'; Key.Eight, Key.NumPad8 -> '8'
                    Key.Nine, Key.NumPad9 -> '9'; else -> null
                }
                when {
                    digit != null && app.screen !is Screen.Search -> { app.digit(digit, t); true }
                    e.key == Key.ChannelUp -> { app.channelUp(t); true }
                    e.key == Key.ChannelDown -> { app.channelDown(t); true }
                    e.key == Key.LastChannel -> { app.lastChannel(t); true }
                    e.key == Key.Guide -> { app.screen = Screen.Guide; true }
                    e.key == Key.Search -> { app.screen = Screen.Search; true }
                    app.screen == Screen.Player -> playerKeys(app, e.key, t)
                    e.key == Key.Back && app.screen != Screen.Guide -> { app.screen = Screen.Guide; true }
                    e.key == Key.Back && app.screen == Screen.Guide && app.playing != null && !app.sample -> { app.screen = Screen.Player; true }
                    else -> false
                }
            },
    ) {
        when (val s = app.screen) {
            Screen.Player -> PlayerLayer(app)
            is Screen.Details -> {
                PlayerLayer(app)
                Box(Modifier.fillMaxSize().padding(48.dp, 27.dp), contentAlignment = Alignment.CenterStart) {
                    val details = s.details
                    ProgrammeDetailsPanel(details, app.displayZone, onAction = { action ->
                        val t = SystemClock.uptimeMillis()
                        when (action) {
                            DetailAction.Watch -> { app.tune(details.channel, t); app.screen = Screen.Player }
                            DetailAction.AddToFavorites, DetailAction.RemoveFromFavorites -> {
                                if (!app.sample) app.toggleFavorite(details.channel.id, action == DetailAction.RemoveFromFavorites)
                                app.screen = Screen.Details(Browse.details(details.channel, details.airing, app.clock, action == DetailAction.AddToFavorites))
                            }
                            else -> Unit // catch-up, reminders and recording are wired with the source in M3/M4
                        }
                    })
                }
            }
            else -> Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 27.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Header(app)
                when (s) {
                    Screen.Search -> SearchScreen(
                        channels = app.channels, schedules = app.schedules, now = app.clock, zone = app.displayZone,
                        onChannel = { c -> app.tune(c, SystemClock.uptimeMillis()); if (!app.sample) app.screen = Screen.Player },
                        onProgramme = { a -> app.channel(a.channelId)?.let { c -> app.screen = Screen.Details(Browse.details(c, a, app.clock, c.id in app.favorites)) } },
                    )
                    Screen.NowNext -> {
                        FilterChips(Browse.filters(app.channels), app.filter, onSelect = { app.filter = it })
                        NowNextList(
                            rows = app.visibleChannels.map { Browse.nowNext(it, app.schedules[it.id].orEmpty(), app.clock) },
                            zone = app.displayZone,
                            onSelect = { row -> app.tune(row.channel, SystemClock.uptimeMillis()); if (!app.sample) app.screen = Screen.Player },
                        )
                    }
                    else -> {
                        FilterChips(Browse.filters(app.channels), app.filter, onSelect = { app.filter = it })
                        GuideScreen(
                            channels = app.visibleChannels,
                            schedules = app.schedules,
                            now = app.clock,
                            zone = app.displayZone,
                            playing = app.playing,
                            onSelect = { channelId, cell ->
                                val channel = app.channel(channelId) ?: return@GuideScreen
                                val airing = (cell as? GuideCell.Programme)?.airing
                                if (airing == null || airing.covers(app.clock)) {
                                    app.tune(channel, SystemClock.uptimeMillis())
                                    if (!app.sample) app.screen = Screen.Player
                                } else {
                                    app.screen = Screen.Details(Browse.details(channel, airing, app.clock, channel.id in app.favorites))
                                }
                            },
                        )
                    }
                }
            }
        }
        NumberEntryBadge(app.typedDigits, Modifier.align(Alignment.TopEnd).padding(48.dp, 27.dp))
        val failed = app.tune as? TuneState.Failed
        if (failed != null) {
            Box(Modifier.align(Alignment.BottomEnd).padding(48.dp, 27.dp)) {
                TuneFailedPanel(app.channel(failed.channelId)?.name ?: "this channel", failed.stillPlaying?.let { app.channel(it)?.name })
            }
            LaunchedEffect(failed) { delay(6_000); if (app.tune == failed) app.tune = TuneState.Idle }
        }
    }
    LaunchedEffect(Unit) { runCatching { rootFocus.requestFocus() } }
}

private fun playerKeys(app: AppState, key: Key, t: Long): Boolean = when (key) {
    Key.DirectionUp -> { app.channelUp(t); true }
    Key.DirectionDown -> { app.channelDown(t); true }
    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
        if (app.numberEntry.digits.isNotEmpty()) app.tickNumberEntry(Long.MAX_VALUE) else app.showBanner(t)
        true
    }
    Key.Back -> { app.screen = Screen.Guide; true }
    Key.Info -> { app.showBanner(t); true }
    else -> false
}

@Composable
private fun Header(app: AppState) {
    val playingName = app.channel(app.playing)?.let { "${it.displayNumber.orEmpty()} ${it.name}".trim() }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("LordOfTheEPGs", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        TabButton("TV Guide", app.screen == Screen.Guide) { app.screen = Screen.Guide }
        TabButton("Now & Next", app.screen == Screen.NowNext) { app.screen = Screen.NowNext }
        TabButton("Search", app.screen == Screen.Search) { app.screen = Screen.Search }
        Text(
            listOfNotNull(playingName?.let { "Live: $it" }, TimeLabels.clock(app.clock, app.displayZone)).joinToString(" · "),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (app.sample) {
        Text("Sample lineup. Add a playlist in Settings to see your own channels.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TabButton(label: String, selected: Boolean, onClick: () -> Unit) {
    if (selected) Button(onClick = onClick) { Text(label) } else OutlinedButton(onClick = onClick) { Text(label) }
}

@Composable
private fun PlayerLayer(app: AppState) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (!app.sample) app.exoPlayer?.let { VideoSurface(it) }
        val t = SystemClock.uptimeMillis()
        val channel = app.channel(app.playing)
        if (channel != null && t < app.bannerUntil) {
            val row = Browse.nowNext(channel, app.schedules[channel.id].orEmpty(), app.clock)
            ChannelBanner(
                BannerInfo(
                    number = channel.displayNumber,
                    name = channel.name,
                    nowTitle = row.now?.title,
                    nowTimes = row.now?.let { "${TimeLabels.clock(it.start, app.displayZone)} – ${TimeLabels.clock(it.end, app.displayZone)}" },
                    progress = row.progress,
                    nextTitle = row.next?.title,
                    nextTime = row.next?.let { TimeLabels.clock(it.start, app.displayZone) },
                    catchup = channel.catchup != null,
                ),
                Modifier.align(Alignment.BottomCenter).padding(48.dp, 27.dp),
            )
        }
    }
}
