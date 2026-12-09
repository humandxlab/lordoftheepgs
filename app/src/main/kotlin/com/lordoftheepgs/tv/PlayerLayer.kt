package com.lordoftheepgs.tv

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import com.lordoftheepgs.core.model.AppSettings
import com.lordoftheepgs.core.model.Browse
import com.lordoftheepgs.core.model.TimeLabels
import com.lordoftheepgs.feature.guide.NowNextList
import com.lordoftheepgs.feature.player.BannerInfo
import com.lordoftheepgs.feature.player.ChannelBanner
import com.lordoftheepgs.feature.player.MultiviewScreen
import com.lordoftheepgs.feature.player.MultiviewTile
import com.lordoftheepgs.feature.player.TrackPicker
import com.lordoftheepgs.feature.player.TransportOverlay
import com.lordoftheepgs.feature.player.VideoSurface

@Composable
fun PlayerLayer(app: AppState, actions: ActivityActions, chrome: Boolean = true) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (!app.sample || app.vodNowPlaying != null) app.exoPlayer?.let { VideoSurface(it, resizeMode = app.settings.resizeMode) }
        if (!chrome) return@Box
        // Holds focus while nothing else on the player screen can, so remote keys keep arriving.
        val holder = remember { androidx.compose.ui.focus.FocusRequester() }
        Box(Modifier.focusRequester(holder).focusable())
        androidx.compose.runtime.LaunchedEffect(app.menuOpen, app.miniGuide, app.catchupPlaying) {
            if (!app.menuOpen && !app.miniGuide && !app.catchupPlaying) runCatching { holder.requestFocus() }
        }
        val t = SystemClock.uptimeMillis()
        val player = app.exoPlayer
        if (app.catchupPlaying && player != null) {
            app.now // re-read every tick so position updates
            TransportOverlay(
                positionMs = player.currentPosition,
                durationMs = player.duration.coerceAtLeast(0),
                isLive = false,
                onSeek = { player.seekTo(it) },
                modifier = Modifier.align(Alignment.BottomCenter).padding(48.dp, 27.dp),
                title = app.vodNowPlaying?.second ?: app.channel(app.playing)?.name,
                paused = !player.isPlaying,
                onTogglePause = { if (player.isPlaying) player.pause() else player.play() },
            )
        } else {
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
                    streamInfo = app.stats()?.let { st -> listOfNotNull(st.videoFormat, st.audio).joinToString(" · ").ifEmpty { null } },
                )
            }
        }
        if (app.settings.showStatsOverlay) app.stats()?.let { st ->
            app.now
            com.lordoftheepgs.feature.player.StatsOverlay(st, Modifier.align(Alignment.TopEnd).padding(48.dp, 27.dp))
        }
        if (app.miniGuide) {
            com.lordoftheepgs.feature.player.MiniGuide(
                rows = app.visibleChannels.map { Browse.nowNext(it, app.schedules[it.id].orEmpty(), app.clock) },
                zone = app.displayZone,
                playing = app.playing,
                onSelect = { row -> app.miniGuide = false; app.guarded(row.channel) { app.tune(row.channel, SystemClock.uptimeMillis()) } },
                onDismiss = { app.miniGuide = false },
                modifier = Modifier.align(Alignment.CenterStart),
            )
        }
        if (app.menuOpen) PlayerMenu(app, actions, Modifier.align(Alignment.CenterEnd).padding(48.dp, 27.dp))
    }
}

@Composable
private fun PlayerMenu(app: AppState, actions: ActivityActions, modifier: Modifier) {
    var tracks by remember { mutableStateOf(false) }
    Column(
        modifier.width(380.dp).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (tracks) {
            app.exoPlayer?.let { TrackPicker(it) }
            OutlinedButton(onClick = { tracks = false }) { Text("Back") }
            return@Column
        }
        Text("Options", style = MaterialTheme.typography.titleLarge)
        OutlinedButton(onClick = { tracks = true }) { Text("Audio and subtitles") }
        val choices = listOf(0) + AppSettings.SLEEP_CHOICES
        OutlinedButton(onClick = {
            val current = app.sleepTimer?.let { (it.remaining(System.currentTimeMillis()) / 60_000).toInt() } ?: 0
            val next = choices.firstOrNull { it > current } ?: 0
            app.startSleepTimer(next)
        }) { Text(app.sleepTimer?.let { "Sleep timer: ${it.remaining(System.currentTimeMillis()) / 60_000} min" } ?: "Sleep timer: off") }
        if (!app.catchupPlaying && app.canPauseLive()) OutlinedButton(onClick = { app.togglePauseLive(); app.menuOpen = false }) { Text("Pause live") }
        OutlinedButton(onClick = { app.menuOpen = false; openMultiview(app) }) { Text("Multiview") }
        OutlinedButton(onClick = { app.menuOpen = false; actions.enterPip() }) { Text("Picture-in-picture") }
        OutlinedButton(onClick = { app.menuOpen = false; actions.openExternal() }) { Text("Open in external player") }
        app.channel(app.playing)?.let { c ->
            val fav = c.id in app.favorites
            OutlinedButton(onClick = { app.toggleFavorite(c.id, fav) }) { Text(if (fav) "Remove from Favorites" else "Add to Favorites") }
        }
    }
}

@Composable
fun MultiviewLayer(app: AppState) {
    val mv = app.multiview ?: return
    val tiles = mv.entries.map { e ->
        val c = app.channel(e.channelId)
        MultiviewTile(c?.name ?: "Channel", c?.let { Browse.nowNext(it, app.schedules[it.id].orEmpty(), app.clock).now?.title })
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        MultiviewScreen(
            controller = mv,
            tiles = tiles,
            onPickChannel = { app.pickTile = it },
            onExit = { mv.release(); app.exoPlayer?.play(); app.back() },
            onFullscreen = { index ->
                val c = mv.entries.getOrNull(index)?.channelId?.let(app::channel)
                mv.release()
                if (c != null) app.tune(c, SystemClock.uptimeMillis())
                app.screen = Screen.Player
            },
        )
        val index = app.pickTile
        if (index != null) {
            Column(Modifier.align(Alignment.CenterEnd).width(520.dp).background(MaterialTheme.colorScheme.surface).padding(16.dp)) {
                Text("Pick a channel", style = MaterialTheme.typography.titleLarge)
                NowNextList(
                    rows = app.visibleChannels.map { Browse.nowNext(it, app.schedules[it.id].orEmpty(), app.clock) },
                    zone = app.displayZone,
                    onSelect = { row ->
                        val url = app.snapshot?.streamUrls?.get(row.channel.id)
                        if (url != null) {
                            if (index < mv.entries.size) mv.replace(index, row.channel.id, url) else if (!mv.add(row.channel.id, url)) app.say("Multiview shows up to 4 channels")
                        }
                        app.pickTile = null
                    },
                )
            }
        }
    }
}
