package com.lordoftheepgs.core.model

// Compiled once: each Regex holds native ICU memory that only a GC finaliser frees, and these run per channel.
private val WATCHLIST_RE0 = Regex("\\p{M}+")
private val WATCHLIST_RE1 = Regex("\\((new|live|repeat|rerun|hd)\\)")
private val WATCHLIST_RE2 = Regex("\\bs\\d+\\s*e\\d+\\b.*$")
private val WATCHLIST_RE3 = Regex("[^a-z0-9]+")


/** What to do when a followed show is about to air. */
enum class FollowMode { Flag, Remind, Record }

/** A followed show: a normalised title, optionally limited to one channel. */
data class FollowedShow(
    val key: String,
    val title: String,
    val channelId: ChannelId? = null,
    val mode: FollowMode = FollowMode.Flag,
)

object Watchlist {
    /** Lower case, accents and punctuation dropped, trailing episode noise such as "S2 E4" or "(New)" removed. */
    fun normalise(title: String): String {
        var t = java.text.Normalizer.normalize(title, java.text.Normalizer.Form.NFD).replace(WATCHLIST_RE0, "")
        t = t.lowercase()
        t = t.replace(WATCHLIST_RE1, " ")
        t = t.replace(WATCHLIST_RE2, " ")
        t = t.replace(WATCHLIST_RE3, " ").trim()
        return t
    }

    /** Stable storage key for a follow: title, plus the channel when it is channel-specific. */
    fun key(title: String, channelId: ChannelId?): String = normalise(title) + (channelId?.let { "@${it.value}" } ?: "")

    fun follow(airing: Airing, anyChannel: Boolean = true, mode: FollowMode = FollowMode.Flag): FollowedShow {
        val channel = if (anyChannel) null else airing.channelId
        return FollowedShow(key(airing.title, channel), airing.title.trim(), channel, mode)
    }

    fun matches(follow: FollowedShow, airing: Airing): Boolean {
        if (follow.channelId != null && follow.channelId != airing.channelId) return false
        val want = normalise(follow.title)
        return want.isNotEmpty() && want == normalise(airing.title)
    }

    /** The follow that matches [airing], preferring a channel-specific one. */
    fun match(follows: Collection<FollowedShow>, airing: Airing): FollowedShow? =
        follows.filter { matches(it, airing) }.maxByOrNull { if (it.channelId != null) 1 else 0 }

    fun isFollowed(follows: Collection<FollowedShow>, airing: Airing): Boolean = match(follows, airing) != null

    /** Airing id to its follow, for every airing that matches one. */
    fun flagged(follows: Collection<FollowedShow>, airings: Collection<Airing>): Map<String, FollowedShow> {
        if (follows.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, FollowedShow>()
        for (a in airings) match(follows, a)?.let { out[a.id] = it }
        return out
    }
}
