package com.lordoftheepgs.core.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface SourceDao {
    @Query("SELECT * FROM sources ORDER BY position")
    fun observeAll(): Flow<List<SourceEntity>>

    @Query("SELECT * FROM sources ORDER BY position")
    suspend fun all(): List<SourceEntity>

    @Query("SELECT * FROM sources WHERE id = :id")
    suspend fun get(id: String): SourceEntity?

    @Upsert
    suspend fun upsert(source: SourceEntity)

    @Query("DELETE FROM sources WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT sourceId, COUNT(*) AS count FROM channels GROUP BY sourceId")
    fun observeChannelCounts(): Flow<List<SourceChannelCount>>

    @Query("SELECT COUNT(*) FROM channels WHERE sourceId = :sourceId")
    suspend fun channelCount(sourceId: String): Int

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM sources")
    suspend fun nextPosition(): Int

    @Query("DELETE FROM airings WHERE channelId IN (SELECT id FROM channels WHERE sourceId = :sourceId)")
    suspend fun deleteAiringsOf(sourceId: String)

    @Query("DELETE FROM coverage WHERE channelId IN (SELECT id FROM channels WHERE sourceId = :sourceId)")
    suspend fun deleteCoverageOf(sourceId: String)

    @Query("DELETE FROM favorites WHERE channelId IN (SELECT id FROM channels WHERE sourceId = :sourceId)")
    suspend fun deleteFavoritesOf(sourceId: String)

    @Query("DELETE FROM recents WHERE channelId IN (SELECT id FROM channels WHERE sourceId = :sourceId)")
    suspend fun deleteRecentsOf(sourceId: String)

    @Query("DELETE FROM epg_overrides WHERE channelId IN (SELECT id FROM channels WHERE sourceId = :sourceId)")
    suspend fun deleteOverridesOf(sourceId: String)

    @Query("DELETE FROM channel_groups WHERE channelId IN (SELECT id FROM channels WHERE sourceId = :sourceId)")
    suspend fun deleteGroupsOf(sourceId: String)

    @Query("DELETE FROM channels WHERE sourceId = :sourceId")
    suspend fun deleteChannelsOf(sourceId: String)

    @Query("DELETE FROM rules WHERE sourceId = :sourceId")
    suspend fun deleteRulesOf(sourceId: String)

    @Query("DELETE FROM xmltv_channels WHERE sourceId = :sourceId")
    suspend fun deleteXmltvChannelsOf(sourceId: String)

    /** Removes a source and everything that hangs off it, atomically. Global rules stay. */
    @Transaction
    suspend fun purge(sourceId: String) {
        deleteAiringsOf(sourceId)
        deleteCoverageOf(sourceId)
        deleteFavoritesOf(sourceId)
        deleteRecentsOf(sourceId)
        deleteOverridesOf(sourceId)
        deleteGroupsOf(sourceId)
        deleteChannelsOf(sourceId)
        deleteRulesOf(sourceId)
        deleteXmltvChannelsOf(sourceId)
        delete(sourceId)
    }
}

data class SourceChannelCount(val sourceId: String, val count: Int)

@Dao
interface ChannelDao {
    @Query("SELECT * FROM channels WHERE hiddenReason IS NULL ORDER BY position")
    fun observeVisible(): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE id = :id")
    suspend fun get(id: String): ChannelEntity?

    @Query("SELECT * FROM channels ORDER BY position")
    suspend fun all(): List<ChannelEntity>

    @Query("SELECT * FROM channel_groups")
    fun observeGroups(): Flow<List<ChannelGroupEntity>>

    /** Every channel, hidden ones included, for the channel manager. */
    @Query("SELECT * FROM channels ORDER BY position")
    fun observeAll(): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channel_groups")
    suspend fun allGroups(): List<ChannelGroupEntity>

    @Query("UPDATE channels SET hiddenReason = :reason WHERE id IN (:ids)")
    suspend fun setHiddenReason(ids: List<String>, reason: String?)

    @Query("UPDATE channels SET hiddenReason = NULL WHERE hiddenReason = :reason AND id IN (SELECT channelId FROM channel_groups WHERE groupName = :group COLLATE NOCASE)")
    suspend fun unhideGroup(group: String, reason: String)

    @Query("UPDATE channels SET name = :name WHERE id = :id")
    suspend fun setName(id: String, name: String)

    @Query("UPDATE channels SET position = :position WHERE id = :id")
    suspend fun setPosition(id: String, position: Int)

    @Query("UPDATE channels SET epgChannelId = :epgChannelId WHERE id = :id")
    suspend fun setEpgChannelId(id: String, epgChannelId: String?)

    @Query("DELETE FROM channel_groups WHERE channelId = :channelId")
    suspend fun deleteGroupsOfChannel(channelId: String)

    @Query("UPDATE OR IGNORE channel_groups SET groupName = :newName WHERE groupName = :oldName COLLATE NOCASE")
    suspend fun renameGroupRows(oldName: String, newName: String)

    @Query("DELETE FROM channel_groups WHERE groupName = :oldName COLLATE NOCASE")
    suspend fun deleteGroupRows(oldName: String)

    @Transaction
    suspend fun renameGroup(oldName: String, newName: String) {
        renameGroupRows(oldName, newName)
        deleteGroupRows(oldName)
    }

    @Query("DELETE FROM channels WHERE sourceId = :sourceId")
    suspend fun deleteForSource(sourceId: String)

    @Query("DELETE FROM channel_groups WHERE channelId IN (SELECT id FROM channels WHERE sourceId = :sourceId)")
    suspend fun deleteGroupsForSource(sourceId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannels(channels: List<ChannelEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGroups(groups: List<ChannelGroupEntity>)

    /** Replaces one source's lineup in a single transaction, so the guide never sees half a lineup. */
    @Transaction
    suspend fun replaceLineup(sourceId: String, channels: List<ChannelEntity>, groups: List<ChannelGroupEntity>) {
        deleteGroupsForSource(sourceId)
        deleteForSource(sourceId)
        insertChannels(channels)
        insertGroups(groups)
    }
}

@Dao
interface AiringDao {
    /** Airings that overlap [fromSec, toSec) for the given channels: what one guide screen needs. */
    @Query(
        "SELECT * FROM airings WHERE channelId IN (:channelIds) AND startEpochSec < :toSec AND endEpochSec > :fromSec ORDER BY channelId, startEpochSec",
    )
    fun observeWindow(channelIds: List<String>, fromSec: Long, toSec: Long): Flow<List<AiringEntity>>

    /** Every airing overlapping the window, for lineups too large for an IN list. */
    @Query("SELECT * FROM airings WHERE startEpochSec < :toSec AND endEpochSec > :fromSec ORDER BY channelId, startEpochSec")
    fun observeAllInWindow(fromSec: Long, toSec: Long): Flow<List<AiringEntity>>

    /**
     * The guide's own read: only what the grid draws (no synopsis, artwork or categories), so a lineup of tens
     * of thousands of channels fits in memory on a 2 GB box. The header loads the focused synopsis by [description].
     */
    @Query(
        "SELECT id, channelId, title, NULL AS subTitle, NULL AS description, NULL AS category, " +
            "NULL AS iconUrl, startEpochSec, endEpochSec, generationId FROM airings " +
            "WHERE startEpochSec < :toSec AND endEpochSec > :fromSec ORDER BY channelId, startEpochSec",
    )
    fun observeGuideWindow(fromSec: Long, toSec: Long): Flow<List<AiringEntity>>

    @Query("SELECT substr(description, 1, 1200) FROM airings WHERE id = :id")
    suspend fun description(id: String): String?

    @Query("SELECT * FROM airings WHERE channelId = :channelId AND startEpochSec <= :atSec AND endEpochSec > :atSec LIMIT 1")
    suspend fun at(channelId: String, atSec: Long): AiringEntity?

    @Query("SELECT * FROM airings WHERE channelId = :channelId AND startEpochSec >= :atSec ORDER BY startEpochSec LIMIT :limit")
    suspend fun next(channelId: String, atSec: Long, limit: Int = 1): List<AiringEntity>

    @Query("SELECT * FROM airings WHERE title LIKE '%' || :query || '%' AND endEpochSec > :afterSec ORDER BY startEpochSec LIMIT 100")
    suspend fun search(query: String, afterSec: Long): List<AiringEntity>

    @Query("DELETE FROM airings WHERE channelId IN (:channelIds)")
    suspend fun deleteForChannels(channelIds: List<String>)

    @Query("DELETE FROM airings WHERE endEpochSec < :beforeSec")
    suspend fun deleteEndedBefore(beforeSec: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(airings: List<AiringEntity>)

    @Upsert
    suspend fun upsertCoverage(coverage: List<CoverageEntity>)

    @Query("SELECT * FROM coverage")
    fun observeCoverage(): Flow<List<CoverageEntity>>

    /**
     * Publishes the accepted channels of a generation atomically. Channels the publisher rejected are
     * simply not passed in, so their last-good listings stay.
     */
    @Transaction
    suspend fun publish(accepted: Map<String, List<AiringEntity>>, coverage: List<CoverageEntity>) {
        val ids = accepted.keys.toList()
        ids.chunked(500).forEach { deleteForChannels(it) }
        accepted.values.flatten().chunked(1000).forEach { insert(it) }
        upsertCoverage(coverage)
    }
}

@Dao
interface ViewerDao {
    @Query("SELECT * FROM favorites ORDER BY position")
    fun observeFavorites(): Flow<List<FavoriteEntity>>

    @Upsert
    suspend fun addFavorite(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE channelId = :channelId")
    suspend fun removeFavorite(channelId: String)

    @Query("SELECT * FROM recents ORDER BY watchedAtEpochSec DESC LIMIT :limit")
    fun observeRecents(limit: Int = 20): Flow<List<RecentEntity>>

    @Upsert
    suspend fun touchRecent(recent: RecentEntity)

    @Query("SELECT value FROM viewer_state WHERE `key` = :key")
    suspend fun get(key: String): String?

    @Upsert
    suspend fun put(state: ViewerStateEntity)

    @Query("SELECT * FROM rules WHERE sourceId IS NULL OR sourceId = :sourceId ORDER BY position")
    suspend fun rules(sourceId: String): List<RuleEntity>

    @Insert
    suspend fun addRule(rule: RuleEntity): Long

    @Query("DELETE FROM rules WHERE id = :id")
    suspend fun deleteRule(id: Long)

    @Query("SELECT * FROM rules ORDER BY position")
    suspend fun allRules(): List<RuleEntity>

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM rules")
    suspend fun nextRulePosition(): Int

    @Query("SELECT * FROM epg_overrides")
    suspend fun epgOverrides(): List<EpgOverrideEntity>

    @Query("DELETE FROM epg_overrides WHERE channelId = :channelId")
    suspend fun deleteEpgOverride(channelId: String)

    @Upsert
    suspend fun putEpgOverride(override: EpgOverrideEntity)
}

@Dao
interface XmltvChannelDao {
    @Query("SELECT * FROM xmltv_channels WHERE sourceId = :sourceId ORDER BY name COLLATE NOCASE")
    suspend fun forSource(sourceId: String): List<XmltvChannelEntity>

    @Query("DELETE FROM xmltv_channels WHERE sourceId = :sourceId")
    suspend fun deleteForSource(sourceId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(channels: List<XmltvChannelEntity>)

    /** Replaces one source's list in a single transaction. */
    @Transaction
    suspend fun replace(sourceId: String, channels: List<XmltvChannelEntity>) {
        deleteForSource(sourceId)
        channels.chunked(1000).forEach { insert(it) }
    }
}
