package com.lordoftheepgs.tv

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.media3.session.MediaSession
import com.lordoftheepgs.core.data.BackupManager
import com.lordoftheepgs.core.data.DataGraph
import com.lordoftheepgs.core.designsystem.LotEpgTheme
import com.lordoftheepgs.core.ingest.SettingsCodec
import com.lordoftheepgs.core.model.ChannelId
import com.lordoftheepgs.core.model.Recording
import com.lordoftheepgs.feature.dvr.RecordingScheduler
import com.lordoftheepgs.feature.player.ExternalPlayer
import com.lordoftheepgs.feature.player.FrameRateMatcher
import com.lordoftheepgs.feature.player.MultiviewController
import com.lordoftheepgs.feature.player.PipHelper
import com.lordoftheepgs.feature.player.PlayerEngine
import com.lordoftheepgs.feature.player.TuneState
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity(), ActivityActions {
    private var engine: PlayerEngine? = null
    private var multiview: MultiviewController? = null
    /** Lets the system, the remote's media keys and voice control drive playback. */
    private var mediaSession: MediaSession? = null
    private val scope = MainScope()
    private lateinit var app: AppState
    private lateinit var graph: DataGraph

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        graph = DataGraph.get(this)
        app = AppState(this, graph, scope, getSharedPreferences("lot_settings", MODE_PRIVATE))
        val player = PlayerEngine(this, settings = app.settings) { state: TuneState ->
            app.onTuneState(state)
            if (state is TuneState.Playing && app.settings.autoFrameRate) engine?.let { FrameRateMatcher.apply(this, it.player) }
        }
        engine = player
        mediaSession = runCatching { MediaSession.Builder(this, player.player).build() }.getOrNull()
        multiview = MultiviewController(this)
        app.attach(player, multiview!!)
        setContent {
            val st = app.settings
            LotEpgTheme(accent = st.accent.name, fontScale = st.fontScale, theme = st.theme, custom = st.customColors) {
                androidx.compose.runtime.CompositionLocalProvider(
                    com.lordoftheepgs.feature.guide.LocalLogoPrefs provides com.lordoftheepgs.feature.guide.LogoPrefs(st.showLogos, st.logoStyle),
                ) { NoSuggestions { LotEpgApp(app, this) } }
            }
        }
        // No autofill offers in any field: the app never suggests servers, logins or guides (DS, 10 Dec).
        if (Build.VERSION.SDK_INT >= 26) window.decorView.importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** A reminder notification opens the app on its channel. */
    private fun handleIntent(intent: Intent?) {
        intent?.getStringExtra("open_screen")?.let { if (isDebuggable()) openForCheck(it) }
        if (intent?.getBooleanExtra("test_playlist", false) == true && isDebuggable()) addTestPlaylist()
        if (intent?.getStringExtra("src_kind") != null && isDebuggable()) addTestSource(intent)
        if (intent?.getBooleanExtra("free_channels", false) == true && isDebuggable()) app.addFreeChannels()
        intent?.getStringExtra("font_scale")?.toFloatOrNull()?.let { f ->
            if (isDebuggable()) app.updateSettings(app.settings.copy(fontScale = f))
        }
        intent?.getStringExtra("update_url")?.let { u ->
            if (isDebuggable()) { app.versionUrl = u; scope.launch { app.checkForUpdate(manual = true) } }
        }
        intent?.getStringExtra("theme")?.let { t ->
            if (isDebuggable()) app.updateSettings(app.settings.copy(theme = t, customColors = intent.getStringExtra("custom") ?: app.settings.customColors))
        }
        val picked = intent?.data?.takeIf { it.scheme == "lotg" && it.host == "channel" }?.lastPathSegment
        val id = intent?.getStringExtra("tune_channel_id") ?: picked ?: return
        scope.launch {
            kotlinx.coroutines.delay(800)
            app.channel(ChannelId(id))?.let { app.watch(it, android.os.SystemClock.uptimeMillis()) }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (app.screen == Screen.Player && engine?.player?.isPlaying == true) enterPipQuietly()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        app.inPip = isInPictureInPictureMode
    }

    /** PiP shows the video only: overlays close and the player screen comes forward first. */
    private fun enterPipQuietly(): Boolean {
        if (app.playing == null || app.sample) return false
        app.menuOpen = false
        app.miniGuide = false
        app.channelMenu = null
        if (app.screen != Screen.Player) app.go(Screen.Player)
        return PipHelper.enter(this)
    }

    override fun onStop() {
        super.onStop()
        if (!(Build.VERSION.SDK_INT >= 24 && isInPictureInPictureMode)) {
            app.saveVodProgress()
            engine?.player?.pause()
        }
    }

    override fun onStart() {
        super.onStart()
        if (app.screen == Screen.Player) engine?.player?.play()
    }

    override fun onDestroy() {
        scope.cancel()
        multiview?.release()
        mediaSession?.release()
        mediaSession = null
        engine?.release()
        engine = null
        super.onDestroy()
    }

    // ---- ActivityActions ----

    override fun enterPip() {
        when {
            app.playing == null || app.sample -> app.say("Start a channel first, then use picture-in-picture")
            !enterPipQuietly() -> app.say("Picture-in-picture isn't available on this device")
        }
    }

    override fun openExternal() {
        val url = app.currentUrl ?: return app.say("Nothing is playing")
        val title = app.channel(app.playing)?.name ?: "Video"
        engine?.player?.pause()
        if (!ExternalPlayer.open(this, url, title, app.settings.externalPlayerPackage)) app.say("No video player app found")
    }

    override fun playFile(recording: Recording) = app.playRecording(recording)

    override fun freeBytes(): Long? = runCatching { (getExternalFilesDir(null) ?: filesDir).usableSpace }.getOrNull()

    override fun backup() {
        scope.launch {
            val file = BackupManager.defaultFile(this@MainActivity)
            val r = runCatching { graph.backupManager.export(file, SettingsCodec.encode(app.settings), includeSecrets = false) }.getOrNull()
            app.say(r?.let { "Backup saved: ${it.sources} playlist(s), ${it.rules} rule(s), ${it.favorites} favorite(s)" } ?: "Couldn't save the backup")
        }
    }

    override fun restore() {
        scope.launch {
            val file = BackupManager.defaultFile(this@MainActivity)
            if (!file.exists()) return@launch app.say("No backup found on this device")
            val r = runCatching { graph.backupManager.import(file) }.getOrNull() ?: return@launch app.say("Couldn't read the backup")
            r.settingsJson?.let(SettingsCodec::decode)?.let { app.updateSettings(it) }
            app.say("Restored ${r.sourcesAdded} playlist(s), ${r.rulesAdded} rule(s), ${r.favoritesAdded} favorite(s)")
            if (r.sourcesAdded > 0) app.updateEpg(null)
        }
    }

    override fun checkForUpdate() {
        scope.launch { app.checkForUpdate(manual = true) }
    }

    override fun openCrashLog() = app.showCrashReport()

    /**
     * Debug builds only: adds the M3U and XMLTV files the emulator check copied into this app's own
     * files folder, so live playback, the guide preview, PiP and multiview can be photographed.
     */
    private fun addTestPlaylist() {
        val m3u = java.io.File(filesDir, "test.m3u")
        val xml = java.io.File(filesDir, "test.xml")
        if (!m3u.exists()) return app.say("No test playlist on this device")
        app.addDraft(
            com.lordoftheepgs.core.data.SourceDraft(
                com.lordoftheepgs.core.ingest.SourceSetup.KIND_M3U, "Test streams", "file://" + m3u.absolutePath,
                epgUrls = if (xml.exists()) listOf("file://" + xml.absolutePath) else emptyList(),
            ),
        )
    }

    /**
     * Debug builds only: adds a source through the same path as the Add playlist form, so the
     * emulator check can prove each kind end to end against its fake provider.
     */
    private fun addTestSource(intent: Intent) {
        val name = intent.getStringExtra("src_name") ?: "Test"
        val url = intent.getStringExtra("src_url").orEmpty()
        val form = when (intent.getStringExtra("src_kind")) {
            "xtream" -> com.lordoftheepgs.feature.onboarding.PlaylistForm.Xtream(name, url, intent.getStringExtra("src_user").orEmpty(), intent.getStringExtra("src_pass").orEmpty())
            "stalker" -> com.lordoftheepgs.feature.onboarding.PlaylistForm.Stalker(name, url, intent.getStringExtra("src_mac").orEmpty())
            "local" -> com.lordoftheepgs.feature.onboarding.PlaylistForm.LocalFile(name, java.io.File(getExternalFilesDir(null), url).absolutePath)
            else -> com.lordoftheepgs.feature.onboarding.PlaylistForm.M3u(name, url, intent.getStringExtra("src_epg").orEmpty())
        }
        app.addPlaylist(form)
    }

    private fun isDebuggable() = (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0

    /** Debug builds only: jumps straight to a screen so the emulator check can photograph it. */
    private fun openForCheck(name: String) {
        app.sideMenu = false; app.miniGuide = false; app.menuOpen = false
        if (name == "phone_setup") { app.go(Screen.PhoneSetup); return }
        if (name == "add_playlist_real") { app.addPrefill = null; app.go(Screen.AddPlaylist); return }
        if (name == "vod") { app.openVod(); return }
        app.lookAround()
        val sample = com.lordoftheepgs.core.testing.Fixtures
        val details = { airing: com.lordoftheepgs.core.model.Airing ->
            com.lordoftheepgs.core.model.Browse.details(sample.harbourNews, airing, sample.now, false)
        }
        app.screen = when (name) {
            "first_run" -> Screen.FirstRun
            "now_next" -> Screen.NowNext
            "search" -> Screen.Search
            "settings" -> Screen.Settings
            "add_playlist" -> Screen.AddPlaylist
            "recordings" -> Screen.Recordings
            "reminders" -> Screen.Reminders
            "vod" -> Screen.Vod
            "rules" -> Screen.Rules
            "details_live" -> Screen.Details(details(sample.harbourTonight))
            "details_next" -> Screen.Details(details(sample.weatherDesk))
            "record" -> Screen.Record(details(sample.harbourTonight))
            "pin" -> Screen.Pin {}
            "exit" -> Screen.ExitConfirm
            "sports" -> Screen.Sports
            "followed" -> Screen.Followed
            "schedule" -> Screen.ChannelSchedule(sample.harbourNews.id)
            else -> Screen.Guide
        }
    }

    override fun exit() = finish()

    /** Starts the app afresh: a new task with a new process, as if opened from the home screen. */
    override fun restart() {
        val launch = packageManager.getLeanbackLaunchIntentForPackage(packageName) ?: packageManager.getLaunchIntentForPackage(packageName) ?: return
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        startActivity(launch)
        finishAffinity()
        Runtime.getRuntime().exit(0)
    }

    override fun storageRoots() = com.lordoftheepgs.feature.onboarding.StorageRoots.list(this)

    @Suppress("unused")
    private fun exactAlarmsAllowed() = RecordingScheduler.canScheduleExact(this)
}

/**
 * Every text field in the app asks the keyboard for no suggestions and no learning, so the TV's keyboard never
 * offers server addresses or logins typed elsewhere, and doesn't remember the ones typed here.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@androidx.compose.runtime.Composable
private fun NoSuggestions(content: @androidx.compose.runtime.Composable () -> Unit) {
    val interceptor = androidx.compose.runtime.remember {
        androidx.compose.ui.platform.PlatformTextInputInterceptor { request, next ->
            next.startInputMethod(object : androidx.compose.ui.platform.PlatformTextInputMethodRequest {
                override fun createInputConnection(outAttributes: android.view.inputmethod.EditorInfo): android.view.inputmethod.InputConnection {
                    val connection = request.createInputConnection(outAttributes)
                    outAttributes.imeOptions = outAttributes.imeOptions or android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                    if (outAttributes.inputType and android.text.InputType.TYPE_MASK_CLASS == android.text.InputType.TYPE_CLASS_TEXT) {
                        outAttributes.inputType = outAttributes.inputType or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                    }
                    return connection
                }
            })
        }
    }
    androidx.compose.ui.platform.InterceptPlatformTextInput(interceptor, content)
}
