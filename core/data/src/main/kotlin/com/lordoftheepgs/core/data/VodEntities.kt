package com.lordoftheepgs.core.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Where the viewer stopped in a movie or episode. [contentId] is "movie:<id>" or "episode:<id>". */
@Entity(tableName = "vod_progress")
data class VodProgressEntity(
    @PrimaryKey val contentId: String,
    val positionMs: Long,
    val durationMs: Long,
    val lastWatchedMs: Long,
    val title: String,
    val sourceId: String,
)

@Entity(tableName = "vod_favorites")
data class VodFavoriteEntity(@PrimaryKey val contentId: String)

@Dao
interface VodDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(row: VodProgressEntity)

    @Query("SELECT * FROM vod_progress WHERE contentId = :contentId")
    suspend fun progress(contentId: String): VodProgressEntity?

    @Query("SELECT * FROM vod_progress ORDER BY lastWatchedMs DESC LIMIT :limit")
    fun observeProgress(limit: Int): Flow<List<VodProgressEntity>>

    @Query("DELETE FROM vod_progress WHERE contentId = :contentId")
    suspend fun deleteProgress(contentId: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addFavorite(row: VodFavoriteEntity): Long

    @Query("DELETE FROM vod_favorites WHERE contentId = :contentId")
    suspend fun removeFavorite(contentId: String)

    @Query("SELECT contentId FROM vod_favorites")
    fun observeFavorites(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM vod_favorites WHERE contentId = :contentId)")
    suspend fun isFavorite(contentId: String): Boolean
}
