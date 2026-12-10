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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.GlassPanel
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.model.AppSettings
import com.lordoftheepgs.core.model.Browse
import com.lordoftheepgs.core.model.TimeLabels
import com.lordoftheepgs.feature.guide.NowNextList
import com.lordoftheepgs.feature.player.BannerInfo
import com.lordoftheepgs.feature.player.ChannelBanner
import com.lordoftheepgs.feature.player.LotRow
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
                modifier = Modifier.align(Alignment.BottomCenter),
                title = app.vodNowPlaying?.second ?: app.channel(app.playing)?.name,
                paused = !player.isPlaying,
                onTogglePause = { if (player.isPlaying) player.pause() else player.play() },
            )
        } else {
            val channel = app.channel(app.playing)
            if (channel != null && t < app.bannerUntil && !app.miniGuide && !app.menuOpen) PlayerTopBanner(app, channel)
        }
        com.lordoftheepgs.feature.player.CaptionsToast(app.captionsEvent, Modifier.align(Alignment.TopCenter).padding(top = 48.dp))
        // Mute icon while the TV's sound is off (checked as the clock ticks).
        val ctx = androidx.compose.ui.platform.LocalContext.current
        app.now
        val muted = remember(ctx) { ctx.getSystemService(android.media.AudioManager::class.java) }
            ?.let { am -> runCatching { am.isStreamMute(android.media.AudioManager.STREAM_MUSIC) || am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) == 0 }.getOrDefault(false) } == true
        if (muted) MutedBadge(Modifier.align(Alignment.TopEnd).padding(top = if (t < app.bannerUntil) 110.dp else 27.dp, end = 48.dp))
        if (app.settings.showStatsOverlay) app.stats()?.let { st ->
            app.now
            com.lordoftheepgs.feature.player.StatsOverlay(st, Modifier.align(Alignment.TopEnd).padding(48.dp, 27.dp))
        }
        if (app.miniGuide) ChannelListOverlay(app, Modifier.align(Alignment.CenterStart))
        if (app.menuOpen) {
            if (app.trackPicker) PlayerMenu(app, actions, Modifier.align(Alignment.CenterEnd).padding(48.dp, 27.dp))
            else PlayerMenuBar(playerBarItems(app, actions), onClose = { app.menuOpen = false }, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun PlayerMenu(app: AppState, actions: ActivityActions, modifier: Modifier) {
    var tracks by remember { mutableStateOf(true) }
    val first = remember { FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(tracks) { runCatching { first.requestFocus() } }
    GlassPanel(
        modifier
            .width(400.dp)
            .fillMaxHeight()
            .onPreviewKeyEvent { e ->
                if (e.key == Key.Back || e.key == Key.Escape) {
                    if (e.type == KeyEventType.KeyUp) app.trackPicker = false
                    true
                } else false
            },
        padding = LotSpace.l,
    ) {
        if (tracks) {
            Text("Audio and subtitles", style = LotType.Headline, color = LotSurface.TextPrimary, modifier = Modifier.padding(horizontal = LotSpace.s))
            LotRow(onClick = { app.trackPicker = false }, modifier = Modifier.focusRequester(first)) { Text("Back", style = LotType.BodyStrong) }
            app.exoPlayer?.let { TrackPicker(it) }
            return@GlassPanel
        }
        Text("Options", style = LotType.Headline, color = LotSurface.TextPrimary, modifier = Modifier.padding(horizontal = LotSpace.s))
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(LotSpace.s)) {
            LotRow(onClick = { tracks = true }, modifier = Modifier.focusRequester(first)) { Text("Audio and subtitles", style = LotType.BodyStrong) }
            val choices = listOf(0) + AppSettings.SLEEP_CHOICES
            LotRow(onClick = {
                val current = app.sleepTimer?.let { (it.remaining(System.currentTimeMillis()) / 60_000).toInt() } ?: 0
                val next = choices.firstOrNull { it > current } ?: 0
                app.startSleepTimer(next)
            }) { Text(app.sleepTimer?.let { "Sleep timer: ${it.remaining(System.currentTimeMillis()) / 60_000} min" } ?: "Sleep timer: Off", style = LotType.BodyStrong) }
            if (!app.catchupPlaying && app.canPauseLive()) LotRow(onClick = { app.togglePauseLive(); app.menuOpen = false }) { Text("Pause live", style = LotType.BodyStrong) }
            LotRow(onClick = { app.toggleCaptions() }) { Text(if (app.settings.captionsOn) "Captions: On" else "Captions: Off", style = LotType.BodyStrong) }
            LotRow(onClick = { app.menuOpen = false; openMultiview(app) }) { Text("Multiview", style = LotType.BodyStrong) }
            LotRow(onClick = { app.menuOpen = false; actions.enterPip() }) { Text("Picture-in-picture", style = LotType.BodyStrong) }
            LotRow(onClick = { app.menuOpen = false; actions.openExternal() }) { Text("Open in external player", style = LotType.BodyStrong) }
            app.channel(app.playing)?.let { c ->
                val fav = c.id in app.favorites
                LotRow(onClick = { app.toggleFavorite(c.id, fav) }) { Text(if (fav) "Remove from Favorites" else "Add to Favorites", style = LotType.BodyStrong) }
            }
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
            GlassPanel(Modifier.align(Alignment.CenterEnd).padding(LotSpace.Safe).width(520.dp).fillMaxHeight(), padding = LotSpace.l) {
                Text("Pick a channel", style = LotType.Headline, color = LotSurface.TextPrimary)
                NowNextList(
                    rows = run {
                        val vis = app.visibleChannels; val sch = app.schedules; val at = app.clock
                        remember(vis, sch, at) { vis.map { Browse.nowNext(it, sch[it.id].orEmpty(), at) } }
                    },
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

/** The bottom menu bar's items, in TiviMate's order (DS's photos 1547-1550), with our names. */
private fun playerBarItems(app: AppState, actions: ActivityActions): List<BarItem> = buildList {
    fun close(then: () -> Unit) = { app.menuOpen = false; then() }
    add(BarItem("\u2315", "Search", close { app.go(Screen.Search) }))
    add(BarItem("\u2630", "Channels list", close { app.miniGuide = true }))
    add(BarItem("\u25A6", "TV Guide", close { app.home() }))
    add(BarItem("\u25B6", "Movies", close { app.openVod(com.lordoftheepgs.feature.vod.VodTab.Movies) }))
    add(BarItem("\u25A3", "Shows", close { app.openVod(com.lordoftheepgs.feature.vod.VodTab.Series) }))
    add(BarItem("\u25C9", "Recordings", close { app.go(Screen.Recordings) }))
    add(BarItem("\u229E", "Multiview", close { openMultiview(app) }))
    add(BarItem("\u29C9", "Picture in picture", close { actions.enterPip() }))
    add(BarItem("\u266B", "Audio and subtitles") { app.trackPicker = true })
    // Aspect ratio: each press moves to the next mode, and the label says which one is on.
    val mode = app.settings.resizeMode
    add(BarItem("\u25AD", when (mode) {
        com.lordoftheepgs.core.model.ResizeMode.Fit -> "Aspect: Fit"
        com.lordoftheepgs.core.model.ResizeMode.Fill -> "Aspect: Fill"
        com.lordoftheepgs.core.model.ResizeMode.Zoom -> "Aspect: Zoom"
        com.lordoftheepgs.core.model.ResizeMode.Stretch16x9 -> "Aspect: 16:9"
        com.lordoftheepgs.core.model.ResizeMode.Stretch4x3 -> "Aspect: 4:3"
    }) {
        val all = com.lordoftheepgs.core.model.ResizeMode.entries
        app.updateSettings(app.settings.copy(resizeMode = all[(mode.ordinal + 1) % all.size]))
    })
    add(BarItem("CC", if (app.settings.captionsOn) "Captions on" else "Captions off") { app.toggleCaptions() })
    val choices = listOf(0) + AppSettings.SLEEP_CHOICES
    val sleepLeft = app.sleepTimer?.let { (it.remaining(System.currentTimeMillis()) / 60_000).toInt() }
    add(BarItem("\u23F2", sleepLeft?.let { "Sleep: $it min" } ?: "Sleep timer off") {
        val next = choices.firstOrNull { it > (sleepLeft ?: 0) } ?: 0
        app.startSleepTimer(next)
    })
    if (!app.catchupPlaying && app.canPauseLive()) add(BarItem("\u23F8", "Pause live", close { app.togglePauseLive() }))
    app.channel(app.playing)?.let { c ->
        val fav = c.id in app.favorites
        add(BarItem(if (fav) "\u2605" else "\u2606", if (fav) "Remove from Favorites" else "Add to Favorites") { app.toggleFavorite(c.id, fav) })
        if (!app.sample) add(BarItem("\u2699", "Channel options", close { app.channelMenu = c.id; app.home() }))
    }
    add(BarItem("\u2197", "External player", close { actions.openExternal() }))
    add(BarItem("\u2699", "Settings", close { app.go(Screen.Settings) }))
    add(BarItem("\u00D7", "Exit", close { app.askExit() }))
}
