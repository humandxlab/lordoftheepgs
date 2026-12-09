package com.lordoftheepgs.core.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A playlist source. The password lives in [CredentialVault], never in this table. */
@Entity(tableName = "sources")
data class SourceEntity(
    @PrimaryKey val id: String,
    /** "xtream" or "m3u". */
    val kind: String,
    val name: String,
    val serverUrl: String,
    val username: String?,
    /** Guide URLs, newline-separated. */
    val epgUrls: String,
    val serverTimezone: String?,
    val position: Int,
    val lastSyncEpochSec: Long?,
    /** Last attempt, successful or not: drives retry backoff. */
    val lastAttemptEpochSec: Long? = null,
    /** Last time any guide could be read. A lineup-only sync does not move it. */
    val lastGuideOkEpochSec: Long? = null,
    /** A [com.lordoftheepgs.core.ingest.SyncFailure] code, never a message or URL. Null after a good sync. */
    val lastError: String? = null,
    @ColumnInfo(defaultValue = "0") val consecutiveFailures: Int = 0,
    /** Guide time shift in hours, -12..12, applied to this source's airings during sync. */
    @ColumnInfo(defaultValue = "0") val timeShiftHours: Int = 0,
    /** Catch-up archive offset in hours, -12..12. */
    @ColumnInfo(defaultValue = "0") val catchupOffsetHours: Int = 0,
    /** A [com.lordoftheepgs.core.ingest.CatchupType] code. */
    @ColumnInfo(defaultValue = "'auto'") val catchupType: String = "auto",
)

@Entity(
    tableName = "channels",
    indices = [Index("sourceId"), Index("epgChannelId"), Index("position")],
)
data class ChannelEntity(
    @PrimaryKey val id: String,
    val sourceId: String,
    val name: String,
    val providerName: String,
    val number: String?,
    val logoUrl: String?,
    val epgChannelId: String?,
    val catchupDays: Int?,
    val streamUrl: String,
    val position: Int,
    val hiddenReason: String?,
    /** M3U `catchup` mode and `catchup-source`; null for other sources or channels without catch-up. */
    @ColumnInfo(defaultValue = "NULL") val catchupMode: String? = null,
    @ColumnInfo(defaultValue = "NULL") val catchupSource: String? = null,
)

@Entity(tableName = "channel_groups", primaryKeys = ["channelId", "groupName"], indices = [Index("groupName")])
data class ChannelGroupEntity(val channelId: String, val groupName: String, val position: Int)

/** Half-open [startEpochSec, endEpochSec), UTC. */
@Entity(
    tableName = "airings",
    indices = [Index(value = ["channelId", "startEpochSec"]), Index("endEpochSec")],
)
data class AiringEntity(
    @PrimaryKey val id: String,
    val channelId: String,
    val title: String,
    val subTitle: String?,
    val description: String?,
    val category: String?,
    val iconUrl: String?,
    val startEpochSec: Long,
    val endEpochSec: Long,
    val generationId: Long,
)

/** Per-channel guide coverage from the last accepted generation: drives stale and gap labels. */
@Entity(tableName = "coverage")
data class CoverageEntity(
    @PrimaryKey val channelId: String,
    val generationId: Long,
    val coveredUntilEpochSec: Long,
    val freshUntilEpochSec: Long,
)

@Entity(tableName = "favorites")
data class FavoriteEntity(@PrimaryKey val channelId: String, val position: Int)

@Entity(tableName = "recents")
data class RecentEntity(@PrimaryKey val channelId: String, val watchedAtEpochSec: Long)

/** Saved cleaning rules, as the JSON from [RuleCodec], in order. */
@Entity(tableName = "rules")
data class RuleEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val sourceId: String?, val position: Int, val json: String)

/** Confirmed EPG matches the user chose (manual mapping). */
@Entity(tableName = "epg_overrides")
data class EpgOverrideEntity(@PrimaryKey val channelId: String, val epgChannelId: String)

/** Small viewer settings: last channel, chosen filter, etc. */
@Entity(tableName = "viewer_state")
data class ViewerStateEntity(@PrimaryKey val key: String, val value: String)

/** Channel ids the guide files declared, kept so the user can pick one for a channel by hand. */
@Entity(tableName = "xmltv_channels", primaryKeys = ["sourceId", "id"])
data class XmltvChannelEntity(val sourceId: String, val id: String, val name: String)
