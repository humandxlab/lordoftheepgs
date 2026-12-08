package com.lordoftheepgs.core.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SourceEntity::class, ChannelEntity::class, ChannelGroupEntity::class, AiringEntity::class,
        CoverageEntity::class, FavoriteEntity::class, RecentEntity::class, RuleEntity::class,
        EpgOverrideEntity::class, ViewerStateEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class GuideDatabase : RoomDatabase() {
    abstract fun sources(): SourceDao
    abstract fun channels(): ChannelDao
    abstract fun airings(): AiringDao
    abstract fun viewer(): ViewerDao

    companion object {
        fun create(context: Context): GuideDatabase =
            Room.databaseBuilder(context.applicationContext, GuideDatabase::class.java, "guide.db")
                // Schema changes ship with tested migrations; never wipe a user's favourites silently.
                .build()
    }
}
