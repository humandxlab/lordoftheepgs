package com.lordoftheepgs.feature.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import com.lordoftheepgs.core.model.ChannelId
import com.lordoftheepgs.core.model.MultiviewLayout

/** One multiview tile: its player and what it plays. [url] carries credentials: memory only, never logged. */
class MultiviewEntry internal constructor(val channelId: ChannelId, internal val url: String, val player: ExoPlayer)

/**
 * Up to [maxTiles] low-buffer players. Only the focused tile has sound; the rest are muted.
 * Tile state is Compose state, so a screen reading [entries] recomposes on change.
 */
@OptIn(UnstableApi::class)
class MultiviewController(private val context: Context, val maxTiles: Int = MultiviewLayout.MAX_TILES) {
    private val tiles = mutableStateListOf<MultiviewEntry>()

    val entries: List<MultiviewEntry> get() = tiles
    val count: Int get() = tiles.size

    /** Index of the tile with sound. */
    var focusedIndex by mutableIntStateOf(0)
        private set

    /** Adds a tile; false when full. The first tile gets focus. */
    fun add(channelId: ChannelId, url: String): Boolean {
        if (tiles.size >= maxTiles.coerceAtMost(MultiviewLayout.MAX_TILES)) return false
        tiles.add(MultiviewEntry(channelId, url, newPlayer(url)))
        applyAudio()
        return true
    }

    /** Swaps the channel in tile [index], keeping its slot. */
    fun replace(index: Int, channelId: ChannelId, url: String) {
        if (index !in tiles.indices) return
        tiles[index].player.release()
        tiles[index] = MultiviewEntry(channelId, url, newPlayer(url))
        applyAudio()
    }

    fun remove(index: Int) {
        if (index !in tiles.indices) return
        tiles.removeAt(index).player.release()
        focusedIndex = focusedIndex.coerceIn(0, (tiles.size - 1).coerceAtLeast(0))
        applyAudio()
    }

    fun focus(index: Int) {
        if (index !in tiles.indices) return
        focusedIndex = index
        applyAudio()
    }

    /**
     * Ends multiview and returns the focused tile so the caller can tune the main player to it
     * (use [MultiviewEntry.channelId] and [urlOf]). All tile players are released.
     */
    fun swapToMain(): Pair<ChannelId, String>? {
        val e = tiles.getOrNull(focusedIndex) ?: return null
        val result = e.channelId to e.url
        release()
        return result
    }

    fun urlOf(entry: MultiviewEntry): String = entry.url

    fun release() {
        tiles.forEach { it.player.release() }
        tiles.clear()
        focusedIndex = 0
    }

    private fun applyAudio() {
        tiles.forEachIndexed { i, e -> e.player.volume = if (i == focusedIndex) 1f else 0f }
    }

    private fun newPlayer(url: String): ExoPlayer {
        val p = ExoPlayer.Builder(context)
            .setMediaSourceFactory(PlayerNetwork.mediaSourceFactory(context))
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(1_500, 6_000, 500, 1_000)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build(),
            )
            .build()
        // Tiles are small: cap the video size so four streams stay inside decoder and bandwidth limits.
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .setMaxVideoSize(1280, 720)
            .build()
        // Focus is handled by the screen, not by each tile fighting over system audio focus.
        p.setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
            false,
        )
        p.volume = 0f
        p.setMediaItem(MediaItem.fromUri(url))
        p.prepare()
        p.playWhenReady = true
        return p
    }
}
