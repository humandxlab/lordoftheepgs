package com.lordoftheepgs.core.data

import com.lordoftheepgs.core.ingest.SyncOutcome

/** Writes a finished sync into the store: the lineup first, then the accepted guide channels. */
class GuideRepository(private val db: GuideDatabase) {

    suspend fun apply(outcome: SyncOutcome, positionOffset: Int = 0) {
        val channels = outcome.channels.mapIndexed { i, s ->
            ChannelEntity(
                id = s.channel.id.value,
                sourceId = outcome.sourceId,
                name = s.channel.name,
                providerName = s.providerName,
                number = s.channel.displayNumber,
                logoUrl = s.channel.logoUrl,
                epgChannelId = s.channel.epgChannelId,
                catchupDays = s.channel.catchup?.windowDays,
                streamUrl = s.streamUrl,
                position = positionOffset + i,
                hiddenReason = s.hiddenReason,
                catchupMode = s.m3uCatchup?.mode,
                catchupSource = s.m3uCatchup?.source,
            )
        }
        val groups = outcome.channels.flatMap { s ->
            s.channel.groups.mapIndexed { i, g -> ChannelGroupEntity(s.channel.id.value, g, i) }
        }
        db.channels().replaceLineup(outcome.sourceId, channels, groups)
        if (outcome.xmltvChannels.isNotEmpty()) {
            db.xmltvChannels().replace(
                outcome.sourceId,
                outcome.xmltvChannels.map { XmltvChannelEntity(outcome.sourceId, it.id, it.displayNames.firstOrNull()?.takeIf { n -> n.isNotBlank() } ?: it.id) },
            )
        }

        val report = outcome.publish ?: return // guide unreadable: keep the last good listings
        val generationId = report.generation.acceptedAt.epochSecond
        val accepted = report.acceptedChannels.associate { id ->
            val cov = report.generation.coverage.getValue(id)
            id.value to cov.airings.map { a ->
                AiringEntity(
                    id = a.id,
                    channelId = id.value,
                    title = a.title,
                    // Holds the short season and episode label ("S9 E1"); the guide read keeps it.
                    subTitle = a.episode,
                    description = a.description,
                    category = null,
                    iconUrl = null,
                    startEpochSec = a.start.epochSecond,
                    endEpochSec = a.end.epochSecond,
                    generationId = generationId,
                )
            }
        }
        val coverage = report.acceptedChannels.map { id ->
            val cov = report.generation.coverage.getValue(id)
            CoverageEntity(id.value, generationId, cov.retainedCoverageEnd.epochSecond, cov.freshnessDeadline.epochSecond)
        }
        db.airings().publish(accepted, coverage)
    }
}
