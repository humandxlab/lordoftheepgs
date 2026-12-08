package com.lordoftheepgs.feature.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.C
import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.ChannelId
import com.lordoftheepgs.core.model.TuneArbiter

/** Buffer presets, as in the settings: smaller starts faster, larger rides out a shaky provider. */
enum class BufferPreset(val minMs: Int, val maxMs: Int, val startMs: Int) {
    Small(2_000, 15_000, 1_000),
    Normal(5_000, 30_000, 1_500),
    Large(15_000, 60_000, 3_000),
}

/** What the screen shows about playback. */
sealed interface TuneState {
    data object Idle : TuneState
    data class Tuning(val channelId: ChannelId) : TuneState
    data class Playing(val channelId: ChannelId) : TuneState
    /** The tune failed; [stillPlaying] is the channel that kept playing, if any. */
    data class Failed(val channelId: ChannelId, val reason: String, val stillPlaying: ChannelId?) : TuneState
}

/** How the current item is being watched. Reported beside [TuneState] through [PlayerEngine.onMode]. */
sealed interface PlaybackMode {
    /** The live edge. */
    data object Live : PlaybackMode
    /** An archive item, seekable; [airing] is the programme when the caller knows it. */
    data class CatchUp(val airing: Airing?) : PlaybackMode
    /** Live stream paused or watched behind the live edge. */
    data object Timeshift : PlaybackMode
}

/**
 * One ExoPlayer for live TV, driven through a [TuneArbiter]: the latest request wins, and a failed
 * tune goes back to the channel that was playing. A dropped stream on the playing channel
 * reconnects a few times before reporting failure.
 */
@OptIn(UnstableApi::class)
class PlayerEngine(
    context: Context,
    preset: BufferPreset = BufferPreset.Normal,
    private val onState: (TuneState) -> Unit,
) {
    val player: ExoPlayer = ExoPlayer.Builder(context)
        .setLoadControl(
            DefaultLoadControl.Builder()
                // Pause live keeps loading while paused, up to maxMs, so the buffer is at least
                // TIMESHIFT_MS; the back buffer keeps what was already played for short rewinds.
                .setBufferDurationsMs(preset.minMs, maxOf(preset.maxMs, TIMESHIFT_MS), preset.startMs, preset.startMs * 2)
                .setBackBuffer(TIMESHIFT_MS, true)
                .setPrioritizeTimeOverSizeThresholds(true)
                .build(),
        )
        .build()

    val arbiter = TuneArbiter()
    private val urls = HashMap<ChannelId, String>()
    private var token = 0L
    private var target: ChannelId? = null
    private var reconnects = 0
    private var catchupUrl: String? = null
    private var pausedAtNs = 0L
    private var pausedTotalMs = 0L

    /** Called whenever [mode] changes. Set it before the first tune. */
    var onMode: ((PlaybackMode) -> Unit)? = null

    var mode: PlaybackMode = PlaybackMode.Live
        private set(value) {
            if (field == value) return
            field = value
            onMode?.invoke(value)
        }

    init {
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    val id = target ?: return
                    reconnects = 0
                    if (arbiter.pending == id) arbiter.onResult(token, id, success = true)
                    onState(TuneState.Playing(id))
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val id = target ?: return
                if (arbiter.pending == id) {
                    arbiter.onResult(token, id, success = false)
                    val back = arbiter.playing
                    onState(TuneState.Failed(id, error.errorCodeName, back))
                    back?.let { prev -> urls[prev]?.let { load(prev, it) } }
                } else if (reconnects < MAX_RECONNECTS) {
                    reconnects++
                    val m = mode
                    if (m is PlaybackMode.CatchUp) {
                        // Resume the archive item where it broke.
                        val at = player.currentPosition.coerceAtLeast(0)
                        catchupUrl?.let { load(id, it, m, at) }
                    } else {
                        urls[id]?.let { load(id, it) }
                    }
                } else {
                    onState(TuneState.Failed(id, error.errorCodeName, null))
                }
            }
        })
    }

    /** Tunes [channelId]. Safe to call rapidly: only the last request's result counts. */
    fun tune(channelId: ChannelId, url: String) {
        urls[channelId] = url
        catchupUrl = null
        token = arbiter.request(channelId)
        onState(TuneState.Tuning(channelId))
        load(channelId, url)
    }

    /** Last channel: back to what played before. */
    fun last(): Boolean {
        val prev = arbiter.lastChannel() ?: return false
        val url = urls[prev] ?: return false
        tune(prev, url)
        return true
    }

    fun retry(channelId: ChannelId) { urls[channelId]?.let { tune(channelId, it) } }

    /**
     * Plays an archive item of [channelId] as a seekable, VOD-style stream, starting [startOffsetMs]
     * in. [url] carries credentials: it is held in memory only and never logged. The live URL of
     * the channel, when known, stays the fallback if the archive item fails.
     */
    fun playCatchup(channelId: ChannelId, url: String, startOffsetMs: Long = 0, airing: Airing? = null) {
        catchupUrl = url
        token = arbiter.request(channelId)
        onState(TuneState.Tuning(channelId))
        load(channelId, url, PlaybackMode.CatchUp(airing), startOffsetMs.coerceAtLeast(0))
    }

    /** Start over from a catch-up URL of the programme that is on now. Same as [playCatchup] from 0. */
    fun startOver(channelId: ChannelId, url: String, airing: Airing? = null) =
        playCatchup(channelId, url, 0, airing)

    /**
     * Start over inside what is already seekable (catch-up item, or a live stream with a DVR window):
     * jumps to the start. Returns false when the current item cannot seek.
     */
    fun startOver(): Boolean {
        if (!player.isCurrentMediaItemSeekable) return false
        player.seekTo(0)
        if (mode == PlaybackMode.Live) mode = PlaybackMode.Timeshift
        player.play()
        return true
    }

    /** True while a live channel is playing and can be paused without dropping the stream. */
    val canPauseLive: Boolean
        get() = mode !is PlaybackMode.CatchUp && target != null &&
            player.playbackState != Player.STATE_IDLE && player.playbackState != Player.STATE_ENDED

    /** Pauses the live stream; loading continues, so Play resumes from this point. */
    fun pauseLive(): Boolean {
        if (!canPauseLive || !player.playWhenReady) return false
        pausedAtNs = System.nanoTime()
        player.pause()
        mode = PlaybackMode.Timeshift
        return true
    }

    /** Resumes after [pauseLive], still behind the live edge. */
    fun resumeLive() {
        if (mode != PlaybackMode.Timeshift) return
        if (pausedAtNs != 0L) {
            pausedTotalMs += (System.nanoTime() - pausedAtNs) / 1_000_000
            pausedAtNs = 0L
        }
        player.play()
    }

    /** Pause when playing, resume when paused behind live. */
    fun togglePauseLive() {
        if (player.playWhenReady) pauseLive() else resumeLive()
    }

    /** How far behind the live edge playback is, or 0 at live. */
    fun behindLiveMs(): Long {
        if (mode != PlaybackMode.Timeshift) return 0
        val offset = player.currentLiveOffset
        if (offset != C.TIME_UNSET) return offset
        val paused = if (pausedAtNs != 0L) (System.nanoTime() - pausedAtNs) / 1_000_000 else 0L
        return pausedTotalMs + paused
    }

    /** Back to the live edge: reloads the channel that is current. */
    fun goLive() {
        val id = target ?: arbiter.playing ?: return
        val url = urls[id] ?: return
        tune(id, url)
    }

    private fun load(
        channelId: ChannelId,
        url: String,
        newMode: PlaybackMode = PlaybackMode.Live,
        startMs: Long = C.TIME_UNSET,
    ) {
        target = channelId
        pausedAtNs = 0L
        pausedTotalMs = 0L
        mode = newMode
        val item = MediaItem.Builder()
            .setUri(url)
            .apply {
                if (newMode == PlaybackMode.Live) {
                    // Keep 1x so a resume after Pause live stays where it was instead of speeding up to live.
                    setLiveConfiguration(
                        MediaItem.LiveConfiguration.Builder().setMinPlaybackSpeed(1f).setMaxPlaybackSpeed(1f).build(),
                    )
                }
            }
            .build()
        if (startMs == C.TIME_UNSET) player.setMediaItem(item) else player.setMediaItem(item, startMs)
        player.prepare()
        player.playWhenReady = true
    }

    fun release() = player.release()

    private companion object {
        const val MAX_RECONNECTS = 3
        const val TIMESHIFT_MS = 90_000
    }
}
