package com.lordoftheepgs.core.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SourceEntity::class, ChannelEntity::class, ChannelGroupEntity::class, AiringEntity::class,
        CoverageEntity::class, FavoriteEntity::class, RecentEntity::class, RuleEntity::class,
        EpgOverrideEntity::class, ViewerStateEntity::class,
    ],
    version = 2,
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
                .addMigrations(MIGRATION_1_2)
                .build()

        /** Adds per-source sync bookkeeping; every existing row keeps its data. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sources ADD COLUMN lastAttemptEpochSec INTEGER")
                db.execSQL("ALTER TABLE sources ADD COLUMN lastGuideOkEpochSec INTEGER")
                db.execSQL("ALTER TABLE sources ADD COLUMN lastError TEXT")
                db.execSQL("ALTER TABLE sources ADD COLUMN consecutiveFailures INTEGER NOT NULL DEFAULT 0")
            }
        }
    }
}
