package com.lordoftheepgs.core.data

import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.CatchupCapability
import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ChannelId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import java.time.Instant

/** Everything one guide screen needs, already in model types. */
data class GuideSnapshot(
    val channels: List<Channel>,
    val schedules: Map<ChannelId, List<Airing>>,
    val streamUrls: Map<ChannelId, String>,
    val favorites: List<ChannelId>,
    val recents: List<ChannelId>,
)

/** Reads the store as model types for the screens. */
@OptIn(kotlinx.coroutines.FlowPreview::class)
class GuideStore(private val db: GuideDatabase) {

    fun observe(from: Instant, to: Instant): Flow<GuideSnapshot> {
    // A guide refresh writes airings in batches and every tune touches Recents. Each write re-runs all five
    // queries; rebuilding (and so replacing) the 33,000-channel list each time made every screen redo its work.
    // Parts whose rows didn't change keep the very same objects.
    var lastChannelRows: List<Any>? = null
    var lastGroupRows: List<Any>? = null
    var lastModel: List<Channel> = emptyList()
    var lastUrls: Map<ChannelId, String> = emptyMap()
    var lastAiringRows: List<Any>? = null
    var lastSchedules: Map<ChannelId, List<Airing>> = emptyMap()
    var lastFavorites: List<ChannelId> = emptyList()
    var lastRecents: List<ChannelId> = emptyList()
    return combine(
        db.channels().observeVisible(),
        db.channels().observeGroups(),
        db.airings().observeGuideWindow(from.epochSecond, to.epochSecond),
        db.viewer().observeFavorites(),
        db.viewer().observeRecents(),
    ) { channels, groups, airings, favorites, recents ->
        val sameLineup = channels == lastChannelRows && groups == lastGroupRows
        val model = if (sameLineup) lastModel else {
        val groupsByChannel = groups.groupBy({ it.channelId }, { it }).mapValues { (_, g) -> g.sortedBy { it.position }.map { it.groupName } }
        channels.map { c ->
            Channel(
                id = ChannelId(c.id),
                name = c.name,
                displayNumber = c.number,
                groups = groupsByChannel[c.id].orEmpty(),
                logoUrl = c.logoUrl,
                epgChannelId = c.epgChannelId,
                catchup = c.catchupDays?.takeIf { it > 0 }?.let(::CatchupCapability),
            )
        }
        }
        if (!sameLineup) {
            lastModel = model
            lastUrls = channels.associate { ChannelId(it.id) to it.streamUrl }
            lastChannelRows = channels; lastGroupRows = groups
        }
        if (airings != lastAiringRows) {
            lastSchedules = airings.groupBy { ChannelId(it.channelId) }.mapValues { (id, list) ->
                list.map { Airing(it.id, id, it.title, Instant.ofEpochSecond(it.startEpochSec), Instant.ofEpochSecond(it.endEpochSec), it.description, it.subTitle) }
            }
            lastAiringRows = airings
        }
        val favs = favorites.map { ChannelId(it.channelId) }
        if (favs != lastFavorites) lastFavorites = favs
        val recs = recents.map { ChannelId(it.channelId) }
        if (recs != lastRecents) lastRecents = recs
        GuideSnapshot(
            channels = model,
            schedules = lastSchedules,
            streamUrls = lastUrls,
            favorites = lastFavorites,
            recents = lastRecents,
        )
    }
        // A sync writes in batches and every batch re-runs the query: build snapshots off the main thread, drop
        // the ones a newer write has already replaced, and wait for writes to settle before rebuilding.
        .debounce(SETTLE_MS)
        .conflate()
        .flowOn(Dispatchers.Default)
    }

    suspend fun toggleFavorite(id: ChannelId, isFavorite: Boolean) {
        if (isFavorite) db.viewer().removeFavorite(id.value)
        else db.viewer().addFavorite(FavoriteEntity(id.value, Int.MAX_VALUE))
    }

    suspend fun watched(id: ChannelId, at: Instant) {
        db.viewer().touchRecent(RecentEntity(id.value, at.epochSecond))
        db.viewer().put(ViewerStateEntity(LAST_CHANNEL, id.value))
    }

    suspend fun lastChannel(): ChannelId? = db.viewer().get(LAST_CHANNEL)?.let(::ChannelId)

    private companion object {
        const val SETTLE_MS = 400L
        const val LAST_CHANNEL = "last_channel"
    }
}
