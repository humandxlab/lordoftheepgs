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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import com.lordoftheepgs.core.data.SourceDraft
import com.lordoftheepgs.core.ingest.ChangeReport
import com.lordoftheepgs.core.ingest.SourceSetup
import com.lordoftheepgs.core.ingest.VodBrowser
import com.lordoftheepgs.core.model.Browse
import com.lordoftheepgs.core.model.DetailAction
import com.lordoftheepgs.core.model.RemoteAction
import com.lordoftheepgs.core.model.TimeLabels
import com.lordoftheepgs.core.pairing.LanAddress
import com.lordoftheepgs.core.pairing.PairingServer
import com.lordoftheepgs.core.pairing.PairingSource
import com.lordoftheepgs.core.pairing.QrEncoder
import com.lordoftheepgs.feature.dvr.RecordDialog
import com.lordoftheepgs.feature.dvr.RecordingsScreen
import com.lordoftheepgs.feature.dvr.RemindersScreen
import com.lordoftheepgs.feature.dvr.DvrActions
import com.lordoftheepgs.feature.guide.FilterChips
import com.lordoftheepgs.feature.guide.GuideCell
import com.lordoftheepgs.feature.guide.GuideScreen
import com.lordoftheepgs.feature.guide.NowNextList
import com.lordoftheepgs.feature.guide.ProgrammeDetailsPanel
import com.lordoftheepgs.feature.guide.SearchScreen
import com.lordoftheepgs.feature.onboarding.AddPlaylistScreen
import com.lordoftheepgs.feature.onboarding.FirstRunScreen
import com.lordoftheepgs.feature.onboarding.PhoneSetupScreen
import com.lordoftheepgs.feature.player.NumberEntryBadge
import com.lordoftheepgs.feature.player.SleepTimerBadge
import com.lordoftheepgs.feature.player.SleepWarning
import com.lordoftheepgs.feature.player.TuneFailedPanel
import com.lordoftheepgs.feature.player.TuneState
import com.lordoftheepgs.feature.settings.PinPad
import com.lordoftheepgs.feature.settings.PlaylistRow
import com.lordoftheepgs.feature.settings.RulesScreen
import com.lordoftheepgs.feature.settings.SettingsScreen
import com.lordoftheepgs.feature.vod.MovieDetailsScreen
import com.lordoftheepgs.feature.vod.SeriesDetailsScreen
import com.lordoftheepgs.feature.vod.VodHomeScreen
import com.lordoftheepgs.feature.wizard.EpgWizardScreen
import com.lordoftheepgs.feature.wizard.WizardUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun LotEpgApp(app: AppState, actions: ActivityActions) {
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        val start = Instant.now()
        app.store.observe(start.minus(Duration.ofDays(7)), start.plus(Duration.ofDays(2))).collect { app.onSnapshot(it) }
    }
    LaunchedEffect(Unit) { app.graph.sourceRepository.observeSources().collect { app.onPlaylists(it) } }
    LaunchedEffect(Unit) {
        var n = 0
        while (true) {
            app.now = Instant.now()
            app.tickNumberEntry(SystemClock.uptimeMillis())
            app.tickSleep(System.currentTimeMillis())
            if (++n % 20 == 0) app.saveVodProgress()
            delay(500)
        }
    }
    LaunchedEffect(app.toast) { if (app.toast != null) { delay(3_500); app.toast = null } }

    val rootFocus = remember { FocusRequester() }
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val longOk = (e.key == Key.DirectionCenter || e.key == Key.Enter) && e.nativeKeyEvent.repeatCount > 0
                if (longOk) {
                    if (e.nativeKeyEvent.repeatCount == 1 && app.settings.longPressOkAction != RemoteAction.None) {
                        runAction(app, actions, app.settings.longPressOkAction, SystemClock.uptimeMillis())
                    }
                    return@onPreviewKeyEvent app.settings.longPressOkAction != RemoteAction.None
                }
                handleKey(app, actions, e.key, SystemClock.uptimeMillis())
            },
    ) {
        when (val s = app.screen) {
            Screen.FirstRun -> FirstRunScreen(onAddPlaylist = { app.go(Screen.AddPlaylist) }, onSample = { app.lookAround() })
            Screen.AddPlaylist -> AddPlaylistScreen(
                onSubmit = { app.addPlaylist(it) },
                onPhoneSetup = { app.go(Screen.PhoneSetup) },
                onCancel = { app.back() },
                error = app.addError,
                fileRoots = actions.storageRoots(),
            )
            Screen.PhoneSetup -> PhoneSetup(app)
            Screen.Player -> PlayerLayer(app, actions)
            Screen.Multiview -> MultiviewLayer(app)
            Screen.Channels -> com.lordoftheepgs.feature.channels.ChannelsHost(app.graph, onBack = { app.back() })
            is Screen.EditPlaylist -> com.lordoftheepgs.feature.channels.PlaylistEditHost(app.graph, s.sourceId, onDone = { app.back() })
            Screen.ExitConfirm -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    com.lordoftheepgs.feature.player.ExitConfirm(onExit = { actions.exit() }, onStay = { app.back() })
                }
            }
            is Screen.Pin -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                PinPad(onDone = { pin ->
                    if (app.checkPin(pin)) { app.back(); s.then() } else app.say("Wrong PIN")
                }, title = "Enter your parental PIN")
            }
            is Screen.Details -> {
                if (app.playing != null && !app.sample) PlayerLayer(app, actions, chrome = false)
                Box(Modifier.fillMaxSize().padding(48.dp, 27.dp), contentAlignment = Alignment.CenterStart) {
                    val details = s.details
                    ProgrammeDetailsPanel(details, app.displayZone, onAction = { action ->
                        val t = SystemClock.uptimeMillis()
                        when (action) {
                            DetailAction.Watch -> app.watch(details.channel, t)
                            DetailAction.StartOver, DetailAction.PlayFromStart -> app.playCatchup(details, fromStart = true)
                            DetailAction.AddToFavorites, DetailAction.RemoveFromFavorites -> {
                                app.toggleFavorite(details.channel.id, action == DetailAction.RemoveFromFavorites)
                                app.screen = Screen.Details(Browse.details(details.channel, details.airing, app.clock, action == DetailAction.AddToFavorites))
                            }
                            DetailAction.Remind -> if (app.sample) app.say("Reminders work once you add a playlist") else app.remind(details)
                            DetailAction.Record -> if (app.sample) app.say("Recording works once you add a playlist") else app.go(Screen.Record(details))
                        }
                    })
                }
            }
            is Screen.Record -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                RecordDialog(
                    airing = s.details.airing,
                    channel = s.details.channel,
                    onRecordOnce = { app.recordOnce(s.details.airing); app.back() },
                    onRecordSeries = { app.recordSeries(s.details.airing); app.back() },
                    onCancel = { app.back() },
                )
            }
            else -> Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 27.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Header(app)
                Body(app, s, actions, onFinishWizard = { report -> scope.launch { finishWizard(app) } })
            }
        }
        NumberEntryBadge(app.typedDigits, Modifier.align(Alignment.TopEnd).padding(48.dp, 27.dp))
        val timer = app.sleepTimer
        if (timer != null) {
            val nowMs = app.now.toEpochMilli()
            if (timer.warning(nowMs)) {
                Box(Modifier.align(Alignment.Center)) { SleepWarning(onStillWatching = { app.extendSleep() }) }
            } else if (app.screen == Screen.Player) {
                SleepTimerBadge(timer.remaining(nowMs), Modifier.align(Alignment.TopStart).padding(48.dp, 27.dp))
            }
        }
        val failed = app.tune as? TuneState.Failed
        if (failed != null) {
            Box(Modifier.align(Alignment.BottomEnd).padding(48.dp, 27.dp)) {
                if (app.sample) TuneFailedPanel(app.channel(failed.channelId)?.name ?: "this channel", failed.stillPlaying?.let { app.channel(it)?.name })
                else com.lordoftheepgs.feature.player.TuneFailedActions(
                    channelName = app.channel(failed.channelId)?.name ?: "this channel",
                    onRetry = { app.retry() },
                    onNextChannel = { app.tune = TuneState.Idle; app.channelUp(SystemClock.uptimeMillis()) },
                    onBack = { app.tune = TuneState.Idle },
                )
            }
            LaunchedEffect(failed) { delay(if (app.sample) 6_000 else 20_000); if (app.tune == failed) app.tune = TuneState.Idle }
        }
        val status = app.busy ?: app.toast
        if (status != null) {
            Text(
                status,
                Modifier.align(Alignment.BottomCenter).padding(bottom = 36.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                    .padding(horizontal = 22.dp, vertical = 12.dp),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
    LaunchedEffect(app.screen) { runCatching { if (app.screen == Screen.Player) rootFocus.requestFocus() } }
    LaunchedEffect(Unit) { runCatching { rootFocus.requestFocus() } }
}

private suspend fun finishWizard(app: AppState) {
    app.busy = "Saving your changes and updating the TV Guide…"
    val r = runCatching { app.graph.wizardController.finish() }.getOrNull()
    app.busy = null
    app.say(r?.let { "${it.rulesAdded} rule(s) and ${it.overridesSet} match(es) saved" } ?: "Couldn't save the changes")
    app.home()
}

/** Global and per-screen remote keys. Returns true when the key was used. */
private fun handleKey(app: AppState, actions: ActivityActions, key: Key, t: Long): Boolean {
    val digit = when (key) {
        Key.Zero, Key.NumPad0 -> '0'; Key.One, Key.NumPad1 -> '1'; Key.Two, Key.NumPad2 -> '2'
        Key.Three, Key.NumPad3 -> '3'; Key.Four, Key.NumPad4 -> '4'; Key.Five, Key.NumPad5 -> '5'
        Key.Six, Key.NumPad6 -> '6'; Key.Seven, Key.NumPad7 -> '7'; Key.Eight, Key.NumPad8 -> '8'
        Key.Nine, Key.NumPad9 -> '9'; else -> null
    }
    val typing = app.screen is Screen.Search || app.screen is Screen.AddPlaylist || app.screen is Screen.Pin || app.screen is Screen.Settings
    val mapped = mappedAction(app, key)
    return when {
        digit != null && !typing -> { app.digit(digit, t); true }
        mapped != null -> { runAction(app, actions, mapped, t); true }
        key == Key.ChannelUp -> { app.channelUp(t); true }
        key == Key.ChannelDown -> { app.channelDown(t); true }
        key == Key.LastChannel -> { app.lastChannel(t); true }
        key == Key.Guide -> { app.home(); true }
        key == Key.Search && !typing -> { app.go(Screen.Search); true }
        key == Key.Window -> { actions.enterPip(); true }
        key == Key.MediaRecord -> { recordCurrent(app); true }
        app.screen == Screen.Player -> playerKeys(app, key, t)
        app.screen == Screen.Multiview && key == Key.Back -> {
            if (app.pickTile != null) app.pickTile = null else { app.multiview?.release(); app.exoPlayer?.play(); app.back() }
            true
        }
        key == Key.Back -> {
            if (app.screen == Screen.Guide && app.playing != null && !app.sample) { app.go(Screen.Player); true }
            else if (app.back()) true
            else if (app.settings.confirmOnExit) { app.go(Screen.ExitConfirm); true }
            else false
        }
        else -> false
    }
}

private val defaultMapping = mapOf(
    "Red" to RemoteAction.Record, "Green" to RemoteAction.Favorites,
    "Yellow" to RemoteAction.Multiview, "Blue" to RemoteAction.Search,
)

private fun mappedAction(app: AppState, key: Key): RemoteAction? {
    val name = when (key) {
        Key.ProgramRed -> "Red"; Key.ProgramGreen -> "Green"; Key.ProgramYellow -> "Yellow"; Key.ProgramBlue -> "Blue"
        else -> return null
    }
    return (app.settings.remoteMapping[name] ?: defaultMapping[name])?.takeIf { it != RemoteAction.None }
}

private fun runAction(app: AppState, actions: ActivityActions, a: RemoteAction, t: Long) {
    when (a) {
        RemoteAction.ChannelUp -> app.channelUp(t)
        RemoteAction.ChannelDown -> app.channelDown(t)
        RemoteAction.Guide -> app.home()
        RemoteAction.LastChannel -> app.lastChannel(t)
        RemoteAction.Favorites -> { app.filter = com.lordoftheepgs.core.model.ChannelFilter.Favorites; app.home() }
        RemoteAction.Search -> app.go(Screen.Search)
        RemoteAction.Record -> recordCurrent(app)
        RemoteAction.Multiview -> openMultiview(app)
        RemoteAction.None -> Unit
    }
}

private fun recordCurrent(app: AppState) {
    val c = app.channel(app.playing) ?: return
    val now = Browse.nowNext(c, app.schedules[c.id].orEmpty(), app.clock).now ?: return app.say("Nothing in the TV Guide to record")
    app.go(Screen.Record(Browse.details(c, now, app.clock, c.id in app.favorites)))
}

internal fun openMultiview(app: AppState) {
    if (app.sample) return app.say("Multiview works once you add a playlist")
    val mv = app.multiview ?: return
    if (app.screen == Screen.Multiview) {
        if (mv.entries.size < mv.maxTiles) app.pickTile = mv.entries.size else app.say("Multiview shows up to 4 channels")
        return
    }
    val playing = app.channel(app.playing)
    if (mv.entries.isEmpty() && playing != null) {
        app.snapshot?.streamUrls?.get(playing.id)?.let { mv.add(playing.id, it) }
        app.exoPlayer?.pause()
    }
    app.go(Screen.Multiview)
    if (mv.entries.size < 2) app.pickTile = mv.entries.size
}

private fun playerKeys(app: AppState, key: Key, t: Long): Boolean = if (app.miniGuide) when (key) {
    Key.Back, Key.DirectionRight -> { app.miniGuide = false; true }
    else -> false
} else when (key) {
    Key.DirectionLeft -> { if (!app.catchupPlaying) app.miniGuide = true; !app.catchupPlaying }
    Key.DirectionUp -> { if (!app.catchupPlaying) app.channelUp(t); !app.catchupPlaying }
    Key.DirectionDown -> { if (!app.catchupPlaying) app.channelDown(t); !app.catchupPlaying }
    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
        if (app.numberEntry.digits.isNotEmpty()) app.commitNumber(t) else if (!app.catchupPlaying) app.showBanner(t)
        !app.catchupPlaying || app.numberEntry.digits.isNotEmpty()
    }
    Key.MediaPlayPause, Key.MediaPause, Key.MediaPlay -> { if (app.catchupPlaying) false else { app.togglePauseLive(); true } }
    Key.Menu -> { app.menuOpen = !app.menuOpen; true }
    Key.Back -> {
        if (app.menuOpen) app.menuOpen = false else { app.leavePlayer(); app.back() }
        true
    }
    Key.Info -> { app.showBanner(t); true }
    else -> false
}

@Composable
private fun Header(app: AppState) {
    val playingName = app.channel(app.playing)?.let { "${it.displayNumber.orEmpty()} ${it.name}".trim() }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("LordOfTheEPGs", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        TabButton("TV Guide", app.screen == Screen.Guide) { app.home() }
        TabButton("Now & Next", app.screen == Screen.NowNext) { app.go(Screen.NowNext) }
        TabButton("Movies & Series", app.screen == Screen.Vod) { app.openVod() }
        TabButton("Recordings", app.screen == Screen.Recordings) { app.go(Screen.Recordings) }
        TabButton("Search", app.screen == Screen.Search) { app.go(Screen.Search) }
        TabButton("Settings", app.screen == Screen.Settings) { app.go(Screen.Settings) }
        Text(
            listOfNotNull(playingName?.let { "Live: $it" }, TimeLabels.clock(app.clock, app.displayZone)).joinToString(" · "),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (app.sample && app.screen in listOf(Screen.Guide, Screen.NowNext, Screen.Search)) {
        Text("Sample channels. Add a playlist in Settings to see your own.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Body(app: AppState, s: Screen, actions: ActivityActions, onFinishWizard: (ChangeReport?) -> Unit) {
    when (s) {
        Screen.Search -> SearchScreen(
            channels = app.visibleChannels, schedules = app.schedules, now = app.clock, zone = app.displayZone,
            history = app.graph.searchHistory.recent(),
            onQuery = { q -> if (q.isNotBlank()) app.graph.searchHistory.add(q) },
            onChannel = { c -> app.watch(c, SystemClock.uptimeMillis()) },
            onProgramme = { a -> app.channel(a.channelId)?.let { c -> app.go(Screen.Details(Browse.details(c, a, app.clock, c.id in app.favorites))) } },
        )
        Screen.NowNext -> {
            FilterChips(Browse.filters(app.channels), app.filter, onSelect = { app.filter = it })
            NowNextList(
                rows = app.visibleChannels.map { Browse.nowNext(it, app.schedules[it.id].orEmpty(), app.clock) },
                zone = app.displayZone,
                onSelect = { row -> app.watch(row.channel, SystemClock.uptimeMillis()) },
            )
        }
        Screen.Settings -> SettingsBody(app, actions)
        Screen.Rules -> RulesBody(app)
        Screen.Wizard -> WizardBody(app, onFinishWizard)
        Screen.Vod -> VodBody(app)
        is Screen.Movie -> MovieBody(app, s)
        is Screen.SeriesDetails -> SeriesBody(app, s)
        Screen.Recordings -> RecordingsBody(app, actions)
        Screen.Reminders -> {
            val reminders by app.graph.dvrRepository.observeReminders().collectAsState(initial = emptyList())
            val names by app.graph.dvrRepository.observeChannelNames().collectAsState(initial = emptyMap())
            RemindersScreen(reminders, onDelete = { r -> app.launchDvr { DvrActions.deleteReminder(it, r.airingId) } }, channelNames = names)
        }
        else -> {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.weight(1f)) { FilterChips(Browse.filters(app.channels), app.filter, onSelect = { app.filter = it }) }
                val p = app.exoPlayer
                if (p != null && !app.sample && app.playing != null && !app.catchupPlaying) {
                    com.lordoftheepgs.feature.player.GuidePreview(p)
                }
            }
            GuideScreen(
                channels = app.visibleChannels,
                schedules = app.schedules,
                now = app.clock,
                zone = app.displayZone,
                playing = app.playing,
                onSelect = { channelId, cell ->
                    val channel = app.channel(channelId) ?: return@GuideScreen
                    val airing = (cell as? GuideCell.Programme)?.airing
                    if (airing == null || airing.covers(app.clock)) app.watch(channel, SystemClock.uptimeMillis())
                    else app.go(Screen.Details(Browse.details(channel, airing, app.clock, channel.id in app.favorites)))
                },
            )
        }
    }
}

@Composable
private fun SettingsBody(app: AppState, actions: ActivityActions) {
    val fmt = remember { DateTimeFormatter.ofPattern("MMM d, h:mm a").withZone(ZoneId.systemDefault()) }
    val rows = app.playlists.map { p ->
        PlaylistRow(
            id = p.id, name = p.name,
            type = when (p.kind) { SourceSetup.KIND_XTREAM -> "Xtream Codes"; SourceSetup.KIND_M3U -> "M3U"; else -> "Stalker portal" },
            status = when (p.status.name) { "Ok" -> "Up to date"; "LoginRejected" -> "Login rejected"; "GuideStale" -> "TV Guide out of date"; else -> "Not updated yet" },
            lastUpdated = p.lastSyncEpochSec?.let { fmt.format(Instant.ofEpochSecond(it)) } ?: "Never",
            channelCount = p.channelCount,
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { if (app.sample) app.say("Add a playlist first") else app.go(Screen.Channels) }) { Text("Channels and groups") }
            app.playlists.forEach { p -> OutlinedButton(onClick = { app.go(Screen.EditPlaylist(p.id)) }) { Text("Edit ${p.name}") } }
            OutlinedButton(onClick = { cycleRecordingStorage(app) }) { Text("Recording storage") }
            OutlinedButton(onClick = { app.go(Screen.Reminders) }) { Text("Reminders") }
            OutlinedButton(onClick = { actions.openCrashLog() }) { Text("Problem report") }
            OutlinedButton(onClick = { actions.checkForUpdate() }) { Text("Check for updates") }
        }
        SettingsScreen(
            settings = app.settings,
            playlists = rows,
            onChange = { app.updateSettings(it) },
            onAddPlaylist = { app.addError = null; app.go(Screen.AddPlaylist) },
            onUpdateEpg = { app.updateEpg(it) },
            onRemovePlaylist = { app.removePlaylist(it) },
            onOpenWizard = { startWizard(app) },
            onOpenRules = { app.go(Screen.Rules) },
            onBackup = { actions.backup() },
            onRestore = { actions.restore() },
        )
    }
}

private fun cycleRecordingStorage(app: AppState) {
    app.launchDvr { ctx ->
        val repo = app.graph.dvrRepository
        val choices = com.lordoftheepgs.feature.dvr.DvrStorage.candidates(ctx)
        if (choices.isEmpty()) return@launchDvr app.say("No storage found")
        val current = repo.settings()
        val i = choices.indexOfFirst { it.path == current.storageRoot }
        val next = choices[(i + 1) % choices.size]
        repo.setSettings(current.copy(storageRoot = next.path))
        app.say("Recordings go to ${next.label} (${com.lordoftheepgs.core.model.DvrFormat.bytes(next.freeBytes)} free)")
    }
}

private fun startWizard(app: AppState) {
    if (app.sample) return app.say("Add a playlist first, then the EPG Wizard can tidy it")
    app.go(Screen.Wizard)
    app.busy = "Looking over your channels and TV Guide…"
    app.launchDvr {
        runCatching { app.graph.wizardController.start(null, useHelper = true, helperKey = null) }
            .onFailure { app.say("Couldn't start the EPG Wizard") }
        app.busy = null
    }
}

@Composable
private fun WizardBody(app: AppState, onFinish: (ChangeReport?) -> Unit) {
    val session by app.graph.wizardController.session.collectAsState()
    val s = session ?: return Text("Getting the EPG Wizard ready…")
    val c = app.graph.wizardController
    EpgWizardScreen(
        state = WizardUiState.from(s, null),
        onAnswer = { id, ok -> c.answer(id, ok) },
        onSkip = { c.skip() },
        onBack = { c.back() },
        onUndo = { c.undo() },
        onFinish = { onFinish(null) },
    )
}

@Composable
private fun RulesBody(app: AppState) {
    var rules by remember { mutableStateOf<List<com.lordoftheepgs.core.data.RuleEntity>>(emptyList()) }
    var version by remember { mutableStateOf(0) }
    LaunchedEffect(version, app.playlists) {
        val dao = app.graph.database.viewer()
        rules = (app.playlists.map { it.id } + "").flatMap { dao.rules(it) }.distinctBy { it.id }.sortedBy { it.position }
    }
    RulesScreen(
        rules = rules.map { r -> com.lordoftheepgs.core.ingest.RuleCodec.decode(r.json)?.let(::describeRule) ?: "Rule" },
        onDelete = { i -> rules.getOrNull(i)?.let { r -> app.launchDvr { app.graph.database.viewer().deleteRule(r.id); version++ } } },
        onMove = { from, to ->
            val list = rules.toMutableList()
            if (from in list.indices && to in list.indices) {
                list.add(to, list.removeAt(from))
                app.launchDvr {
                    val dao = app.graph.database.viewer()
                    list.forEach { dao.deleteRule(it.id) }
                    list.forEachIndexed { i, r -> dao.addRule(r.copy(id = 0, position = i)) }
                    version++
                    app.updateEpg(null)
                }
            }
        },
    )
}

private fun describeRule(r: com.lordoftheepgs.core.ingest.Rule): String =
    r.toString().replace(Regex("""\b[A-Za-z]+=(null|\[\])(, )?"""), "").replace("(", ": ").removeSuffix(")")

@Composable
private fun VodBody(app: AppState) {
    val catalog = app.vodCatalog ?: return Text("Movies and Series load from your Xtream Codes playlist.")
    val sourceId = app.vodSourceId ?: return
    val entries by app.graph.vodRepository.observeContinueWatching().collectAsState(initial = emptyList())
    val cont = remember(entries, catalog) { VodBrowser.continueWatching(entries, catalog.movies, app.vodEpisodes) }
    VodHomeScreen(
        movies = catalog.movies, series = catalog.series,
        movieCategories = catalog.movieCategories, seriesCategories = catalog.seriesCategories,
        continueWatching = cont,
        onMovie = { app.go(Screen.Movie(sourceId, it)) },
        onSeries = { app.go(Screen.SeriesDetails(sourceId, it)) },
        onContinue = { item ->
            when (item) {
                is com.lordoftheepgs.core.ingest.ContinueItem.MovieItem -> app.playMovie(sourceId, item.movie, item.point.positionMs)
                is com.lordoftheepgs.core.ingest.ContinueItem.EpisodeItem -> app.playEpisode(sourceId, item.ref.series, item.ref.episode, item.point.positionMs)
            }
        },
    )
}

@Composable
private fun MovieBody(app: AppState, s: Screen.Movie) {
    var info by remember(s) { mutableStateOf<com.lordoftheepgs.core.ingest.VodInfo?>(null) }
    var resume by remember(s) { mutableStateOf<com.lordoftheepgs.core.ingest.ResumePoint?>(null) }
    val favs by app.graph.vodRepository.observeFavorites().collectAsState(initial = emptySet())
    val id = VodBrowser.movieContentId(s.movie.streamId)
    LaunchedEffect(s) {
        info = runCatching { app.graph.vodRepository.movieInfo(s.sourceId, s.movie.streamId) }.getOrNull()
        resume = app.graph.vodRepository.resume(id)
    }
    MovieDetailsScreen(
        movie = s.movie, info = info, resume = resume, isFavorite = id in favs,
        onPlay = { from -> app.playMovie(s.sourceId, s.movie, from) },
        onFavorite = { app.launchDvr { app.graph.vodRepository.toggleFavorite(id) } },
    )
}

@Composable
private fun SeriesBody(app: AppState, s: Screen.SeriesDetails) {
    var info by remember(s) { mutableStateOf<com.lordoftheepgs.core.ingest.SeriesInfo?>(null) }
    var resume by remember(s) { mutableStateOf<Map<Long, com.lordoftheepgs.core.ingest.ResumePoint>>(emptyMap()) }
    LaunchedEffect(s) {
        val loaded = runCatching { app.graph.vodRepository.seriesInfo(s.sourceId, s.series.seriesId) }.getOrNull()
        info = loaded
        val eps = loaded?.episodes?.values?.flatten().orEmpty()
        eps.forEach { app.vodEpisodes[it.id] = com.lordoftheepgs.core.ingest.EpisodeRef(s.series, it) }
        resume = eps.mapNotNull { e -> app.graph.vodRepository.resume(VodBrowser.episodeContentId(e.id))?.let { e.id to it } }.toMap()
    }
    SeriesDetailsScreen(
        series = s.series, seriesInfo = info, resume = resume,
        onPlayEpisode = { ep, from -> app.playEpisode(s.sourceId, s.series, ep, from) },
    )
}

@Composable
private fun RecordingsBody(app: AppState, actions: ActivityActions) {
    val repo = app.graph.dvrRepository
    val recordings by repo.observeRecordings().collectAsState(initial = emptyList())
    val scheduled by repo.observeScheduled().collectAsState(initial = emptyList())
    val rules by repo.observeRules().collectAsState(initial = emptyList())
    val names by repo.observeChannelNames().collectAsState(initial = emptyMap())
    RecordingsScreen(
        recordings = recordings, scheduled = scheduled, rules = rules,
        onPlay = { r -> actions.playFile(r) },
        onDelete = { r -> app.launchDvr { DvrActions.deleteRecording(it, r.id) } },
        onCancelScheduled = { r -> app.launchDvr { DvrActions.cancelScheduled(it, r.id) } },
        onDeleteRule = { rule -> app.launchDvr { DvrActions.deleteRule(it, rule.id) } },
        freeBytes = actions.freeBytes(),
        channelNames = names,
    )
}

@Composable
private fun PhoneSetup(app: AppState) {
    var info by remember { mutableStateOf<Triple<String, String, com.lordoftheepgs.core.pairing.QrMatrix>?>(null) }
    LaunchedEffect(Unit) {
        val host = LanAddress.find()
        if (host == null) { app.say("Connect this TV to Wi-Fi or Ethernet to set up from your phone"); app.back(); return@LaunchedEffect }
        val server = PairingServer(onSubmission = { sub ->
            val draft = when (val src = sub.source) {
                is PairingSource.Xtream -> SourceDraft(SourceSetup.KIND_XTREAM, "My playlist", src.server, src.username, src.password)
                is PairingSource.M3u -> SourceDraft(SourceSetup.KIND_M3U, "My playlist", src.url, epgUrls = listOfNotNull(sub.epgUrl))
                is PairingSource.Stalker -> SourceDraft(SourceSetup.KIND_STALKER, "My portal", src.portalUrl, secret = src.mac)
            }
            app.addDraft(draft)
            val rules = sub.rulesJson
            if (rules != null) app.launchDvr { runCatching { app.graph.rulesRepository.importRules(rules, null) } }
        })
        val code = server.start()
        val url = server.urlFor(host)
        info = Triple(url, code, QrEncoder.encode(url))
        try { kotlinx.coroutines.awaitCancellation() } finally { server.stop() }
    }
    val i = info
    if (i == null) Text("Starting phone setup…", Modifier.padding(48.dp))
    else PhoneSetupScreen(qr = i.third, url = i.first, code = i.second, onCancel = { app.back() })
}

@Composable
private fun TabButton(label: String, selected: Boolean, onClick: () -> Unit) {
    if (selected) Button(onClick = onClick) { Text(label) } else OutlinedButton(onClick = onClick) { Text(label) }
}
