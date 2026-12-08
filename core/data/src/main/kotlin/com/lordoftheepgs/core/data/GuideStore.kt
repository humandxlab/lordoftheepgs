package com.lordoftheepgs.core.data

import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.CatchupCapability
import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.ChannelId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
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
class GuideStore(private val db: GuideDatabase) {

    fun observe(from: Instant, to: Instant): Flow<GuideSnapshot> = combine(
        db.channels().observeVisible(),
        db.channels().observeGroups(),
        db.airings().observeAllInWindow(from.epochSecond, to.epochSecond),
        db.viewer().observeFavorites(),
        db.viewer().observeRecents(),
    ) { channels, groups, airings, favorites, recents ->
        val groupsByChannel = groups.groupBy({ it.channelId }, { it }).mapValues { (_, g) -> g.sortedBy { it.position }.map { it.groupName } }
        val model = channels.map { c ->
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
        GuideSnapshot(
            channels = model,
            schedules = airings.groupBy { ChannelId(it.channelId) }.mapValues { (id, list) ->
                list.map { Airing(it.id, id, it.title, Instant.ofEpochSecond(it.startEpochSec), Instant.ofEpochSecond(it.endEpochSec), it.description) }
            },
            streamUrls = channels.associate { ChannelId(it.id) to it.streamUrl },
            favorites = favorites.map { ChannelId(it.channelId) },
            recents = recents.map { ChannelId(it.channelId) },
        )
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
        const val LAST_CHANNEL = "last_channel"
    }
}
