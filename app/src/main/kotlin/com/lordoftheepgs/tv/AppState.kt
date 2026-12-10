package com.lordoftheepgs.tv

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lordoftheepgs.core.data.DataGraph
import com.lordoftheepgs.core.data.GuideSnapshot
import com.lordoftheepgs.core.data.SourceDraft
import com.lordoftheepgs.core.data.SourceSummary
import com.lordoftheepgs.core.data.SyncScheduler
import com.lordoftheepgs.core.data.VerifyResult
import com.lordoftheepgs.core.ingest.CatchupResult
import com.lordoftheepgs.core.ingest.SettingsCodec
import com.lordoftheepgs.core.ingest.SourceSetup
import com.lordoftheepgs.core.ingest.VodCatalog
import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.AppSettings
import com.lordoftheepgs.core.model.Browse
import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ChannelFilter
import com.lordoftheepgs.core.model.ChannelId
import com.lordoftheepgs.core.model.ChannelNavigator
import com.lordoftheepgs.core.model.NumberEntry
import com.lordoftheepgs.core.model.ProgrammeDetails
import com.lordoftheepgs.core.model.SleepTimer
import com.lordoftheepgs.core.testing.Fixtures
import com.lordoftheepgs.feature.dvr.DvrActions
import com.lordoftheepgs.feature.dvr.DvrBoot
import com.lordoftheepgs.feature.onboarding.PlaylistForm
import com.lordoftheepgs.feature.player.MultiviewController
import com.lordoftheepgs.feature.player.PlayerEngine
import com.lordoftheepgs.feature.player.TuneState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

sealed interface Screen {
    data object FirstRun : Screen
    data object Guide : Screen
    data object NowNext : Screen
    data object Search : Screen
    data object Player : Screen
    data class Details(val details: ProgrammeDetails) : Screen
    data class Record(val details: ProgrammeDetails) : Screen
    data object AddPlaylist : Screen
    data object PhoneSetup : Screen
    data object Settings : Screen
    data object Rules : Screen
    data object Wizard : Screen
    data object Vod : Screen
    data class Movie(val sourceId: String, val movie: com.lordoftheepgs.core.ingest.VodStream) : Screen
    data class SeriesDetails(val sourceId: String, val series: com.lordoftheepgs.core.ingest.Series) : Screen
    data object Recordings : Screen
    data object Reminders : Screen
    data object Sports : Screen
    data object Followed : Screen
    data class ChannelSchedule(val channelId: ChannelId) : Screen
    data object Multiview : Screen
    data object Channels : Screen
    data class EditPlaylist(val sourceId: String) : Screen
    data object ExitConfirm : Screen
    data class Pin(val then: () -> Unit) : Screen
}

/** Screen state and actions for the whole app. Browsing never tunes; only Select and channel keys do. */
class AppState(
    val context: Context,
    val graph: DataGraph,
    private val scope: CoroutineScope,
    private val prefs: SharedPreferences,
) {
    val store = graph.guideStore
    var screen: Screen by mutableStateOf(Screen.Guide)
    private var backStack = ArrayDeque<Screen>()
    var filter: ChannelFilter by mutableStateOf(ChannelFilter.All)
    var snapshot: GuideSnapshot? by mutableStateOf(null)
    var playlists: List<SourceSummary> by mutableStateOf(emptyList())
    var tune: TuneState by mutableStateOf(TuneState.Idle)
    var bannerUntil: Long by mutableStateOf(0L)
    /** True while the activity is a picture-in-picture window: only the video is drawn. */
    var inPip: Boolean by mutableStateOf(false)
    var now: Instant by mutableStateOf(Instant.now())
    var toast: String? by mutableStateOf(null)
    var busy: String? by mutableStateOf(null)

    /** A newer published build the viewer hasn't dismissed yet; shown as a notice. */
    var updateNotice: com.lordoftheepgs.core.ingest.AppVersion? by mutableStateOf(null)

    /** Where to read version.json. Debug builds can point it at the emulator's fake provider. */
    var versionUrl: String = com.lordoftheepgs.core.ingest.AppUpdate.VERSION_URL

    /**
     * Reads version.json and raises the update notice when a newer build is published. Automatic checks
     * run at most once a day and respect a dismissed version; a manual check always reports back.
     */
    suspend fun checkForUpdate(manual: Boolean) {
        val checker = graph.updateChecker
        val nowMs = System.currentTimeMillis()
        if (!manual && !checker.due(nowMs)) return
        val published = checker.published(versionUrl)
        if (published != null || !manual) checker.markChecked(nowMs)
        val installed = BuildConfig.VERSION_CODE.toLong()
        val dismissed = if (manual) null else checker.dismissedCode()
        val notice = com.lordoftheepgs.core.ingest.AppUpdate.noticeFor(published, installed, dismissed)
        if (notice != null) updateNotice = notice
        else if (manual) say(if (published == null) "Couldn't check for updates. Check your connection." else "You have the latest version (${BuildConfig.VERSION_NAME})")
    }

    fun dismissUpdate() {
        val n = updateNotice ?: return
        updateNotice = null
        // The notice's button held focus; hand it back to the guide grid, not the filter chips above it.
        guideRefocus++
        scope.launch { graph.updateChecker.dismiss(n.versionCode) }
    }
    var addError: String? by mutableStateOf(null)
    /** Details sent from the phone that didn't work, so the Add playlist form can show them for fixing with the remote. */
    var addPrefill: com.lordoftheepgs.feature.onboarding.PlaylistForm? by mutableStateOf(null)
    var menuOpen: Boolean by mutableStateOf(false)
    var catchupPlaying: Boolean by mutableStateOf(false)
    /** Live video paused because Movies and Shows opened; resumed on the way back to the guide or player. */
    var pausedForVod = false
    var sleepTimer: SleepTimer? by mutableStateOf(null)
    /** Multiview slot waiting for a channel pick, if any. */
    var pickTile: Int? by mutableStateOf(null)
    /** The URL now playing, for "Open in external player". Never logged. */
    var currentUrl: String? = null
        private set
    val numberEntry = NumberEntry()
    var typedDigits: String by mutableStateOf("")
    val zone: ZoneId = ZoneId.systemDefault()

    var settings: AppSettings by mutableStateOf(
        prefs.getString(KEY_SETTINGS, null)?.let(SettingsCodec::decode) ?: AppSettings(),
    )
        private set

    init { filter = settings.defaultView.toFilter() }

    // VOD
    var vodSourceId: String? by mutableStateOf(null)
    var vodCatalog: VodCatalog? by mutableStateOf(null)
    var vodEpisodes = HashMap<Long, com.lordoftheepgs.core.ingest.EpisodeRef>()

    private var engine: PlayerEngine? = null
    var multiview: MultiviewController? = null
        private set
    private var sampleChannel: ChannelId? by mutableStateOf(Fixtures.harbourNews.id)
    private var restored = false
    private var lastPlanKey: Int = 0

    var miniGuide: Boolean by mutableStateOf(false)

    fun retry() { val id = (tune as? TuneState.Failed)?.channelId ?: return; tune = TuneState.Idle; channel(id)?.let { tune(it, android.os.SystemClock.uptimeMillis()) } }
    fun stats() = engine?.stats()

    /** The audio and subtitle picker opened from the player's menu bar. */
    var trackPicker by mutableStateOf(false)

    /** Channel whose menu (watch, record, favourite, schedule) is open over the guide. */
    var channelMenu: ChannelId? by mutableStateOf(null)

    /** A crash report the viewer is looking at (redacted stack trace), or null. */
    var crashReport: String? by mutableStateOf(null)

    fun showCrashReport() {
        val entry = graph.crashLog.lastEntry()
        if (entry == null) say("No problems recorded") else crashReport = entry
    }

    fun sendCrashReport() {
        val entry = crashReport ?: return
        crashReport = null
        graph.crashLog.clearPending()
        scope.launch {
            val report = "MatriArch TV ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}), Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}), ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n\n$entry"
            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { graph.crashLog.send(report, com.lordoftheepgs.core.ingest.AppIdentity.userAgent) }
            say(if (ok) "Report sent. Thank you." else "Couldn't send the report. Check your connection and try again from Settings, About.")
        }
    }

    fun closeCrashReport() { crashReport = null; graph.crashLog.clearPending() }

    /** The side menu Back opens over the TV Guide (as in TiviMate). */
    var sideMenu: Boolean by mutableStateOf(false)

    /** Asking "Start over?" before every playlist is removed. */
    var confirmStartOver: Boolean by mutableStateOf(false)
    var captionsEvent: com.lordoftheepgs.feature.player.CaptionsToastEvent? by mutableStateOf(null)

    /** CC key or the player menu: flips captions, remembers the choice and shows a short toast. */
    fun toggleCaptions() {
        val e = engine ?: return
        val on = e.toggleCaptions(settings.captionLanguage)
        updateSettings(settings.copy(captionsOn = on))
        captionsEvent = com.lordoftheepgs.feature.player.CaptionsToastEvent(on, System.nanoTime())
    }

    val describedAudio: Boolean get() = engine?.hasDescribedAudio == true

    fun attach(engine: PlayerEngine, multiview: MultiviewController) {
        this.engine = engine
        engine.applyPlayback(settings)
        this.multiview = multiview
    }

    val exoPlayer get() = engine?.player

    /** True until the first playlist has channels. Features that need a real stream stay off. */
    val sample: Boolean get() = snapshot?.channels.isNullOrEmpty()

    /**
     * The look-around lineup is shown only when it was asked for (the emulator check's screen jumps). It never
     * stands in while a real playlist loads: DS saw it flash on every start and it has nothing to do with them.
     */
    var sampleChosen: Boolean by mutableStateOf(prefs.getBoolean(KEY_SAMPLE_OK, false))
        private set
    private fun setSampleOk(on: Boolean) { sampleChosen = on; prefs.edit().putBoolean(KEY_SAMPLE_OK, on).apply() }
    val showSample: Boolean get() = sample && sampleChosen
    /** No channels yet and no sample asked for: the guide shows a quiet loading state, never made-up names. */
    val loadingChannels: Boolean get() = sample && !sampleChosen

    val channels: List<Channel> get() = if (showSample) Fixtures.lineup else snapshot?.channels.orEmpty()
    val schedules: Map<ChannelId, List<Airing>>
        get() {
            val base = if (showSample) Fixtures.schedules() else snapshot?.schedules.orEmpty()
            val v = shortEpgVersion
            if (shortEpg.isEmpty()) return base
            val cachedFor = mergedFor
            if (cachedFor != null && cachedFor.first === base && cachedFor.second == v) return merged
            // Short-guide listings only fill channels the full guide left empty.
            merged = HashMap(base).apply { shortEpg.forEach { (id, list) -> if (this[id].isNullOrEmpty()) put(id, list) } }
            mergedFor = base to v
            return merged
        }

    // ---- Short guide fallback (an Xtream source whose xmltv.php failed) ----
    private val shortEpg = HashMap<ChannelId, List<Airing>>()
    private var shortEpgVersion by mutableStateOf(0)
    private var merged: Map<ChannelId, List<Airing>> = emptyMap()
    private var mergedFor: Pair<Map<ChannelId, List<Airing>>, Int>? = null
    private val shortAsked = HashMap<ChannelId, Long>()

    /** Asks the provider's per-channel guide for [ids] that have no listings (at most once a minute each). */
    fun wantShortEpg(ids: List<ChannelId>) {
        if (sample) return
        // Listings still loading at launch: they're probably there, so don't ask the provider yet.
        if (snapshot?.listingsLoaded != true) return
        val base = snapshot?.schedules.orEmpty()
        val nowMs = System.currentTimeMillis()
        ids.forEach { id ->
            if (!base[id].isNullOrEmpty()) return@forEach
            val last = shortAsked[id]
            if (last != null && nowMs - last < 60_000) return@forEach
            shortAsked[id] = nowMs
            scope.launch {
                val list = runCatching { graph.shortEpgRepository.listings(id) }.getOrNull()
                if (!list.isNullOrEmpty() && shortEpg[id] != list) { shortEpg[id] = list; shortEpgVersion++ }
            }
        }
    }
    val favorites: List<ChannelId> get() = snapshot?.favorites.orEmpty()
    val recents: List<ChannelId> get() = snapshot?.recents.orEmpty()
    val clock: Instant get() = if (showSample) Fixtures.now else now
    val displayZone: ZoneId get() = if (showSample) Fixtures.toronto else zone

    /**
     * Guide rows after the view filter, with SD/HD/4K variants folded into one row, plus the guide's views and a
     * channel index. With DS's 33,000 channels this work took seconds on the main thread on every lineup or view
     * change (a guide refresh writes in batches, so it ran again and again) and Android killed the app for not
     * responding. It is now built on a background thread whenever its inputs change, and the screens keep
     * showing the previous result until the new one is ready, so a change lands in one paint.
     */
    private class RowInputs(
        val channels: List<Channel>, val favorites: List<ChannelId>, val recents: List<ChannelId>,
        val filter: ChannelFilter, val hide: Boolean, val fold: Boolean,
    ) {
        // Identity for the big lists: comparing 33,000 channels element by element on every read would undo the point.
        override fun equals(other: Any?) = other is RowInputs && other.channels === channels && other.favorites === favorites &&
            other.recents === recents && other.filter == filter && other.hide == hide && other.fold == fold
        override fun hashCode() = System.identityHashCode(channels) * 31 + filter.hashCode()
    }

    private class RowModel(
        val inputs: RowInputs,
        val rows: List<com.lordoftheepgs.core.model.CollapsedChannel>,
        val visible: List<Channel>,
        /** Any channel id (variants included) to the id of the guide row that shows it. */
        val rowOf: Map<ChannelId, ChannelId>,
        /** Row id to its position in [visible]. */
        val position: Map<ChannelId, Int>,
    )

    private class LineupModel(val channels: List<Channel>, val favorites: List<ChannelId>, val byId: Map<ChannelId, Channel>, val filters: List<ChannelFilter>)

    private var rowModel: RowModel? by mutableStateOf(null)
    private var lineupModel: LineupModel? by mutableStateOf(null)

    init {
        scope.launch {
            androidx.compose.runtime.snapshotFlow {
                RowInputs(channels, favorites, recents, filter, settings.hideAdultContent, settings.collapseQualityVariants)
            }.collectLatest { inp ->
                val built = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    val rows = com.lordoftheepgs.core.model.QualityVariants.visible(
                        Browse.apply(inp.filter, inp.channels, inp.favorites, inp.recents).filterNot { inp.hide && isAdult(it) },
                        inp.fold,
                    )
                    val visible = rows.map { it.row }
                    val rowOf = HashMap<ChannelId, ChannelId>(rows.size * 2)
                    rows.forEach { r -> r.variants.forEach { v -> rowOf[v.channel.id] = r.primary.id } }
                    val position = HashMap<ChannelId, Int>(visible.size * 2)
                    visible.forEachIndexed { i, c -> position[c.id] = i }
                    RowModel(inp, rows, visible, rowOf, position)
                }
                rowModel = built
            }
        }
        scope.launch {
            androidx.compose.runtime.snapshotFlow { channels to favorites.isEmpty() }
                .collectLatest { (ch, noFavs) ->
                    val favs = favorites
                    val built = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                        LineupModel(ch, favs, ch.associateBy { it.id }, Browse.filters(ch, favorites = if (noFavs) emptyList() else favs))
                    }
                    lineupModel = built
                }
        }
    }

    val visibleRows: List<com.lordoftheepgs.core.model.CollapsedChannel> get() = rowModel?.rows ?: emptyList()

    /** True while the rows on screen are from the previous view or lineup (the new ones are being built). */
    val rowsPending: Boolean get() = rowModel?.inputs != RowInputs(channels, favorites, recents, filter, settings.hideAdultContent, settings.collapseQualityVariants)

    private fun channelIndex(): Map<ChannelId, Channel>? = lineupModel?.takeIf { it.channels === channels }?.byId

    /** The guide's views (All, Favorites, the playlist's groups), worked out off the main thread once per lineup. */
    val guideFilters: List<ChannelFilter> get() = lineupModel?.filters ?: listOf(ChannelFilter.All)

    val visibleChannels: List<Channel> get() = rowModel?.visible ?: emptyList()

    /** Position of a guide row in [visibleChannels], without scanning the list. */
    fun rowPosition(id: ChannelId?): Int = id?.let { rowModel?.position?.get(it) } ?: -1

    /** The guide row of whatever is playing, so a playing HD variant still highlights its folded row. */
    val playingRow: ChannelId? get() { val p = playing ?: return null; return rowModel?.rowOf?.get(p) ?: p }

    // Reading [tune] subscribes callers (the top bar, the guide's playing marker) to every channel change.
    val playing: ChannelId? get() = if (showSample) sampleChannel else if (sample) null else { tune; engine?.arbiter?.playing }

    // ---- navigation ----

    fun go(to: Screen) {
        if (to == screen) return
        if (screen !is Screen.Pin) backStack.addLast(screen)
        if (backStack.size > 20) backStack.removeFirst()
        // Live video has nowhere to show on Movies and Shows; pause it rather than keep a stream loading behind
        // the posters (on 32-bit boxes that ran the process out of address space). Tuning again resumes it.
        if (to == Screen.Vod || to is Screen.Movie || to is Screen.SeriesDetails) {
            runCatching { val p = exoPlayer; if (!catchupPlaying && p != null && p.isPlaying) { p.pause(); pausedForVod = true } }
        }
        screen = to
    }

    /** Returns false when there's nowhere to go back to. */
    fun back(): Boolean {
        menuOpen = false
        val prev = backStack.removeLastOrNull() ?: return if (screen != Screen.Guide && screen != Screen.FirstRun) {
            screen = Screen.Guide; true
        } else false
        screen = prev
        return true
    }

    fun home() { backStack.clear(); screen = Screen.Guide }

    // ---- data ----

    fun onSnapshot(s: GuideSnapshot) {
        snapshot = s
        // Real channels: the sample is gone for good, so a relaunch never shows it while they load.
        if (s.channels.isNotEmpty() && sampleChosen) setSampleOk(false)
        if (s.channels.isNotEmpty() && screen == Screen.FirstRun) screen = Screen.Guide
        val lineup = s.channels
        com.lordoftheepgs.feature.vod.GlobalSearchProvider.source = { q ->
            Browse.searchChannels(q, lineup).take(10).map { c ->
                com.lordoftheepgs.feature.vod.SearchHit(
                    id = c.id.value,
                    title = c.name,
                    subtitle = c.displayNumber?.let { "Channel $it" },
                    intentData = "lotg://channel/" + android.net.Uri.encode(c.id.value),
                )
            }
        }
        // Re-plan recordings and reminders when the guide changes.
        val key = s.schedules.values.sumOf { it.size } * 31 + s.channels.size
        if (key != lastPlanKey && s.channels.isNotEmpty()) { lastPlanKey = key; DvrBoot.reschedule(context) }
        // A new lineup after Start over or Sign out previews its first channel again.
        if (s.channels.isEmpty()) { restored = false; return }
        if (restored) return
        restored = true
        scope.launch {
            // First run with a new playlist: no last channel yet, so preview the first channel, as TiviMate does.
            // The last channel can belong to a playlist whose channels arrive a moment later: wait for it briefly
            // rather than opening on the first channel in the list.
            val saved = store.lastChannel()
            if (saved != null && channel(saved) == null) {
                kotlinx.coroutines.withTimeoutOrNull(8_000) { while (channel(saved) == null) kotlinx.coroutines.delay(250) }
            }
            val id = saved?.takeIf { channel(it) != null && !locked(channel(it)!!) }
                ?: channels.firstOrNull { !locked(it) }?.id ?: run { launching = false; return@launch }
            if (playing != null) { launching = false; return@launch }
            if (settings.openOn == com.lordoftheepgs.core.model.OpenOn.LastChannel && launching && screen == Screen.Guide && !sideMenu) {
                // TiviMate: open straight into the last channel, full screen, with the info banner.
                channel(id)?.let { launchTuneId = it.id; tune(it, android.os.SystemClock.uptimeMillis(), record = false); screen = Screen.Player }
                launching = false
            } else if (settings.guidePreview && playing == null) {
                // Like TiviMate, the guide opens with the last channel already playing in the preview.
                channel(id)?.takeIf { !locked(it) }?.let { tune(it, 0L, record = false) }
            }
            launching = false
        }
    }

    fun onPlaylists(list: List<SourceSummary>) {
        val hadAny = playlists.isNotEmpty()
        playlists = list
        // Removing the last playlist (from Settings or Sign out) goes back to the welcome screen.
        if (list.isEmpty() && hadAny && screen != Screen.FirstRun && screen != Screen.AddPlaylist && screen != Screen.PhoneSetup) {
            setSampleOk(false)
            runCatching { exoPlayer?.stop() }
            backStack.clear()
            screen = Screen.FirstRun
            return
        }
        if (list.isEmpty() && !sampleChosen && screen == Screen.Guide) screen = Screen.FirstRun
        if (list.isEmpty()) launching = false
    }

    /** Removes every playlist and its guide, then shows the welcome screen, as on first launch. */
    fun startOver() {
        confirmStartOver = false
        sideMenu = false
        scope.launch {
            runCatching { graph.sourceRepository.observeSources().first().forEach { graph.sourceRepository.remove(it.id) } }
                .onFailure { graph.crashLog.record(it) }
            setSampleOk(false)
            runCatching { exoPlayer?.stop() }
            backStack.clear()
            screen = Screen.FirstRun
            say("All playlists removed")
        }
    }

    /** When the Back panel last closed (uptime ms), so a second Back can ask to exit. */
    var panelClosedAt = 0L
    /** Bumped when the Back panel closes, so the guide puts focus back on the cell it left. */
    var guideRefocus by mutableStateOf(0)

    /** The "Sign out" dialog from the Back menu: pick a playlist to remove with its saved login. */
    var confirmSignOut by mutableStateOf(false)

    fun signOut(sourceId: String) {
        confirmSignOut = false
        sideMenu = false
        scope.launch {
            val name = playlists.firstOrNull { it.id == sourceId }?.name ?: "playlist"
            runCatching { graph.sourceRepository.remove(sourceId) }.onFailure { graph.crashLog.record(it) }
            val left = runCatching { graph.sourceRepository.observeSources().first() }.getOrDefault(emptyList())
            if (left.isEmpty()) {
                setSampleOk(false)
                runCatching { exoPlayer?.stop() }
                backStack.clear()
                screen = Screen.FirstRun
            }
            say("Signed out of $name. Its login is removed from this TV.")
        }
    }

    fun lookAround() { if (playlists.isEmpty()) setSampleOk(true); home() }

    fun updateSettings(s: AppSettings) {
        val refreshChanged = s.refreshIntervalHours != settings.refreshIntervalHours
        settings = s
        engine?.applyPlayback(s)
        prefs.edit().putString(KEY_SETTINGS, SettingsCodec.encode(s)).apply()
        if (refreshChanged) SyncScheduler.schedule(context, interval = java.time.Duration.ofHours(s.refreshIntervalHours.toLong()))
    }

    fun say(message: String) { toast = message }

    // ---- playlists ----

    fun addPlaylist(form: PlaylistForm) {
        val draft = when (form) {
            is PlaylistForm.Xtream -> SourceDraft(SourceSetup.KIND_XTREAM, form.name, form.serverUrl.trim(), form.username.trim(), form.password)
            is PlaylistForm.M3u -> SourceDraft(SourceSetup.KIND_M3U, form.name, form.playlistUrl.trim(), epgUrls = listOfNotNull(form.epgUrl.trim().ifEmpty { null }))
            is PlaylistForm.Stalker -> SourceDraft(SourceSetup.KIND_STALKER, form.name, form.portalUrl.trim(), secret = form.mac.trim().uppercase())
            is PlaylistForm.LocalFile -> {
                val copy = runCatching { com.lordoftheepgs.feature.onboarding.LocalPlaylists.import(context, java.io.File(form.path)) }.getOrNull()
                    ?: return run { addError = "Couldn't read that file." }
                SourceDraft(SourceSetup.KIND_M3U, form.name, "file://" + copy.absolutePath)
            }
        }
        addDraft(draft)
    }

    /**
     * Details sent from the phone. If they don't work, the Add playlist form opens with them filled
     * in and the reason shown, so they can be fixed with the remote instead of starting over.
     */
    fun addFromPhone(draft: SourceDraft) {
        addDraft(draft) {
            addPrefill = when (draft.kind) {
                SourceSetup.KIND_XTREAM -> com.lordoftheepgs.feature.onboarding.PlaylistForm.Xtream(draft.name, draft.serverUrl, draft.username.orEmpty(), draft.secret.orEmpty())
                SourceSetup.KIND_STALKER -> com.lordoftheepgs.feature.onboarding.PlaylistForm.Stalker(draft.name, draft.serverUrl, draft.secret.orEmpty())
                else -> com.lordoftheepgs.feature.onboarding.PlaylistForm.M3u(draft.name, draft.serverUrl, draft.epgUrls.firstOrNull().orEmpty())
            }
            if (screen == Screen.PhoneSetup) screen = Screen.AddPlaylist else go(Screen.AddPlaylist)
        }
    }

    /**
     * Adds the bundled free channels: streams their owners publish for free viewing, with listings
     * from public guides. A copy of the list is kept in the app so later updates can refresh it.
     */
    fun addFreeChannels() {
        // Free channels stream from the internet; say so plainly instead of adding a lineup that can't play.
        if (!online()) return say("This TV is offline. Connect it to the internet to watch free channels.")
        val copy = runCatching {
            val dir = java.io.File(context.filesDir, "playlists").also { it.mkdirs() }
            java.io.File(dir, "free-channels.m3u").also { out ->
                context.assets.open("free-channels.m3u").use { input -> out.outputStream().use { input.copyTo(it) } }
            }
        }.getOrNull() ?: return say("Couldn't open the free channels list")
        addDraft(SourceDraft(SourceSetup.KIND_M3U, "Free channels", "file://" + copy.absolutePath))
    }

    private fun isFreeChannels(url: String) = url.endsWith("/playlists/free-channels.m3u")

    private suspend fun removeFreeChannels() = runCatching {
        val free = java.io.File(java.io.File(context.filesDir, "playlists"), "free-channels.m3u").absolutePath
        graph.sourceRepository.observeSources().first()
            .filter { it.kind == SourceSetup.KIND_M3U && (it.name == "Free channels" || it.host.contains("free-channels")) }
            .forEach { graph.sourceRepository.remove(it.id) }
        free
    }.onFailure { graph.crashLog.record(it) }

    /** Side menu: drop the free channels (or the sample) and go back to the welcome screen to add a playlist. */
    fun leaveFreeChannels() {
        sideMenu = false
        scope.launch {
            removeFreeChannels()
            setSampleOk(false)
            runCatching { exoPlayer?.stop() }
            val others = runCatching { graph.sourceRepository.observeSources().first() }.getOrDefault(emptyList())
            backStack.clear()
            screen = if (others.isEmpty()) Screen.FirstRun else Screen.Guide
        }
    }

    /** True while the free channels are the only playlist. */
    val onlyFreeChannels: Boolean get() = playlists.isNotEmpty() && playlists.all { it.name == "Free channels" && it.kind == SourceSetup.KIND_M3U }

    private fun online(): Boolean = runCatching {
        val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)

    fun addDraft(input: SourceDraft, onProblem: () -> Unit = {}) {
        val draft = if (input.name.isNotBlank()) input else input.copy(
            name = com.lordoftheepgs.feature.onboarding.PlaylistNames.suggest(
                when (input.kind) {
                    com.lordoftheepgs.core.ingest.SourceSetup.KIND_XTREAM -> "Xtream"
                    com.lordoftheepgs.core.ingest.SourceSetup.KIND_STALKER -> "Stalker"
                    else -> "M3U"
                },
                input.serverUrl,
            ),
        )
        addError = null
        busy = "Checking your login…"
        scope.launch {
            try {
                // A server that never answers shouldn't leave "Checking your login…" up forever.
                // The network call itself can't be interrupted, so wait on it with a time limit and let it finish unseen.
                suspend fun check(d: SourceDraft, limitMs: Long): VerifyResult {
                    val pending = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.SupervisorJob()).async { graph.sourceRepository.verify(d) }
                    return kotlinx.coroutines.withTimeoutOrNull(limitMs) { pending.await() }
                        ?: VerifyResult.Unreachable(VerifyResult.Reason.Timeout)
                }
                // An address typed without http:// or https://: try https first (many servers are https only),
                // then plain http, each with its own time limit, and keep whichever answered.
                val typed = draft.serverUrl.trim()
                // Only a remote address with no scheme at all; file://, content:// and asset links are left alone.
                val bare = !typed.contains("://") && !typed.startsWith("/")
                var used = draft
                var checked: VerifyResult
                if (bare) {
                    used = draft.copy(serverUrl = "https://$typed")
                    busy = "Checking your login (secure)…"
                    checked = check(used, 20_000)
                    if (checked is VerifyResult.Unreachable) {
                        used = draft.copy(serverUrl = "http://$typed")
                        busy = "Checking your login…"
                        checked = check(used, 25_000)
                    }
                } else {
                    checked = check(draft, 45_000)
                }
                when (val result = checked) {
                    VerifyResult.Ok -> {
                        val id = graph.sourceRepository.add(used)
                        // The free channels are a stand-in until the viewer has their own: once a real playlist
                        // is in, the demo goes, channels, groups and guide rows with it.
                        if (!isFreeChannels(draft.serverUrl)) removeFreeChannels()
                        busy = "Loading channels and TV Guide…"
                        graph.syncRunner.syncSource(id)
                        SyncScheduler.schedule(context, interval = java.time.Duration.ofHours(settings.refreshIntervalHours.toLong()))
                        busy = null
                        home()
                        say("Playlist added")
                    }
                    else -> {
                        busy = null
                        addError = if (bare && result is VerifyResult.Unreachable && result.reason != VerifyResult.Reason.UnknownHost) {
                            "Couldn't reach that server with https:// or http://. Check the address and port, or type the full address your provider gave you."
                        } else verifyMessage(result, draft.kind)
                        onProblem()
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                // Never let a big or odd provider take the whole app down: say what happened instead.
                busy = null
                addError = if (e is OutOfMemoryError) {
                    "This playlist is too big for this box's memory. Try an M3U link with fewer channels, or hide groups in the EPG Wizard."
                } else {
                    "Couldn't add the playlist (${e.javaClass.simpleName})."
                }
                runCatching { graph.crashLog.record(e) }
                onProblem()
            }
        }
    }

    private fun verifyMessage(result: VerifyResult, kind: String): String = when (result) {
        VerifyResult.LoginRejected -> "The provider rejected this login. Check the username and password."
        is VerifyResult.AccountExpired -> "This account has expired" + (result.endedOn?.let { " (it ended " + java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy").withZone(java.time.ZoneId.systemDefault()).format(it) + ")" } ?: "") + ". Renew it with your provider, then add it again."
        is VerifyResult.AccountInactive -> "Your provider has switched this account off (${result.status}). Contact them, then add it again."
        VerifyResult.Invalid -> "Some details look wrong. Check the address."
        VerifyResult.Unexpected -> if (kind == SourceSetup.KIND_XTREAM) {
            "That server answered, but not like an Xtream Codes server. Check the address (some need a port, like :8080), or use M3U URL with your playlist link."
        } else {
            "That address answered, but it isn't a playlist. Check the link."
        }
        is VerifyResult.HttpError -> when (result.code) {
            401 -> if (kind == SourceSetup.KIND_XTREAM) "The provider rejected this login (HTTP 401). Check the username and password, including capitals." else "The server refused access (HTTP 401). Check the link."
            403 -> "The server refused access (HTTP ${result.code}). Check the username and password. If they're right, the server may be blocking apps."
            404 -> "The server has no login page at that address (HTTP 404). Check the address, including any port."
            in 500..599 -> "The server had a problem (HTTP ${result.code}). Try again in a few minutes."
            else -> "The server answered with an error (HTTP ${result.code}). Check the address."
        }
        is VerifyResult.Unreachable -> when (result.reason) {
            VerifyResult.Reason.UnknownHost -> "Couldn't find that server name. Check the spelling and your internet connection."
            VerifyResult.Reason.Timeout -> "That server took too long to answer. Try again, or check the address and port."
            VerifyResult.Reason.Refused -> "That server turned the connection away. Check the port, or try http:// instead of https://."
            VerifyResult.Reason.Secure -> "Couldn't make a secure (https) connection. Check this box's date and time, or try http:// with the server's port."
            VerifyResult.Reason.Blocked -> "This box blocked the connection. Try https:// instead of http://."
            VerifyResult.Reason.Other -> "Couldn't reach that server. Check the address and your connection."
        }
        VerifyResult.Ok -> ""
    }

    fun updateEpg(sourceId: String?) {
        busy = "Updating EPG…"
        scope.launch {
            val ok = runCatching {
                val results = if (sourceId == null) graph.syncRunner.syncAll().results else listOf(graph.syncRunner.syncSource(sourceId))
                results.none { it.failure != null }
            }.getOrDefault(false)
            busy = null
            say(if (ok) "EPG updated" else "Couldn't update the guide. Check your connection. Your last guide is kept.")
        }
    }

    fun removePlaylist(id: String) {
        scope.launch { graph.sourceRepository.remove(id); say("Playlist removed") }
    }

    // ---- playback ----

    /**
     * True from launch until the app has opened on the last channel (or decided not to): the screen stays a
     * calm loading state instead of painting the guide first and then jumping to video.
     */
    var launching: Boolean by mutableStateOf(settings.openOn == com.lordoftheepgs.core.model.OpenOn.LastChannel)

    init { scope.launch { kotlinx.coroutines.delay(12_000); launching = false } }

    /** The channel the app opened on by itself; if it fails, the viewer lands on the guide, not a dead screen. */
    private var launchTuneId: ChannelId? = null
    /** The toast text of the last playback error, so it can be cleared when the viewer moves on. */
    private var failToast: String? = null
    private var lastGuideFocus: ChannelId? = null
    /** The channel the TV Guide's focus is on (for long OK). */
    val guideFocus: ChannelId? get() = lastGuideFocus

    fun onTuneState(state: TuneState) {
        tune = state
        if (state is TuneState.Playing && state.channelId == launchTuneId) launchTuneId = null
        if (state is TuneState.Failed) {
            // Playback errors are a toast that hides on its own (6 s), never a panel over the menus or the guide.
            val name = channel(state.channelId)?.name ?: "this channel"
            val why = state.reason.takeIf { it.isNotBlank() && !it.startsWith("ERROR_CODE") }
            val text = if (why != null) "Couldn't play $name. $why" else "Couldn't play $name. Try again, or pick another channel."
            failToast = text
            say(text)
            if (state.channelId == launchTuneId) {
                launchTuneId = null
                if (screen == Screen.Player) home()
            }
        }
    }

    /** Clears a playback error once the viewer moves on (menu opened, focus left the channel, Back). */
    fun clearTuneError() {
        if (toast != null && toast == failToast) toast = null
        failToast = null
        if (tune is TuneState.Failed) tune = TuneState.Idle
    }

    /** The guide's focused channel changed: an error about another channel no longer applies. */
    fun onGuideFocus(id: ChannelId?) {
        // The rows around the focused one are what's on screen: fill them from the short guide if needed.
        if (id != null) {
            val rows = visibleChannels
            val at = rowPosition(id)
            if (at >= 0 && at < rows.size) wantShortEpg((maxOf(0, at - 3)..minOf(rows.lastIndex, at + 6)).map { rows[it].id })
        }
        val prev = lastGuideFocus
        lastGuideFocus = id
        val failed = tune as? TuneState.Failed
        if (prev != null && id != prev && (failed == null || failed.channelId != id) && failToast != null) clearTuneError()
    }

    /** "Exit the app?" with nothing else on screen: one overlay at a time. */
    fun askExit() {
        clearTuneError()
        toast = null
        sideMenu = false; channelMenu = null; miniGuide = false; menuOpen = false; trackPicker = false
        bannerUntil = 0L
        go(Screen.ExitConfirm)
    }

    fun showBanner(nowMillis: Long) { bannerUntil = nowMillis + settings.bannerTimeoutSeconds * 1_000L }

    private fun locked(channel: Channel): Boolean =
        settings.parentalLock != null && channel.groups.any { it in settings.lockedGroups || (settings.hideAdultContent && isAdult(channel)) }

    private var unlockedUntil = 0L

    /** Asks for the PIN first when the channel is in a locked group. */
    fun guarded(channel: Channel, action: () -> Unit) {
        if (locked(channel) && System.currentTimeMillis() > unlockedUntil) go(Screen.Pin { unlockedUntil = System.currentTimeMillis() + 4 * 3_600_000L; action() })
        else action()
    }

    fun checkPin(pin: String): Boolean = settings.parentalLock?.verify(pin) ?: true

    /** Tunes a channel. In sample mode there's no stream, so it only moves the "playing" marker. */
    fun tune(channel: Channel, nowMillis: Long, record: Boolean = true) {
        showBanner(nowMillis)
        // Ask for this channel's short guide once the stream has had a head start, not alongside it.
        scope.launch { kotlinx.coroutines.delay(3_000); wantShortEpg(listOf(channel.id)) }
        catchupPlaying = false
        if (sample) {
            if (channel.id in Fixtures.failingChannels) {
                onTuneState(TuneState.Failed(channel.id, "Sample channel set to fail", sampleChannel))
            } else {
                sampleChannel = channel.id
                tune = TuneState.Playing(channel.id)
            }
            return
        }
        val url = snapshot?.streamUrls?.get(channel.id) ?: return
        scope.launch {
            val playable = try {
                graph.playUrlResolver.resolvePlayUrl(sourceOf(channel.id), url)
            } catch (e: Exception) {
                onTuneState(TuneState.Failed(channel.id, "Couldn't get a link for this channel", playing)); return@launch
            }
            currentUrl = playable
            engine?.tune(channel.id, playable)
            if (record) store.watched(channel.id, Instant.now())
        }
    }

    fun watch(channel: Channel, nowMillis: Long) = guarded(channel) {
        tune(channel, nowMillis)
        if (!sample) go(Screen.Player)
    }

    fun playCatchup(details: ProgrammeDetails, fromStart: Boolean) = guarded(details.channel) {
        if (sample) { say("Catch-up plays once you add a playlist"); return@guarded }
        scope.launch {
            when (val r = graph.playUrlResolver.catchupUrl(details.channel, details.airing, Instant.now())) {
                is CatchupResult.Unsupported -> say(r.reason)
                is CatchupResult.Url -> {
                    currentUrl = r.url
                    engine?.playCatchup(details.channel.id, r.url, 0, details.airing)
                    catchupPlaying = true
                    go(Screen.Player)
                }
            }
        }
    }

    fun channelUp(nowMillis: Long) = ChannelNavigator(visibleChannels).next(playing)?.let { c -> guarded(c) { tune(c, nowMillis) } }
    fun channelDown(nowMillis: Long) = ChannelNavigator(visibleChannels).previous(playing)?.let { c -> guarded(c) { tune(c, nowMillis) } }

    fun lastChannel(nowMillis: Long) {
        if (sample) return
        if (engine?.last() == true) showBanner(nowMillis)
    }

    fun togglePauseLive() { engine?.togglePauseLive() }
    fun goLive() { engine?.goLive() }
    fun canPauseLive() = engine?.canPauseLive == true

    fun digit(d: Char, nowMillis: Long) {
        val number = numberEntry.type(d, nowMillis)
        typedDigits = numberEntry.digits
        number?.let { goToNumber(it, nowMillis) }
    }

    fun tickNumberEntry(nowMillis: Long) {
        numberEntry.tick(nowMillis)?.let { goToNumber(it, nowMillis) }
        typedDigits = numberEntry.digits
    }

    fun commitNumber(nowMillis: Long) {
        numberEntry.commit()?.let { goToNumber(it, nowMillis) }
        typedDigits = ""
    }

    private fun goToNumber(number: String, nowMillis: Long) {
        typedDigits = ""
        ChannelNavigator(channels).byNumber(number)?.let { c -> guarded(c) { tune(c, nowMillis); if (!sample && screen != Screen.Player) go(Screen.Player) } }
    }

    fun toggleFavorite(id: ChannelId, isFavorite: Boolean) {
        if (sample) return
        scope.launch { store.toggleFavorite(id, isFavorite) }
    }

    // ---- sleep timer ----

    fun startSleepTimer(minutes: Int) {
        sleepTimer = if (minutes <= 0) null else SleepTimer(minutes, System.currentTimeMillis())
        say(if (minutes <= 0) "Sleep timer off" else "Sleep timer: $minutes min")
    }

    fun extendSleep() { sleepTimer = sleepTimer?.extend(30) }

    /** Called every tick; pauses playback when the timer runs out. */
    fun tickSleep(nowMs: Long) {
        val t = sleepTimer ?: return
        if (t.expired(nowMs)) { sleepTimer = null; engine?.player?.pause(); home() }
    }

    // ---- recording and reminders ----

    fun recordOnce(airing: Airing) = scope.launch { DvrActions.recordOnce(context, airing); say("Recording scheduled") }
    fun recordSeries(airing: Airing) = scope.launch { DvrActions.recordSeries(context, airing); say("Series recording set") }
    fun remind(details: ProgrammeDetails) = scope.launch {
        DvrActions.addReminder(context, details.airing, details.channel.name); say("We'll remind you when it starts")
    }
    fun launchDvr(block: suspend (Context) -> Unit) = scope.launch { block(context) }

    // ---- VOD ----

    /** Which library Movies & Shows opens on (the rail has Movies and Shows). */
    var vodTab by mutableStateOf(com.lordoftheepgs.feature.vod.VodTab.Movies)
    /** Focus is on the Back panel's main menu rail (not its groups). */
    var sideMenuRail by mutableStateOf(false)
    /** Bumped to move focus from the groups to the rail's TV item. */
    var railFocusRequest by mutableStateOf(0)

    fun openVod(tab: com.lordoftheepgs.feature.vod.VodTab = vodTab) {
        vodTab = tab
        if (screen == Screen.Vod) return
        go(Screen.Vod)
        scope.launch {
            val source = graph.vodRepository.xtreamSources().firstOrNull()
            if (source == null) { say("Movies and Series need an Xtream Codes playlist"); return@launch }
            vodSourceId = source.id
            busy = "Loading Movies and Series…"
            vodCatalog = runCatching { graph.vodRepository.catalog(source.id) }.getOrNull()
            busy = null
            if (vodCatalog == null) say("Couldn't load Movies and Series")
        }
    }

    fun playMovie(sourceId: String, movie: com.lordoftheepgs.core.ingest.VodStream, fromMs: Long) = scope.launch {
        val url = runCatching { graph.vodRepository.movieUrl(sourceId, movie) }.getOrNull() ?: return@launch say("Couldn't open this movie")
        startVod(com.lordoftheepgs.core.ingest.VodBrowser.movieContentId(movie.streamId), movie.name, sourceId, url, fromMs)
    }

    fun playEpisode(sourceId: String, series: com.lordoftheepgs.core.ingest.Series, ep: com.lordoftheepgs.core.ingest.Episode, fromMs: Long) = scope.launch {
        vodEpisodes[ep.id] = com.lordoftheepgs.core.ingest.EpisodeRef(series, ep)
        val url = runCatching { graph.vodRepository.episodeUrl(sourceId, ep) }.getOrNull() ?: return@launch say("Couldn't open this episode")
        startVod(com.lordoftheepgs.core.ingest.VodBrowser.episodeContentId(ep.id), "${series.name} S${ep.season} E${ep.number}", sourceId, url, fromMs)
    }

    var vodNowPlaying: Triple<String, String, String>? = null // contentId, title, sourceId
        private set

    private fun startVod(contentId: String, title: String, sourceId: String, url: String, fromMs: Long) {
        val p = engine ?: return
        vodNowPlaying = Triple(contentId, title, sourceId)
        currentUrl = url
        p.playCatchup(ChannelId("vod:$contentId"), url, fromMs, null)
        catchupPlaying = true
        go(Screen.Player)
    }

    /** Saves VOD progress; called periodically while playing and when leaving the player. */
    fun saveVodProgress() {
        val (id, title, source) = vodNowPlaying ?: return
        val p = engine?.player ?: return
        val pos = p.currentPosition
        val dur = p.duration.takeIf { it > 0 } ?: return
        scope.launch { graph.vodRepository.saveProgress(id, pos, dur, title, source) }
    }

    fun leavePlayer() {
        saveVodProgress()
        if (vodNowPlaying != null) { vodNowPlaying = null; catchupPlaying = false; engine?.player?.stop() }
    }

    fun playRecording(rec: com.lordoftheepgs.core.model.Recording) {
        val path = rec.filePath ?: return say("This recording has no file yet")
        val f = java.io.File(path)
        if (!f.exists()) return say("The recording file is missing")
        val url = android.net.Uri.fromFile(f).toString()
        currentUrl = url
        engine?.playCatchup(ChannelId("rec:${rec.id}"), url, 0, null)
        catchupPlaying = true
        go(Screen.Player)
    }

    /** The full synopsis of one airing, read on demand (the guide grid leaves it out to save memory). */
    suspend fun airingDescription(id: String): String? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { graph.database.airings().description(id) }.getOrNull() }

    fun channel(id: ChannelId?): Channel? {
        id ?: return null
        val index = channelIndex()
        // Only in the moment between a new lineup arriving and its index being built.
        return if (index != null) index[id] else channels.firstOrNull { it.id == id }
    }

    companion object {
        const val KEY_SETTINGS = "app_settings"
        const val KEY_SAMPLE_OK = "sample_ok"
        private val adultPattern = Regex("""(?i)\b(adult|xxx|18\+|porn)""")
        fun isAdult(c: Channel) = c.groups.any { adultPattern.containsMatchIn(it) }
        fun sourceOf(id: ChannelId) = id.value.substringBefore(':')

    }
}
