package com.lordoftheepgs.core.model

import java.time.Instant

enum class GuideView { GRID, NOW_AND_NEXT }

sealed interface ChannelFilter {
    data object All : ChannelFilter
    data object Favorites : ChannelFilter
    data object Recents : ChannelFilter
    data class Group(val name: String) : ChannelFilter
    data class Smart(val view: SmartView) : ChannelFilter
}

/** Where the viewer is looking. Independent of what is playing: browsing never tunes. */
data class BrowseState(
    val channelId: ChannelId,
    val timeAnchor: Instant,
    val view: GuideView = GuideView.GRID,
    val filter: ChannelFilter = ChannelFilter.All,
)

data class ViewerState(
    val playingChannelId: ChannelId?,
    val previousPlayingChannelId: ChannelId?,
    val browse: BrowseState?,
)

/**
 * Decides which tune result counts. Only the latest request may change playback; results of
 * superseded requests are ignored, and a failed latest request leaves the previous channel playing.
 */
class TuneArbiter(initialPlaying: ChannelId? = null) {
    private var latestToken = 0L

    var playing: ChannelId? = initialPlaying
        private set
    var previous: ChannelId? = null
        private set
    var pending: ChannelId? = null
        private set
    var lastFailure: ChannelId? = null
        private set

    fun request(channelId: ChannelId): Long {
        latestToken += 1
        pending = channelId
        lastFailure = null
        return latestToken
    }

    /** Returns true when this result changed playback state. */
    fun onResult(token: Long, channelId: ChannelId, success: Boolean): Boolean {
        if (token != latestToken) return false
        pending = null
        if (success) {
            if (playing != channelId) {
                previous = playing
                playing = channelId
            }
        } else {
            lastFailure = channelId
        }
        return true
    }

    /** The channel Last channel should tune, if any. */
    fun lastChannel(): ChannelId? = previous
}
