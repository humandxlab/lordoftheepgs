package com.lordoftheepgs.core.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

data class ChannelStreamRow(val id: String, val name: String, val streamUrl: String)

@Dao
interface RecordingRuleDao {
    @Query("SELECT * FROM recording_rules ORDER BY createdAtSec, id")
    fun observeAll(): Flow<List<RecordingRuleEntity>>

    @Query("SELECT * FROM recording_rules ORDER BY createdAtSec, id")
    suspend fun all(): List<RecordingRuleEntity>

    @Upsert
    suspend fun upsert(rule: RecordingRuleEntity)

    @Query("DELETE FROM recording_rules WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface RecordingDao {
    @Query("SELECT * FROM recordings ORDER BY startEpochSec DESC")
    fun observeAll(): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings ORDER BY startEpochSec")
    suspend fun all(): List<RecordingEntity>

    @Query("SELECT * FROM recordings WHERE id = :id")
    suspend fun get(id: String): RecordingEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(recording: RecordingEntity): Long

    @Upsert
    suspend fun upsert(recording: RecordingEntity)

    @Query("UPDATE recordings SET status = :status, error = :error WHERE id = :id")
    suspend fun setStatus(id: String, status: String, error: String?)

    @Query("UPDATE recordings SET status = :status, filePath = :filePath WHERE id = :id")
    suspend fun setStarted(id: String, status: String, filePath: String)

    @Query("UPDATE recordings SET sizeBytes = :sizeBytes WHERE id = :id")
    suspend fun setSize(id: String, sizeBytes: Long)

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun delete(id: String)

    @Query("UPDATE recordings SET deletedAtSec = :at WHERE id = :id")
    suspend fun setDeleted(id: String, at: Long?)

    @Query("SELECT * FROM recordings WHERE deletedAtSec IS NOT NULL ORDER BY deletedAtSec DESC")
    fun observeTrashed(): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings WHERE deletedAtSec IS NOT NULL")
    suspend fun trashed(): List<RecordingEntity>

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM recordings WHERE status IN ('Done', 'Recording')")
    fun observeUsedBytes(): Flow<Long>
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY startEpochSec")
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders ORDER BY startEpochSec")
    suspend fun all(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE airingId = :airingId")
    suspend fun get(airingId: String): ReminderEntity?

    @Upsert
    suspend fun upsert(reminder: ReminderEntity)

    @Query("DELETE FROM reminders WHERE airingId = :airingId")
    suspend fun delete(airingId: String)
}

/** Read-only views of the guide tables that the recorder needs. */
@Dao
interface DvrGuideDao {
    @Query("SELECT * FROM airings WHERE startEpochSec < :toSec AND endEpochSec > :fromSec ORDER BY channelId, startEpochSec")
    suspend fun airingsInWindow(fromSec: Long, toSec: Long): List<AiringEntity>

    @Query("SELECT id, name, streamUrl FROM channels")
    suspend fun channelStreams(): List<ChannelStreamRow>

    @Query("SELECT id, name, streamUrl FROM channels WHERE id = :id")
    suspend fun channelStream(id: String): ChannelStreamRow?

    @Query("SELECT id, name, streamUrl FROM channels")
    fun observeChannels(): Flow<List<ChannelStreamRow>>
}

@Dao
interface FollowedShowDao {
    @Query("SELECT * FROM followed_shows ORDER BY title COLLATE NOCASE")
    fun observeAll(): Flow<List<FollowedShowEntity>>

    @Query("SELECT * FROM followed_shows ORDER BY title COLLATE NOCASE")
    suspend fun all(): List<FollowedShowEntity>

    @Upsert
    suspend fun upsert(show: FollowedShowEntity)

    @Query("DELETE FROM followed_shows WHERE `key` = :key")
    suspend fun delete(key: String)
}

@Dao
interface FavoriteTeamDao {
    @Query("SELECT * FROM favorite_teams ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<FavoriteTeamEntity>>

    @Upsert
    suspend fun upsert(team: FavoriteTeamEntity)

    @Query("DELETE FROM favorite_teams WHERE `key` = :key")
    suspend fun delete(key: String)
}
