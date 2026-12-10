package com.lordoftheepgs.feature.player

import android.content.Context
import android.os.Handler
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import com.lordoftheepgs.core.model.AppSettings
import com.lordoftheepgs.core.model.DecoderMode
import java.util.concurrent.atomic.AtomicLong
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

/** A snapshot for the stats overlay. Unknown parts are null. */
data class PlaybackStats(
    /** e.g. "1920x1080 50fps H.264". */
    val videoFormat: String?,
    /** e.g. "AC3 5.1". */
    val audio: String?,
    val bitrateKbps: Int?,
    val bufferedMs: Long,
    val droppedFrames: Int,
    val decoderName: String?,
)

/** Display text for stream formats; pure so it can be reasoned about without a device. */
object StreamLabels {
    fun codec(mime: String?): String? = when (mime) {
        null -> null
        "video/avc" -> "H.264"
        "video/hevc" -> "H.265"
        "video/mpeg2" -> "MPEG-2"
        "video/x-vnd.on2.vp9" -> "VP9"
        "video/av01" -> "AV1"
        "audio/ac3" -> "AC3"
        "audio/eac3" -> "E-AC3"
        "audio/eac3-joc" -> "E-AC3 Atmos"
        "audio/mp4a-latm" -> "AAC"
        "audio/mpeg" -> "MP3"
        "audio/mpeg-L2" -> "MP2"
        "audio/vnd.dts", "audio/vnd.dts.hd" -> "DTS"
        else -> mime.substringAfter('/').uppercase()
    }

    fun channels(count: Int): String? = when (count) {
        1 -> "1.0"
        2 -> "2.0"
        6 -> "5.1"
        8 -> "7.1"
        in 3..Int.MAX_VALUE -> "$count ch"
        else -> null
    }

    fun video(width: Int, height: Int, frameRate: Float, mime: String?): String? {
        if (width <= 0 || height <= 0) return null
        val fps = if (frameRate > 0f) " ${if (frameRate % 1f < 0.05f || frameRate % 1f > 0.95f) Math.round(frameRate).toString() else "%.2f".format(frameRate)}fps" else ""
        return "${width}x$height$fps${codec(mime)?.let { " $it" }.orEmpty()}"
    }

    fun audio(mime: String?, channelCount: Int): String? =
        listOfNotNull(codec(mime), channels(channelCount)).joinToString(" ").ifEmpty { null }
}

/**
 * One ExoPlayer for live TV, driven through a [TuneArbiter]: the latest request wins, and a failed
 * tune goes back to the channel that was playing. A dropped stream on the playing channel
 * reconnects a few times before reporting failure; a live stream that stays READY but whose
 * position stops for [FROZEN_MS] counts as a drop.
 *
 * [settings] are read at construction: decoder preference and surround passthrough shape the
 * renderers, so changing them later needs a new engine. Everything else can be changed live
 * through [applyPlayback].
 */
@OptIn(UnstableApi::class)
class PlayerEngine(
    context: Context,
    preset: BufferPreset = BufferPreset.Normal,
    settings: AppSettings? = null,
    private val onState: (TuneState) -> Unit,
) {
    private val audioDelayUs = AtomicLong(0)

    private val renderers = object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink? {
            val builder = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            // Passthrough off: only PCM is offered, so the device decodes everything.
            if (settings != null && !settings.surroundPassthrough) {
                builder.setAudioCapabilities(AudioCapabilities.DEFAULT_AUDIO_CAPABILITIES)
            }
            return DelayedAudioSink(builder.build(), audioDelayUs)
        }
    }.apply {
        setEnableDecoderFallback(true)
        when (settings?.decoder) {
            DecoderMode.Software -> setMediaCodecSelector(selector(preferSoftware = true))
            DecoderMode.Hardware -> setMediaCodecSelector(selector(preferSoftware = false))
            else -> Unit
        }
    }

    val player: ExoPlayer = ExoPlayer.Builder(context, renderers)
        .setMediaSourceFactory(PlayerNetwork.mediaSourceFactory(context))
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
    private var droppedFrames = 0
    private var decoderName: String? = null
    private var lastPositionMs = -1L
    private var lastMovedAt = SystemClock.elapsedRealtime()
    private val handler = Handler(player.applicationLooper)
    private val watchdog = object : Runnable {
        override fun run() {
            checkFrozen()
            handler.postDelayed(this, WATCHDOG_MS)
        }
    }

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
                val status = httpStatus(error)
                // A provider at its connection limit refuses every retry, so say why at once instead of hammering it.
                val refusal = com.lordoftheepgs.core.model.StreamRefusal.message(status)
                handleDrop(refusal ?: error.errorCodeName, giveUp = com.lordoftheepgs.core.model.StreamRefusal.isConnectionLimit(status))
            }
        })
        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
                this@PlayerEngine.droppedFrames += droppedFrames
            }

            override fun onVideoDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long,
            ) {
                this@PlayerEngine.decoderName = decoderName
            }
        })
        if (settings != null) applyPlayback(settings)
        handler.postDelayed(watchdog, WATCHDOG_MS)
    }

    /** The HTTP status in [error]'s cause chain, when the server answered with one. Never logs the URL. */
    private fun httpStatus(error: PlaybackException): Int? {
        var c: Throwable? = error
        repeat(6) {
            if (c is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) return (c as androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException).responseCode
            c = c?.cause ?: return null
        }
        return null
    }

    private fun handleDrop(reason: String, giveUp: Boolean = false) {
        val id = target ?: return
        if (giveUp && arbiter.pending != id) {
            onState(TuneState.Failed(id, reason, null))
            return
        }
        if (arbiter.pending == id) {
            arbiter.onResult(token, id, success = false)
            val back = arbiter.playing
            onState(TuneState.Failed(id, reason, back))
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
            onState(TuneState.Failed(id, reason, null))
        }
    }

    /** Live, READY, playing, yet the position has not moved for [FROZEN_MS]: the stream stalled silently. */
    private fun checkFrozen() {
        val now = SystemClock.elapsedRealtime()
        val pos = player.currentPosition
        val watching = player.playbackState == Player.STATE_READY && player.playWhenReady && mode == PlaybackMode.Live
        if (!watching || pos != lastPositionMs) {
            lastPositionMs = pos
            lastMovedAt = now
            return
        }
        if (now - lastMovedAt >= FROZEN_MS) {
            lastMovedAt = now
            handleDrop("FROZEN")
        }
    }

    /**
     * Applies playback settings to the running player: tunnelling, preferred audio and subtitle
     * languages, subtitles on or off, and audio delay. Decoder and passthrough only take effect for
     * an engine constructed with the same settings (renderers are fixed at construction).
     */
    fun applyPlayback(settings: AppSettings) {
        audioDelayUs.set(settings.audioDelayMs.coerceIn(AppSettings.AUDIO_DELAY_MIN, AppSettings.AUDIO_DELAY_MAX) * 1_000L)
        val base = player.trackSelectionParameters
        val withTunnel = if (base is androidx.media3.exoplayer.trackselection.DefaultTrackSelector.Parameters) {
            base.buildUpon().setTunnelingEnabled(settings.tunnelledPlayback).build()
        } else base
        player.trackSelectionParameters = withTunnel.buildUpon()
            .setPreferredAudioLanguage(settings.preferredAudioLanguage)
            .setPreferredTextLanguage(settings.captionLanguage ?: settings.preferredSubtitleLanguage)
            .setSelectUndeterminedTextLanguage(true)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !(settings.subtitlesOn || settings.captionsOn))
            .setPreferredAudioRoleFlags(if (settings.preferDescribedAudio) C.ROLE_FLAG_DESCRIBES_VIDEO else 0)
            .build()
    }

    /** True when the player has text tracks (captions or subtitles) to show. */
    val hasCaptionTracks: Boolean
        get() = player.currentTracks.groups.any { it.type == C.TRACK_TYPE_TEXT && it.length > 0 }

    /** True while text tracks are enabled in the track selection. */
    val captionsEnabled: Boolean
        get() = !player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)

    /**
     * Turns captions on or off and optionally picks the preferred caption [language] (ISO code; null
     * keeps the current preference). Tracks without a language tag are accepted too, which is what
     * most broadcast CEA-608/708 captions look like. Returns the new state.
     */
    fun setCaptions(on: Boolean, language: String? = null): Boolean {
        val b = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !on)
            .setSelectUndeterminedTextLanguage(true)
            .setIgnoredTextSelectionFlags(0)
        if (language != null) b.setPreferredTextLanguage(language)
        player.trackSelectionParameters = b.build()
        return on
    }

    /** Flips captions and returns the new state. Persist it as [AppSettings.captionsOn]. */
    fun toggleCaptions(language: String? = null): Boolean = setCaptions(!captionsEnabled, language)

    /** True when the current stream has an audio track that describes the video. */
    val hasDescribedAudio: Boolean
        get() = player.currentTracks.groups.any { g ->
            g.type == C.TRACK_TYPE_AUDIO && (0 until g.length).any { i ->
                g.getTrackFormat(i).roleFlags and C.ROLE_FLAG_DESCRIBES_VIDEO != 0
            }
        }

    /** Prefer (or stop preferring) described audio on the running player. */
    fun setPreferDescribedAudio(on: Boolean) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setPreferredAudioRoleFlags(if (on) C.ROLE_FLAG_DESCRIBES_VIDEO else 0)
            .build()
    }

    /** What is playing now, for the stats overlay. Cheap enough to call once a second. */
    fun stats(): PlaybackStats {
        val v: Format? = player.videoFormat
        val a: Format? = player.audioFormat
        val bits = listOfNotNull(v, a).sumOf { f -> (if (f.averageBitrate != Format.NO_VALUE) f.averageBitrate else maxOf(f.bitrate, 0)).toLong() }
        return PlaybackStats(
            videoFormat = v?.let { StreamLabels.video(it.width, it.height, it.frameRate, it.sampleMimeType) },
            audio = a?.let { StreamLabels.audio(it.sampleMimeType, it.channelCount) },
            bitrateKbps = if (bits > 0) (bits / 1000).toInt() else null,
            bufferedMs = player.totalBufferedDuration,
            droppedFrames = droppedFrames,
            decoderName = decoderName,
        )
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
        lastPositionMs = -1L
        lastMovedAt = SystemClock.elapsedRealtime()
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

    fun release() {
        handler.removeCallbacks(watchdog)
        player.release()
    }

    /** Shifts the audio clock so A/V sync moves: positive delays the sound relative to the picture. */
    private class DelayedAudioSink(sink: AudioSink, private val delayUs: AtomicLong) : ForwardingAudioSink(sink) {
        override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
            val pos = super.getCurrentPositionUs(sourceEnded)
            return if (pos == AudioSink.CURRENT_POSITION_NOT_SET) pos else pos + delayUs.get()
        }
    }

    private companion object {
        const val FROZEN_MS = 8_000L
        const val WATCHDOG_MS = 1_000L

        fun selector(preferSoftware: Boolean) = MediaCodecSelector { mimeType, secure, tunneling ->
            val all = MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, secure, tunneling)
            if (preferSoftware) all.sortedBy { !it.softwareOnly }
            else all.filter { it.hardwareAccelerated }.ifEmpty { all }
        }

        const val MAX_RECONNECTS = 3
        const val TIMESHIFT_MS = 90_000
    }
}
