package com.lordoftheepgs.tv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lordoftheepgs.core.data.GuideSnapshot
import com.lordoftheepgs.core.data.GuideStore
import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.Browse
import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ChannelFilter
import com.lordoftheepgs.core.model.ChannelId
import com.lordoftheepgs.core.model.ChannelNavigator
import com.lordoftheepgs.core.model.NumberEntry
import com.lordoftheepgs.core.model.ProgrammeDetails
import com.lordoftheepgs.core.testing.Fixtures
import com.lordoftheepgs.feature.player.PlayerEngine
import com.lordoftheepgs.feature.player.TuneState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

sealed interface Screen {
    data object Guide : Screen
    data object NowNext : Screen
    data object Search : Screen
    data object Player : Screen
    data class Details(val details: ProgrammeDetails) : Screen
}

/** Screen state and actions for the whole app. Browsing never tunes; only Select and channel keys do. */
class AppState(val store: GuideStore, private val scope: CoroutineScope) {
    var screen: Screen by mutableStateOf(Screen.Guide)
    var filter: ChannelFilter by mutableStateOf(ChannelFilter.All)
    var snapshot: GuideSnapshot? by mutableStateOf(null)
    var tune: TuneState by mutableStateOf(TuneState.Idle)
    var bannerUntil: Long by mutableStateOf(0L)
    var now: Instant by mutableStateOf(Instant.now())
    val numberEntry = NumberEntry()
    var typedDigits: String by mutableStateOf("")
    val zone: ZoneId = ZoneId.systemDefault()

    private var engine: PlayerEngine? = null
    private var sampleArbiterChannel: ChannelId? by mutableStateOf(Fixtures.harbourNews.id)

    fun attach(engine: PlayerEngine) { this.engine = engine }

    val exoPlayer get() = engine?.player
    private var restored = false

    /** Called with each new snapshot; tunes the last watched channel once, the first time real channels arrive. */
    fun onSnapshot(s: GuideSnapshot) {
        snapshot = s
        if (restored || s.channels.isEmpty()) return
        restored = true
        scope.launch {
            val id = store.lastChannel() ?: return@launch
            channel(id)?.let { tune(it, 0L, record = false) }
        }
    }

    /** True until the first playlist is added: the sample lineup and its fixed clock are shown. */
    val sample: Boolean get() = snapshot?.channels.isNullOrEmpty()

    val channels: List<Channel> get() = if (sample) Fixtures.lineup else snapshot!!.channels
    val schedules: Map<ChannelId, List<Airing>> get() = if (sample) Fixtures.schedules() else snapshot!!.schedules
    val favorites: List<ChannelId> get() = snapshot?.favorites.orEmpty()
    val recents: List<ChannelId> get() = snapshot?.recents.orEmpty()
    val clock: Instant get() = if (sample) Fixtures.now else now
    val displayZone: ZoneId get() = if (sample) Fixtures.toronto else zone

    val visibleChannels: List<Channel> get() = Browse.apply(filter, channels, favorites, recents)

    val playing: ChannelId? get() = if (sample) sampleArbiterChannel else engine?.arbiter?.playing

    fun onTuneState(state: TuneState) { tune = state }

    fun showBanner(nowMillis: Long) { bannerUntil = nowMillis + 4_000 }

    /** Tunes a channel. In sample mode there's no stream, so it only moves the "playing" marker. */
    fun tune(channel: Channel, nowMillis: Long, record: Boolean = true) {
        showBanner(nowMillis)
        if (sample) {
            if (channel.id in Fixtures.failingChannels) {
                tune = TuneState.Failed(channel.id, "Sample channel set to fail", sampleArbiterChannel)
            } else {
                sampleArbiterChannel = channel.id
                tune = TuneState.Playing(channel.id)
            }
            return
        }
        val url = snapshot?.streamUrls?.get(channel.id) ?: return
        engine?.tune(channel.id, url)
        if (record) scope.launch { store.watched(channel.id, Instant.now()) }
    }

    fun channelUp(nowMillis: Long) = ChannelNavigator(visibleChannels).next(playing)?.let { tune(it, nowMillis) }
    fun channelDown(nowMillis: Long) = ChannelNavigator(visibleChannels).previous(playing)?.let { tune(it, nowMillis) }

    fun lastChannel(nowMillis: Long) {
        if (sample) return
        if (engine?.last() == true) showBanner(nowMillis)
    }

    fun digit(d: Char, nowMillis: Long) {
        val number = numberEntry.type(d, nowMillis)
        typedDigits = numberEntry.digits
        number?.let { goToNumber(it, nowMillis) }
    }

    fun tickNumberEntry(nowMillis: Long) {
        numberEntry.tick(nowMillis)?.let { goToNumber(it, nowMillis) }
        typedDigits = numberEntry.digits
    }

    fun toggleFavorite(id: ChannelId, isFavorite: Boolean) {
        scope.launch { store.toggleFavorite(id, isFavorite) }
    }

    private fun goToNumber(number: String, nowMillis: Long) {
        typedDigits = ""
        ChannelNavigator(channels).byNumber(number)?.let { tune(it, nowMillis) }
    }

    fun channel(id: ChannelId?): Channel? = channels.firstOrNull { it.id == id }
}
