package com.lordoftheepgs.tv

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.os.SystemClock
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.lordoftheepgs.core.data.SourceDraft
import com.lordoftheepgs.core.designsystem.LotFocus
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.designsystem.Purple
import com.lordoftheepgs.core.ingest.ChangeReport
import com.lordoftheepgs.core.ingest.SourceSetup
import com.lordoftheepgs.core.ingest.VodBrowser
import com.lordoftheepgs.core.model.Browse
import com.lordoftheepgs.core.model.DetailAction
import com.lordoftheepgs.core.model.RemoteAction
import com.lordoftheepgs.core.model.TimeLabels
import com.lordoftheepgs.core.pairing.PairingSource
import com.lordoftheepgs.core.pairing.QrEncoder
import com.lordoftheepgs.feature.dvr.RecordDialog
import com.lordoftheepgs.feature.dvr.RecordingsScreen
import com.lordoftheepgs.feature.dvr.RemindersScreen
import com.lordoftheepgs.feature.dvr.DvrActions
import com.lordoftheepgs.feature.guide.FilterChips
import com.lordoftheepgs.feature.guide.GuideCell
import com.lordoftheepgs.feature.guide.GuideHero
import com.lordoftheepgs.feature.guide.GuideScreen
import com.lordoftheepgs.feature.guide.label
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun LotEpgApp(app: AppState, actions: ActivityActions) {
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        // The guide holds 6 hours back to 30 hours ahead (TiviMate-like), moved along every 3 hours, so a lineup of
        // tens of thousands of channels stays within a TV box's memory. Further days load on the schedule screens.
        while (true) {
            val start = Instant.now()
            kotlinx.coroutines.withTimeoutOrNull(3 * 60 * 60 * 1000L) {
                app.store.observe(start.minus(Duration.ofHours(6)), start.plus(Duration.ofHours(30)))
                    .catch { e ->
                        app.graph.crashLog.record(e)
                        emitAll(app.store.observe(start.minus(Duration.ofHours(2)), start.plus(Duration.ofHours(10))).catch { app.graph.crashLog.record(it) })
                    }
                    .collect { app.onSnapshot(it) }
            }
        }
    }
    LaunchedEffect(Unit) { app.graph.sourceRepository.observeSources().collect { app.onPlaylists(it) } }
    // Update notice: check on launch, then hourly see whether a day has passed since the last check.
    LaunchedEffect(Unit) {
        delay(5_000)
        while (true) {
            runCatching { app.checkForUpdate(manual = false) }
            delay(60 * 60 * 1000L)
        }
    }
    LaunchedEffect(Unit) {
        var n = 0
        while (true) {
            // The clock drives every progress bar and guide cell, so it only changes once a minute, except
            // while video is up (position, sleep timer) where the overlays need a live value.
            val t = Instant.now()
            if (app.screen == Screen.Player || app.sleepTimer != null || t.epochSecond / 60 != app.now.epochSecond / 60) app.now = t
            app.tickNumberEntry(SystemClock.uptimeMillis())
            app.tickSleep(System.currentTimeMillis())
            if (++n % 20 == 0) app.saveVodProgress()
            delay(500)
        }
    }
    LaunchedEffect(app.toast) { if (app.toast != null) { delay(6_000); app.toast = null } }
    // OK over full-screen video acts on release: acting on the press opened the channel list, whose first row
    // took focus in time to receive the release as a click and re-tune, so the list vanished behind a banner.
    val okPending = remember { androidx.compose.runtime.mutableStateOf(false) }
    val longPressFired = remember { mutableStateOf(false) }
    // Time to usable: tell Android the app is fully drawn once the real guide rows (or the restored channel) are on screen.
    // Shows up in logcat as "Fully drawn", which the Shield speed script reads.
    val activity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
    androidx.compose.runtime.LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow {
            (app.screen == Screen.Guide && !app.loadingChannels && !app.launching && app.visibleRows.isNotEmpty()) ||
                (app.screen == Screen.Player && app.playing != null)
        }.first { it }
        runCatching { activity?.reportFullyDrawn() }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onPreviewKeyEvent { e ->
                // Keys that waited in the queue while the app was busy are dropped, not replayed: six queued Back
                // presses replaying one after another is how a slow moment turned into a frozen app.
                if (SystemClock.uptimeMillis() - e.nativeKeyEvent.eventTime > STALE_KEY_MS) return@onPreviewKeyEvent true
                // A key while the app is still opening the last channel means the viewer wants the guide now.
                if (app.launching && e.type == KeyEventType.KeyUp) app.launching = false
                // Held keys repeat fast; while the rows are still being rebuilt, let only every third repeat through.
                if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount > 0 && app.rowsPending && e.nativeKeyEvent.repeatCount % 3 != 0) return@onPreviewKeyEvent true
                // The update notice is modal: Back or OK dismisses it, other keys stay with it.
                if (app.updateNotice != null && app.screen != Screen.Player) {
                    // Handled here rather than by the button, so it works wherever focus happens to be.
                    val ok = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter
                    if ((ok || e.key == Key.Back) && e.type == KeyEventType.KeyUp) app.dismissUpdate()
                    return@onPreviewKeyEvent true
                }
                // A long press already acted (long Back to the player, long OK for the channel panel): its release does nothing.
                if (e.type == KeyEventType.KeyUp && longPressFired.value && (e.key == Key.Back || e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter)) {
                    longPressFired.value = false
                    return@onPreviewKeyEvent true
                }
                // Long Back: straight back to full-screen video from anywhere (TiviMate's "Long press Back").
                if (e.key == Key.Back && e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 1 &&
                    app.screen != Screen.Player && app.playing != null && !app.sample) {
                    longPressFired.value = true
                    app.sideMenu = false; app.channelMenu = null; app.clearTuneError()
                    app.go(Screen.Player)
                    return@onPreviewKeyEvent true
                }
                // Long Back on the video stops playback and goes back (TiviMate 5.3.3).
                if (e.key == Key.Back && e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 1 &&
                    app.screen == Screen.Player && !app.menuOpen && !app.miniGuide && !app.inPip) {
                    longPressFired.value = true
                    app.leavePlayer(); app.back()
                    return@onPreviewKeyEvent true
                }
                if (e.key == Key.Back) {
                    // Back acts on release everywhere, so the release can't land on the screen the press
                    // just opened. The player menu handles its own Back (it has a sub-page).
                    if (app.screen == Screen.Player && (app.menuOpen || app.miniGuide)) return@onPreviewKeyEvent false
                    if (e.type == KeyEventType.KeyUp && !handleKey(app, actions, e.key, SystemClock.uptimeMillis())) actions.exit()
                    return@onPreviewKeyEvent true
                }
                val isOk = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter
                if (isOk && app.screen == Screen.Player && !app.miniGuide && !app.menuOpen && !app.inPip) {
                    if (e.type == KeyEventType.KeyDown) {
                        if (e.nativeKeyEvent.repeatCount == 0) { okPending.value = true; return@onPreviewKeyEvent true }
                        okPending.value = false // a long press: handled below
                    } else if (e.type == KeyEventType.KeyUp) {
                        if (okPending.value) { okPending.value = false; handleKey(app, actions, e.key, SystemClock.uptimeMillis()) }
                        return@onPreviewKeyEvent true
                    }
                }
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                // The player's options panel moves focus with the D-pad, so only Menu (to close it) passes through here.
                if (app.screen == Screen.Player && app.menuOpen && e.key != Key.Menu) return@onPreviewKeyEvent false
                val longOk = (e.key == Key.DirectionCenter || e.key == Key.Enter) && e.nativeKeyEvent.repeatCount > 0
                if (longOk) {
                    // Long OK on the TV Guide opens the channel panel for the focused channel.
                    if (app.screen == Screen.Guide && !app.sideMenu && app.settings.longPressOkAction == RemoteAction.None) {
                        if (e.nativeKeyEvent.repeatCount == 1) app.guideFocus?.let { id ->
                            if (!app.sample) { longPressFired.value = true; app.channelMenu = id }
                        }
                        return@onPreviewKeyEvent true
                    }
                    // Long OK on the video opens the menu (TiviMate 5.3.3).
                    if (app.screen == Screen.Player && !app.menuOpen && !app.miniGuide && app.settings.longPressOkAction == RemoteAction.None) {
                        if (e.nativeKeyEvent.repeatCount == 1) { longPressFired.value = true; app.trackPicker = false; app.menuOpen = true }
                        return@onPreviewKeyEvent true
                    }
                    if (e.nativeKeyEvent.repeatCount == 1 && app.settings.longPressOkAction != RemoteAction.None) {
                        runAction(app, actions, app.settings.longPressOkAction, SystemClock.uptimeMillis())
                    }
                    return@onPreviewKeyEvent app.settings.longPressOkAction != RemoteAction.None
                }
                handleKey(app, actions, e.key, SystemClock.uptimeMillis())
            },
    ) {
        if (app.inPip) { PlayerLayer(app, actions, chrome = false); return@Box }
        when (val s = app.screen) {
            Screen.FirstRun -> FirstRunScreen(onAddPlaylist = { app.addPrefill = null; app.go(Screen.AddPlaylist) }, onSample = { app.lookAround() }, onPhoneSetup = { app.go(Screen.PhoneSetup) }, onFreeChannels = { app.addFreeChannels() })
            Screen.AddPlaylist -> AddPlaylistScreen(
                onSubmit = { app.addPlaylist(it) },
                onPhoneSetup = { app.go(Screen.PhoneSetup) },
                onCancel = { app.back() },
                error = app.addError,
                fileRoots = actions.storageRoots(),
                initial = app.addPrefill,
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
                else Box(
                    Modifier.fillMaxSize().background(
                        androidx.compose.ui.graphics.Brush.radialGradient(
                            listOf(LotFocus.Glow.copy(alpha = 0.30f), Color.Transparent),
                            radius = 1400f,
                        ),
                    ),
                )
                run {
                    val details = s.details.let { d -> if (app.sample || d.airing.end.isBefore(app.clock)) d else d.copy(actions = d.actions + DetailAction.Follow) }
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
                            DetailAction.Follow -> app.launchDvr {
                                DvrActions.followShow(it, details.airing)
                                app.say("Following ${details.airing.title}. Find it in Settings, Recordings, Followed shows")
                            }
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
                    zone = app.displayZone,
                )
            }
            // No top tab bar (TiviMate has none): navigation lives in the Back panel's rail.
            else -> Column(Modifier.fillMaxSize().padding(LotSpace.Safe), verticalArrangement = Arrangement.spacedBy(LotSpace.s)) {
                Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(LotSpace.m)) {
                    Body(app, s, actions, onFinishWizard = { report -> scope.launch { finishWizard(app) } })
                }
            }
        }
        app.channelMenu?.let { id -> app.channel(id)?.let { c -> ChannelMenuHost(app, c) } }
        if (app.sideMenu && app.screen == Screen.Guide) SideMenu(app, actions)
        LaunchedEffect(app.screen) {
            if (app.pausedForVod && (app.screen == Screen.Guide || app.screen == Screen.Player)) {
                app.pausedForVod = false
                runCatching { app.exoPlayer?.play() }
            }
        }
        // After a crash, offer the report once on the next launch; Settings > About > Problem report shows it any time.
        LaunchedEffect(Unit) { if (app.graph.crashLog.pending()) app.showCrashReport() }
        app.crashReport?.let { report ->
            com.lordoftheepgs.core.designsystem.GlassDialog(
                title = if (app.graph.crashLog.pending()) "MatriArch TV closed unexpectedly" else "Last problem",
                body = "Sending the report helps fix it. It holds only the technical details below: no playlists, logins or links.",
                width = 900.dp,
            ) {
                Text(
                    report.lineSequence().take(14).joinToString("\n"),
                    style = LotType.Caption, color = LotSurface.TextSecondary,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, maxLines = 14,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(LotSpace.m)) {
                    val send = remember { androidx.compose.ui.focus.FocusRequester() }
                    LaunchedEffect(Unit) { repeat(12) { if (runCatching { send.requestFocus() }.isSuccess) return@LaunchedEffect; androidx.compose.runtime.withFrameNanos { } } }
                    com.lordoftheepgs.core.designsystem.LotButton("Send report", onClick = { app.sendCrashReport() }, primary = true, modifier = Modifier.focusRequester(send))
                    com.lordoftheepgs.core.designsystem.LotButton("Close", onClick = { app.closeCrashReport() })
                }
            }
        }
        if (app.confirmStartOver) {
            com.lordoftheepgs.core.designsystem.GlassDialog(
                title = "Start over?",
                body = "This removes every playlist and its TV Guide from this TV, then shows the welcome screen. Favourites, recordings and settings stay.",
            ) {
                val no = remember { androidx.compose.ui.focus.FocusRequester() }
                LaunchedEffect(Unit) { repeat(12) { if (runCatching { no.requestFocus() }.isSuccess) return@LaunchedEffect; androidx.compose.runtime.withFrameNanos { } } }
                com.lordoftheepgs.core.designsystem.LotButton("Keep my playlists", onClick = { app.confirmStartOver = false }, primary = true, modifier = Modifier.focusRequester(no))
                com.lordoftheepgs.core.designsystem.LotButton("Remove all and start over", onClick = { app.startOver() })
            }
        }
        if (app.confirmSignOut) {
            com.lordoftheepgs.core.designsystem.GlassDialog(
                title = "Sign out",
                body = "Removes the playlist, its saved login and its TV Guide from this TV. Favourites, recordings and settings stay.",
            ) {
                val cancel = remember { androidx.compose.ui.focus.FocusRequester() }
                LaunchedEffect(Unit) { repeat(12) { if (runCatching { cancel.requestFocus() }.isSuccess) return@LaunchedEffect; androidx.compose.runtime.withFrameNanos { } } }
                com.lordoftheepgs.core.designsystem.LotButton("Cancel", onClick = { app.confirmSignOut = false }, primary = true, modifier = Modifier.focusRequester(cancel))
                app.playlists.forEach { pl ->
                    com.lordoftheepgs.core.designsystem.LotButton("Sign out of ${pl.name}", onClick = { app.signOut(pl.id) })
                }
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
        // A failed tune is reported by the toast below (it hides on its own); the state clears after 8 s.
        val failed = app.tune as? TuneState.Failed
        if (failed != null) LaunchedEffect(failed) { delay(8_000); if (app.tune == failed) app.clearTuneError() }
        // Opening a menu or the channel list means the viewer has moved on from the error.
        LaunchedEffect(app.sideMenu, app.menuOpen, app.miniGuide, app.channelMenu) {
            if (app.sideMenu || app.menuOpen || app.miniGuide || app.channelMenu != null) app.clearTuneError()
        }
        // One overlay at a time: the update notice waits until nothing else is open.
        val update = app.updateNotice
        val othersOpen = app.sideMenu || app.channelMenu != null || app.crashReport != null || app.confirmStartOver || app.confirmSignOut
        if (update != null && app.screen != Screen.Player && app.screen != Screen.ExitConfirm && !othersOpen) UpdateNotice(update, onDismiss = { app.dismissUpdate() })
        val status = app.busy ?: app.toast
        if (status != null) {
            // Long jobs (a big guide) get a reassurance line after 20 seconds, so a slow step never looks frozen.
            var slow by remember(app.busy) { mutableStateOf(false) }
            LaunchedEffect(app.busy) { if (app.busy != null) { delay(20_000); slow = true } }
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp)
                    .background(LotSurface.Raised, LotShape.Pill)
                    .padding(horizontal = LotSpace.xl, vertical = LotSpace.m),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(LotSpace.m),
            ) {
                if (app.busy != null) com.lordoftheepgs.core.designsystem.Spinner()
                Column(Modifier.widthIn(max = 1000.dp)) {
                    Text(status, style = LotType.BodyStrong, color = LotSurface.TextPrimary, maxLines = 3)
                    if (app.busy != null && slow) {
                        Text("Still working. Big TV Guides can take a minute or two.", style = LotType.Caption, color = LotSurface.TextSecondary)
                    }
                }
            }
        }
    }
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
    if ((app.sideMenu || app.confirmStartOver || app.confirmSignOut || app.crashReport != null) && key != Key.Back) return false
    val mapped = mappedAction(app, key)
    val nowMs = app.now.toEpochMilli()
    return when {
        // Back closes the top overlay first, before any navigation and before "Exit the app?".
        key == Key.Back && app.crashReport != null -> { app.closeCrashReport(); true }
        key == Key.Back && app.confirmStartOver -> { app.confirmStartOver = false; true }
        key == Key.Back && app.confirmSignOut -> { app.confirmSignOut = false; true }
        key == Key.Back && app.channelMenu != null -> { app.channelMenu = null; true }
        key == Key.Back && app.sleepTimer?.warning(nowMs) == true -> { app.extendSleep(); true }
        key == Key.Back && app.updateNotice != null && app.screen != Screen.Player && !app.sideMenu -> { app.dismissUpdate(); true }
        key == Key.Back && app.toast != null && app.busy == null -> { app.clearTuneError(); app.toast = null; true }
        digit != null && !typing -> { app.digit(digit, t); true }
        mapped != null -> { runAction(app, actions, mapped, t); true }
        key == Key.ChannelUp -> { app.channelUp(t); true }
        key == Key.ChannelDown -> { app.channelDown(t); true }
        key == Key.LastChannel -> { app.lastChannel(t); true }
        key == Key.Guide -> { app.home(); true }
        key == Key.Search && !typing -> { app.go(Screen.Search); true }
        key == Key.Window -> { actions.enterPip(); true }
        app.screen == Screen.Guide && !app.sample && guideKeys(app, key) -> true
        key == Key.MediaRecord -> { recordCurrent(app); true }
        app.screen == Screen.Player -> playerKeys(app, key, t)
        app.screen == Screen.Multiview && key == Key.Back -> {
            if (app.pickTile != null) app.pickTile = null else { app.multiview?.release(); app.exoPlayer?.play(); app.back() }
            true
        }
        // TiviMate-style: Back on the TV Guide opens the side menu; Back again offers to exit.
        // Back in the panel only closes it. Back again straight away (within 3 s) asks to exit; later it reopens the panel.
        // One level per press (TiviMate 5.3.3): guide → groups panel → main menu (on TV) → leave the app.
        key == Key.Back && app.sideMenu && !app.sideMenuRail -> { app.railFocusRequest++; true }
        key == Key.Back && app.sideMenu -> {
            app.sideMenu = false
            if (app.settings.confirmOnExit) { app.askExit(); true } else false
        }
        key == Key.Back && app.screen == Screen.Guide -> { app.sideMenu = true; true }
        key == Key.Back -> {
            if (app.back()) true
            else if (app.settings.confirmOnExit) { app.askExit(); true }
            else false
        }
        else -> false
    }
}

private val defaultMapping = mapOf(
    // TiviMate 5.3.3 colour keys as COS verified them on DS's Shield.
    "Red" to RemoteAction.Guide, "Green" to RemoteAction.Groups,
    "Yellow" to RemoteAction.ControlPanel, "Blue" to RemoteAction.Settings,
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
        RemoteAction.Groups -> { app.channelMenu = null; app.home(); app.sideMenu = true }
        RemoteAction.ControlPanel -> if (app.screen == Screen.Player) { app.menuOpen = false; app.showBanner(t) }
        RemoteAction.Settings -> app.go(Screen.Settings)
        RemoteAction.None -> Unit
    }
}

/** TV Guide page keys from TiviMate 5.3.3 (COS's verified map), for the features this app has. */
private fun guideKeys(app: AppState, key: Key): Boolean {
    val id = app.guideFocus
    return when (key) {
        Key.Menu -> { id?.let { app.channelMenu = it }; id != null }
        Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause -> {
            val c = app.channel(id) ?: return false
            val now = Browse.nowNext(c, app.schedules[c.id].orEmpty(), app.clock).now ?: return false
            app.go(Screen.Details(Browse.details(c, now, app.clock, c.id in app.favorites))); true
        }
        Key.MediaStop -> { val c = app.channel(id) ?: return false; app.toggleFavorite(c.id, c.id in app.favorites); true }
        Key.MediaRecord -> { app.go(Screen.Recordings); true }
        else -> false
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

private fun playerKeys(app: AppState, key: Key, t: Long): Boolean = if (key == Key.Info) {
    // Info always means the banner, whatever is open over the video (TiviMate).
    app.miniGuide = false; app.menuOpen = false; app.trackPicker = false; app.showBanner(t); true
} else if (app.miniGuide) {
    // The channel list handles its own keys, Back included (it steps back from the schedule and groups first).
    false
} else if (app.menuOpen) when (key) {
    // The menu bar moves with Left and Right; Back or Menu closes it.
    Key.Back, Key.Menu -> { app.menuOpen = false; app.trackPicker = false; true }
    else -> false
} else when (key) {
    Key.DirectionLeft -> { if (!app.catchupPlaying) app.miniGuide = true; !app.catchupPlaying }
    // TiviMate 5.3.3: Right jumps to the most recent channel.
    Key.DirectionRight -> { if (!app.catchupPlaying) app.lastChannel(t); !app.catchupPlaying }
    // TiviMate: Up with the banner hidden brings it back; with it showing, Up changes channel.
    Key.DirectionUp -> {
        if (t >= app.bannerUntil) { app.showBanner(t); true }
        else { if (!app.catchupPlaying) app.channelUp(t); !app.catchupPlaying }
    }
    Key.DirectionDown -> { if (!app.catchupPlaying) app.channelDown(t); !app.catchupPlaying }
    // TiviMate: OK opens the channel list; Info shows the banner.
    // OK with the banner hidden shows it (DS: "OK or Up shows it again"); OK again opens the channel list.
    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
        if (app.numberEntry.digits.isNotEmpty()) { app.commitNumber(t); true }
        else if (t >= app.bannerUntil && !app.catchupPlaying) { app.showBanner(t); true }
        else { if (!app.catchupPlaying && !app.menuOpen) app.miniGuide = true; !app.catchupPlaying && !app.menuOpen }
    }
    Key.MediaPlayPause, Key.MediaPause, Key.MediaPlay -> { if (app.catchupPlaying) false else { app.togglePauseLive(); true } }
    Key.Menu -> { app.trackPicker = false; app.menuOpen = !app.menuOpen; true }
    Key.Captions -> { app.toggleCaptions(); true }
    Key.MediaStop -> { app.menuOpen = false; app.leavePlayer(); app.back(); true }
    Key.Back -> {
        // The banner is an overlay too: Back hides it before leaving the video.
        if (app.menuOpen) { app.menuOpen = false; app.trackPicker = false }
        else if (t < app.bannerUntil) app.bannerUntil = 0L
        else { app.leavePlayer(); app.back() }
        true
    }
    Key.Info -> { app.showBanner(t); true }
    else -> false
}

/**
 * One quiet line, Apple TV style: what's playing on the left, text tabs in the middle, the time on the
 * right. The selected tab has a violet underline; the focused tab lifts onto a violet pill.
 */
@Composable
private fun TopNav(app: AppState) {
    val playing = app.channel(app.playing)?.takeIf { !app.sample }
    Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LotSpace.s)) {
            if (playing != null) {
                Box(Modifier.size(8.dp).background(Purple.Live, CircleShape))
                Text(
                    "${playing.displayNumber.orEmpty()} ${playing.name}".trim(),
                    style = LotType.Label, color = LotSurface.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            } else if (app.sample) {
                Text(
                    "Sample",
                    Modifier.background(Purple.Focused, LotShape.Pill).padding(horizontal = LotSpace.m, vertical = LotSpace.xs),
                    style = LotType.Caption, color = LotSurface.TextPrimary, maxLines = 1,
                )
            } else {
                Text("MatriArch TV", style = LotType.Label, color = Purple.Accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(LotSpace.xs), verticalAlignment = Alignment.CenterVertically) {
            NavTab("TV Guide", app.screen == Screen.Guide || app.screen == Screen.Sports || app.screen is Screen.ChannelSchedule) { app.home() }
            NavTab("Now & Next", app.screen == Screen.NowNext) { app.go(Screen.NowNext) }
            NavTab("Movies & Series", app.screen == Screen.Vod || app.screen is Screen.Movie || app.screen is Screen.SeriesDetails) { app.openVod() }
            NavTab("Recordings", app.screen == Screen.Recordings || app.screen == Screen.Followed) { app.go(Screen.Recordings) }
            NavTab("Search", app.screen == Screen.Search) { app.go(Screen.Search) }
            NavTab("Settings", app.screen == Screen.Settings || app.screen == Screen.Rules || app.screen == Screen.Reminders) { app.go(Screen.Settings) }
        }
        Text(
            TimeLabels.clock(app.clock, app.displayZone),
            Modifier.weight(1f),
            style = LotType.BodyStrong, color = LotSurface.TextPrimary, textAlign = TextAlign.End, maxLines = 1,
        )
    }
}

@Composable
private fun NavTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.height(36.dp),
        shape = ClickableSurfaceDefaults.shape(LotShape.Pill),
        scale = ClickableSurfaceDefaults.scale(focusedScale = LotFocus.ButtonScale),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = if (selected) LotSurface.TextPrimary else LotSurface.TextSecondary,
            focusedContainerColor = Purple.Primary,
            focusedContentColor = LotSurface.OnFocused,
            pressedContainerColor = Purple.Primary,
            pressedContentColor = LotSurface.OnFocused,
        ),
    ) {
        Column(
            Modifier.fillMaxHeight().padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = if (selected) LotType.BodyStrong else LotType.Body, maxLines = 1)
            Box(
                Modifier.padding(top = 2.dp).width(20.dp).height(2.dp)
                    .background(if (selected) Purple.Accent else Color.Transparent, LotShape.Pill),
            )
        }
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
            FilterChips(app.guideFilters, app.filter, onSelect = { app.filter = it })
            NowNextList(
                rows = run {
                    val vis = app.visibleChannels; val sch = app.schedules; val at = app.clock
                    remember(vis, sch, at) { vis.map { Browse.nowNext(it, sch[it.id].orEmpty(), at) } }
                },
                zone = app.displayZone,
                onSelect = { row -> app.watch(row.channel, SystemClock.uptimeMillis()) },
            )
        }
        Screen.Settings -> SettingsBody(app, actions)
        Screen.Sports -> SportsBody(app)
        Screen.Followed -> FollowedBody(app)
        is Screen.ChannelSchedule -> app.channel(s.channelId)?.let { c ->
            val follows by app.graph.dvrRepository.observeFollowed().collectAsState(initial = emptyList())
            val airings = app.schedules[c.id].orEmpty()
            com.lordoftheepgs.feature.guide.ChannelScheduleScreen(
                channel = c, airings = airings, now = app.clock, zone = app.displayZone,
                onSelect = { a -> app.go(Screen.Details(Browse.details(c, a, app.clock, c.id in app.favorites))) },
                followed = com.lordoftheepgs.core.model.Watchlist.flagged(follows, airings).keys,
            )
        } ?: Unit
        Screen.Rules -> RulesBody(app)
        Screen.Wizard -> WizardBody(app, onFinishWizard)
        Screen.Vod -> VodBody(app)
        is Screen.Movie -> MovieBody(app, s)
        is Screen.SeriesDetails -> SeriesBody(app, s)
        Screen.Recordings -> RecordingsBody(app, actions)
        Screen.Reminders -> {
            val reminders by app.graph.dvrRepository.observeReminders().collectAsState(initial = emptyList())
            val names by app.graph.dvrRepository.observeChannelNames().collectAsState(initial = emptyMap())
            RemindersScreen(reminders, onDelete = { r -> app.launchDvr { DvrActions.deleteReminder(it, r.airingId) } }, channelNames = names, onBrowseGuide = { app.home() })
        }
        else -> if (app.loadingChannels || app.launching) ChannelsLoading() else {
            // TiviMate: the preview region is always there at the top left, black until the channel starts.
            val p = app.exoPlayer?.takeIf { app.settings.guidePreview && app.playing != null && !app.catchupPlaying && !app.sample }
            GuideScreen(
                hero = { focusedAiring, channel ->
                    // The header follows the focused cell; on the channel column it shows what's on now.
                    val airing = focusedAiring ?: channel?.let { c -> app.schedules[c.id]?.firstOrNull { it.covers(app.clock) } }
                    // While the Back panel is open it covers the left of the screen, so the preview moves to the right
                    // and stays in view (TiviMate keeps the guide visible behind its panel).
                    val previewRight = app.sideMenu
                    // A playback error about another channel goes away once focus moves on.
                    LaunchedEffect(channel?.id) { app.onGuideFocus(channel?.id) }
                    val preview: @Composable () -> Unit = {
                        if (p != null) com.lordoftheepgs.feature.player.GuidePreview(p, Modifier.fillMaxHeight())
                        else Box(
                            Modifier.fillMaxHeight().aspectRatio(16f / 9f)
                                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Purple.Focused, Color.Black)), LotShape.Card),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (app.showSample) "Preview plays here once you add a playlist" else "Preview starts with the channel",
                                style = LotType.BodyStrong, color = Color.White,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(LotSpace.m),
                            )
                        }
                    }
                    Row(Modifier.fillMaxSize().padding(bottom = LotSpace.xs), horizontalArrangement = Arrangement.spacedBy(LotSpace.xl)) {
                        if (app.settings.guidePreview && !previewRight) preview()
                        val description by androidx.compose.runtime.produceState(airing?.description, airing?.id) {
                            value = airing?.description
                            val id = airing?.id
                            if (id != null && value == null && !app.sample) value = app.airingDescription(id)
                        }
                        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(LotSpace.xs)) {
                            // DS approved the filter chips for the guide (R-20), so they stay above the header.
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FilterChips(app.guideFilters, app.filter, onSelect = { app.filter = it }, modifier = Modifier.weight(1f), fit = true)
                                Text(TimeLabels.clock(app.clock, app.displayZone), style = LotType.BodyStrong, color = LotSurface.TextPrimary, modifier = Modifier.padding(start = LotSpace.m))
                            }
                            GuideHero(channel, airing, app.displayZone, app.clock, Modifier.weight(1f).fillMaxWidth(), description = description)
                        }
                        if (app.settings.guidePreview && previewRight) preview()
                    }
                },
                channels = app.visibleChannels,
                schedules = app.schedules,
                now = app.clock,
                zone = app.displayZone,
                playing = app.playingRow,
                onChannel = { id -> if (!app.sample) app.channelMenu = id else app.say("Channel options work once you add a playlist") },
                onGroups = { app.sideMenu = true },
                density = app.settings.guideDensity,
                refocus = app.guideRefocus,
                holdFocus = app.sideMenu,
                onSelect = { channelId, cell ->
                    val channel = app.channel(channelId) ?: return@GuideScreen
                    val airing = (cell as? GuideCell.Programme)?.airing
                    val live = airing == null || airing.covers(app.clock)
                    val t = SystemClock.uptimeMillis()
                    when {
                        // TiviMate-style: the first OK plays the channel in the preview, the second goes full screen.
                        live && p != null && app.settings.guideOkPreviewsFirst && app.playing != channel.id ->
                            app.guarded(channel) { app.tune(channel, t) }
                        live -> app.watch(channel, t)
                        else -> app.go(Screen.Details(Browse.details(channel, airing!!, app.clock, channel.id in app.favorites)))
                    }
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
    SettingsScreen(
            settings = app.settings,
            playlists = rows,
            onChange = { app.updateSettings(it) },
            onAddPlaylist = { app.addError = null; app.addPrefill = null; app.go(Screen.AddPlaylist) },
            onUpdateEpg = { app.updateEpg(it) },
            onRemovePlaylist = { app.removePlaylist(it) },
            onOpenWizard = { startWizard(app) },
            onOpenRules = { app.go(Screen.Rules) },
            onBackup = { actions.backup() },
            onRestore = { actions.restore() },
            onOpenChannels = { if (app.sample) app.say("Add a playlist first") else app.go(Screen.Channels) },
            onEditPlaylist = { id -> app.go(Screen.EditPlaylist(id)) },
            onRecordingStorage = { cycleRecordingStorage(app) },
            onReminders = { app.go(Screen.Reminders) },
            onProblemReport = { actions.openCrashLog() },
            onCheckUpdates = { actions.checkForUpdate() },
            appVersion = BuildConfig.VERSION_NAME,
            onOpenSports = { app.go(Screen.Sports) },
            onOpenFollowed = { app.go(Screen.Followed) },
        )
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
        onOpenWizard = { startWizard(app) },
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
    val catalog = app.vodCatalog ?: return com.lordoftheepgs.core.designsystem.EmptyState(
        title = "Movies & Series",
        body = "Movies and series appear here once you add an Xtream Codes playlist.",
        modifier = Modifier.fillMaxSize(),
        actionLabel = "Add playlist",
        onAction = { app.addError = null; app.addPrefill = null; app.go(Screen.AddPlaylist) },
    )
    val sourceId = app.vodSourceId ?: return
    val entries by app.graph.vodRepository.observeContinueWatching().collectAsState(initial = emptyList())
    // Indexing a big catalogue (28,000+ films) is too slow for the main thread.
    val cont by androidx.compose.runtime.produceState(emptyList<com.lordoftheepgs.core.ingest.ContinueItem>(), entries, catalog) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { VodBrowser.continueWatching(entries, catalog.movies, app.vodEpisodes) }
    }
    // TiviMate keeps Movies and Shows to categories plus posters; a big row of recent live channels on top
    // pushed the posters off a TV screen, so recent channels stay on the guide.
    VodHomeScreen(
        initialTab = app.vodTab,
        movies = catalog.movies, series = catalog.series,
        movieCategories = catalog.movieCategories, seriesCategories = catalog.seriesCategories,
        continueWatching = cont,
        onMovie = { app.go(Screen.Movie(sourceId, it)) },
        onSeries = { app.go(Screen.SeriesDetails(sourceId, it)) },
        moviePlot = { m -> app.graph.vodRepository.movieInfo(sourceId, m.streamId)?.plot },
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
    val trashed by repo.observeTrashed().collectAsState(initial = emptyList())
    RecordingsScreen(
        recordings = recordings, scheduled = scheduled, rules = rules,
        onPlay = { r -> actions.playFile(r) },
        onDelete = { r -> app.launchDvr { DvrActions.deleteRecording(it, r.id) } },
        onCancelScheduled = { r -> app.launchDvr { DvrActions.cancelScheduled(it, r.id) } },
        onDeleteRule = { rule -> app.launchDvr { DvrActions.deleteRule(it, rule.id) } },
        freeBytes = actions.freeBytes(),
        channelNames = names,
        onBrowseGuide = { app.home() },
        trashed = trashed,
        onRestore = { r -> app.launchDvr { DvrActions.restoreRecording(it, r.id) } },
        onDeleteForever = { r -> app.launchDvr { DvrActions.deleteRecordingForever(it, r.id) } },
        onEmptyTrash = { app.launchDvr { DvrActions.emptyTrash(it) } },
    )
}

@Composable
private fun SportsBody(app: AppState) {
    val teams by app.graph.dvrRepository.observeFavoriteTeams().collectAsState(initial = emptyList())
    val events = remember(app.channels, app.schedules, app.clock, teams) {
        com.lordoftheepgs.core.model.SportsView.events(app.channels, app.schedules.values.flatten(), app.clock, teams)
    }
    com.lordoftheepgs.feature.guide.SportsScreen(
        events = events, now = app.clock, zone = app.displayZone,
        onSelect = { e ->
            if (e.live) app.watch(e.channel, SystemClock.uptimeMillis())
            else app.go(Screen.Details(Browse.details(e.channel, e.airing, app.clock, e.channel.id in app.favorites)))
        },
        onBrowseGuide = { app.home() },
    )
}

@Composable
private fun FollowedBody(app: AppState) {
    val shows by app.graph.dvrRepository.observeFollowed().collectAsState(initial = emptyList())
    val names by app.graph.dvrRepository.observeChannelNames().collectAsState(initial = emptyMap())
    com.lordoftheepgs.feature.dvr.FollowedShowsScreen(
        shows = shows,
        onSetMode = { show, mode -> app.launchDvr { DvrActions.setFollowMode(it, show.key, mode) } },
        onUnfollow = { show -> app.launchDvr { DvrActions.unfollowShow(it, show.key) } },
        channelNames = names,
        onBrowseGuide = { app.home() },
    )
}

/** The channel panel (long OK on the guide, or OK on a channel name), with only the actions this app has. */
@Composable
private fun ChannelMenuHost(app: AppState, c: com.lordoftheepgs.core.model.Channel) {
    val close = { app.channelMenu = null }
    val fav = c.id in app.favorites
    val now = Browse.nowNext(c, app.schedules[c.id].orEmpty(), app.clock).now
    com.lordoftheepgs.feature.guide.ChannelMenu(
        channel = c,
        isFavorite = fav,
        isLocked = false,
        onWatch = { close(); app.watch(c, SystemClock.uptimeMillis()) },
        onFavorite = { app.toggleFavorite(c.id, fav) },
        onDismiss = close,
        onRecord = now?.let { a -> { close(); app.go(Screen.Record(Browse.details(c, a, app.clock, fav))) } },
        onSchedule = { close(); app.go(Screen.ChannelSchedule(c.id)) },
        onInfo = now?.let { a -> { close(); app.go(Screen.Details(Browse.details(c, a, app.clock, fav))) } },
        programmeTitle = now?.title,
        onSearch = { close(); app.go(Screen.Search) },
        onSettings = { close(); app.go(Screen.Settings) },
        onFollow = now?.let { a ->
            {
                close()
                app.launchDvr {
                    DvrActions.followShow(it, a)
                    app.say("Added ${a.title} to My list")
                }
            }
        },
    )
}

@Composable
private fun PhoneSetup(app: AppState) {
    var info by remember { mutableStateOf<Triple<String, String, com.lordoftheepgs.core.pairing.QrMatrix>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        // Everything goes through the humandx.ca relay: the TV runs no server and the QR holds no home address.
        // The phone encrypts the login to this session's key, so the relay only ever sees ciphertext.
        val client = com.lordoftheepgs.core.pairing.RelayClient(userAgent = com.lordoftheepgs.core.ingest.AppIdentity.userAgent)
        val debuggable = (app.context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        while (true) {
            val session = withContext(Dispatchers.Default) { com.lordoftheepgs.core.pairing.RelaySession.create() }
            val opened = withContext(Dispatchers.IO) { runCatching { client.open(session.code) }.getOrDefault(false) }
            if (!opened) {
                problem = "Couldn't reach matriarch.humandx.ca. Check this TV's internet connection. Trying again…"
                delay(5_000)
                continue
            }
            problem = null
            // Debug builds only: the emulator check reads this to play the phone's part.
            if (debuggable) runCatching { java.io.File(app.context.filesDir, "pairing.txt").writeText(session.qrUrl) }
            info = Triple(session.qrUrl, session.displayCode, QrEncoder.encode(session.qrUrl))
            val deadline = SystemClock.elapsedRealtime() + 290_000
            var picked: String? = null
            while (picked == null && SystemClock.elapsedRealtime() < deadline) {
                delay(2_000)
                when (val r = withContext(Dispatchers.IO) { runCatching { client.poll(session.code) }.getOrNull() }) {
                    is com.lordoftheepgs.core.pairing.RelayClient.Poll.Ready -> picked = r.body
                    com.lordoftheepgs.core.pairing.RelayClient.Poll.Expired -> break
                    else -> Unit // waiting, or a passing network blip: keep polling until the code runs out
                }
            }
            val body = picked ?: continue // expired: show a fresh code
            val sub = runCatching { session.open(body) }.getOrNull()
            if (sub == null) {
                problem = "That didn't come through correctly. Scan the new code and try again."
                continue
            }
            val draft = when (val src = sub.source) {
                is PairingSource.Xtream -> SourceDraft(SourceSetup.KIND_XTREAM, "", src.server, src.username, src.password)
                is PairingSource.M3u -> SourceDraft(SourceSetup.KIND_M3U, "", src.url, epgUrls = listOfNotNull(sub.epgUrl))
                is PairingSource.Stalker -> SourceDraft(SourceSetup.KIND_STALKER, "", src.portalUrl, secret = src.mac)
            }
            runCatching { app.addFromPhone(draft) }.onFailure { app.graph.crashLog.record(it) }
            return@LaunchedEffect
        }
    }
    val i = info
    if (i == null) Text(problem ?: "Starting phone setup…", Modifier.padding(48.dp))
    else PhoneSetupScreen(qr = i.third, url = i.first, code = i.second, onCancel = { app.back() }, problem = problem)
}

/** Tells the viewer a newer build is published and where to get it. OK dismisses it for that version. */
@Composable
private fun UpdateNotice(update: com.lordoftheepgs.core.ingest.AppVersion, onDismiss: () -> Unit) {
    val ok = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(update) {
        repeat(12) {
            if (runCatching { ok.requestFocus() }.isSuccess) return@LaunchedEffect
            androidx.compose.runtime.withFrameNanos { }
        }
    }
    com.lordoftheepgs.core.designsystem.GlassDialog(
        title = "An update is available",
        body = "MatriArch TV ${update.versionName} is ready (you have ${BuildConfig.VERSION_NAME}). " +
            "To install it, open ${com.lordoftheepgs.core.ingest.AppUpdate.DOWNLOAD_PAGE} in Downloader on this TV. " +
            "Your playlists and settings are kept.",
    ) {
        com.lordoftheepgs.core.designsystem.LotButton("OK", onClick = onDismiss, primary = true, modifier = Modifier.focusRequester(ok))
    }
}

/**
 * The menu Back opens over the TV Guide, as in TiviMate: the main sections, playlists and setup, restart and
 * exit, with the guide still visible to the right. Right or Back closes it (Back then offers to exit).
 */
@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private fun SideMenu(app: AppState, actions: ActivityActions) {
    // TiviMate's Back panel: the guide's groups open first, focused on the current one; Left reaches the main
    // menu rail, which widens to show its labels while it has focus.
    val groupFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var entered by remember { mutableStateOf(false) }
    var railFocused by remember { mutableStateOf(false) }
    val tvFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(railFocused) { app.sideMenuRail = railFocused }
    val filters = app.guideFilters
    val current = filters.indexOf(app.filter).coerceAtLeast(0)
    val listState = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = (current - 4).coerceAtLeast(0))
    // A request can "succeed" before the list is laid out and leave focus on the guide behind the panel, so
    // keep asking until the panel really holds focus (then Left reaches the rail and widens it).
    LaunchedEffect(Unit) {
        repeat(40) {
            if (entered) return@LaunchedEffect
            runCatching { groupFocus.requestFocus() }
            androidx.compose.runtime.withFrameNanos { }
        }
    }
    fun pick(action: () -> Unit) { app.sideMenu = false; action() }
    Box(Modifier.fillMaxSize().background(LotSurface.Scrim.copy(alpha = 0.15f))) {
        Row(
            Modifier.fillMaxHeight()
                .background(LotSurface.Raised)
                .onFocusChanged { if (it.hasFocus) entered = true else if (entered) app.sideMenu = false }
                // The guide is still composed under the panel; Left from a group must reach the rail, never a
                // guide cell beneath, so focus can't leave the panel by the D-pad (Back and picks close it).
                .focusProperties {
                    @Suppress("DEPRECATION")
                    exit = { androidx.compose.ui.focus.FocusRequester.Cancel }
                }
                .focusGroup(),
        ) {
            // Main menu rail.
            Column(
                Modifier.fillMaxHeight().width(if (railFocused) 260.dp else 76.dp)
                    .background(LotSurface.Surface.copy(alpha = 0.6f))
                    .onFocusChanged { railFocused = it.hasFocus }
                    // A TV screen is about 540 dp tall: the rail scrolls rather than clip at large text sizes.
                    .verticalScroll(androidx.compose.foundation.rememberScrollState())
                    // Inside the TV safe area top and bottom, so the last item never sits in the overscan band.
                    .padding(horizontal = LotSpace.s, vertical = LotSpace.SafeVertical),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val top = buildList<Triple<String, String, () -> Unit>> {
                    add(Triple("\u2315", "Search") { app.go(Screen.Search) })
                    add(Triple("\u25A6", "TV") { app.home() })
                    add(Triple("\u25B6", "Movies") { app.openVod(com.lordoftheepgs.feature.vod.VodTab.Movies) })
                    add(Triple("\u25A3", "Shows") { app.openVod(com.lordoftheepgs.feature.vod.VodTab.Series) })
                    add(Triple("\u25C9", "Recordings") { app.go(Screen.Recordings) })
                    add(Triple("\u2605", "My list") { app.go(Screen.Followed) })
                    add(Triple("\u2699", "Settings") { app.go(Screen.Settings) })
                }
                // Back from the groups lands here on TV; Back again leaves the app.
                LaunchedEffect(app.railFocusRequest) {
                    if (app.railFocusRequest == 0) return@LaunchedEffect
                    repeat(10) { if (runCatching { tvFocus.requestFocus() }.isSuccess) return@LaunchedEffect; androidx.compose.runtime.withFrameNanos { } }
                }
                top.forEach { (glyph, label, action) ->
                    RailItem(glyph, label, railFocused, if (label == "TV") Modifier.focusRequester(tvFocus) else Modifier) { pick(action) }
                }
                androidx.compose.foundation.layout.Spacer(Modifier.height(LotSpace.l))
                if (app.playing != null && !app.sample) RailItem("\u21A9", "Back to video", railFocused) { pick { app.go(Screen.Player) } }
                RailItem("+", "Add playlist", railFocused) { pick { app.addPrefill = null; app.go(Screen.AddPlaylist) } }
                if (!app.sample && app.playlists.isNotEmpty()) RailItem("\u21E5", "Sign out", railFocused) { pick { app.confirmSignOut = true } }
                RailItem("\u21BA", "Start over", railFocused) { pick { app.confirmStartOver = true } }
                RailItem("\u21BB", "Restart app", railFocused) { pick { actions.restart() } }
                RailItem("\u00D7", "Exit", railFocused) { pick { app.askExit() } }
            }
            // The guide's groups.
            androidx.compose.foundation.lazy.LazyColumn(
                Modifier.fillMaxHeight().width(360.dp),
                state = listState,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = LotSpace.l, vertical = LotSpace.xl),
                verticalArrangement = Arrangement.spacedBy(LotSpace.xs),
            ) {
                if (app.sample || app.onlyFreeChannels) item(key = "leave") {
                    SideMenuItem((if (app.sample) "Leave the sample" else "Leave free channels") + "\nAdd my playlist", Modifier.padding(bottom = LotSpace.s), lines = 2) { pick { app.leaveFreeChannels() } }
                }
                items(filters.size, key = { "g$it" }) { i ->
                    val f = filters[i]
                    SideMenuItem(
                        f.label(),
                        if (i == current) Modifier.focusRequester(groupFocus) else Modifier,
                        selected = i == current,
                    ) { pick { app.filter = f; app.home() } }
                }
            }
        }
    }
}

@Composable
private fun RailItem(glyph: String, label: String, expanded: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    androidx.tv.material3.Surface(
        onClick = onClick,
        // The glyph alone says nothing to TalkBack or a test driver, so every item carries its name.
        modifier = modifier.fillMaxWidth().heightIn(min = 32.dp)
            .semantics { contentDescription = label },
        shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(shape = LotShape.Pill),
        colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = LotSurface.TextSecondary,
            focusedContainerColor = Purple.Focused,
            focusedContentColor = LotSurface.OnFocused,
        ),
        scale = androidx.tv.material3.ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = LotSpace.m, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(glyph, style = LotType.BodyStrong, modifier = Modifier.width(28.dp).clearAndSetSemantics { }, maxLines = 1)
            if (expanded) Text(label, style = LotType.BodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SideMenuItem(label: String, modifier: Modifier, selected: Boolean = false, lines: Int = 1, onClick: () -> Unit) {
    androidx.tv.material3.Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(shape = LotShape.Pill),
        colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Purple.Focused.copy(alpha = 0.25f) else Color.Transparent,
            contentColor = if (selected) LotSurface.TextPrimary else LotSurface.TextSecondary,
            focusedContainerColor = Purple.Focused,
            focusedContentColor = LotSurface.OnFocused,
        ),
        scale = androidx.tv.material3.ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = LotSpace.l, vertical = if (lines > 1) LotSpace.s else LotSpace.xs), contentAlignment = Alignment.CenterStart) {
            if (lines > 1 && '\n' in label) {
                // Two separate lines with air between them: the action, then what it leads to.
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    label.split('\n').forEachIndexed { i, line ->
                        Text(line, style = if (i == 0) LotType.BodyStrong else LotType.Label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            } else Text(label, style = LotType.BodyStrong, maxLines = lines, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** While the account's channels load: the plain background and a small spinner, with no sample names. */
@Composable
private fun ChannelsLoading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(LotSpace.m)) {
            com.lordoftheepgs.core.designsystem.Spinner(size = 32.dp)
            Text("Loading your channels", style = LotType.Label, color = Color.White.copy(alpha = 0.7f))
        }
    }
}

/** A key older than this when it reaches the app waited behind other work; acting on it late does more harm. */
private const val STALE_KEY_MS = 700L
