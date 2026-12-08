package com.lordoftheepgs.feature.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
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
                .setBufferDurationsMs(preset.minMs, preset.maxMs, preset.startMs, preset.startMs * 2)
                .build(),
        )
        .build()

    val arbiter = TuneArbiter()
    private val urls = HashMap<ChannelId, String>()
    private var token = 0L
    private var target: ChannelId? = null
    private var reconnects = 0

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
                    urls[id]?.let { load(id, it) }
                } else {
                    onState(TuneState.Failed(id, error.errorCodeName, null))
                }
            }
        })
    }

    /** Tunes [channelId]. Safe to call rapidly: only the last request's result counts. */
    fun tune(channelId: ChannelId, url: String) {
        urls[channelId] = url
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

    private fun load(channelId: ChannelId, url: String) {
        target = channelId
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
        player.playWhenReady = true
    }

    fun release() = player.release()

    private companion object {
        const val MAX_RECONNECTS = 3
    }
}
