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
        RecordingRuleEntity::class, RecordingEntity::class, ReminderEntity::class,
        VodProgressEntity::class, VodFavoriteEntity::class, XmltvChannelEntity::class,
        FollowedShowEntity::class, FavoriteTeamEntity::class,
    ],
    version = 7,
    exportSchema = true,
)
abstract class GuideDatabase : RoomDatabase() {
    abstract fun sources(): SourceDao
    abstract fun channels(): ChannelDao
    abstract fun airings(): AiringDao
    abstract fun viewer(): ViewerDao
    abstract fun recordingRules(): RecordingRuleDao
    abstract fun recordings(): RecordingDao
    abstract fun reminders(): ReminderDao
    abstract fun dvrGuide(): DvrGuideDao
    abstract fun vod(): VodDao
    abstract fun xmltvChannels(): XmltvChannelDao
    abstract fun followedShows(): FollowedShowDao
    abstract fun favoriteTeams(): FavoriteTeamDao

    companion object {
        fun create(context: Context): GuideDatabase =
            Room.databaseBuilder(context.applicationContext, GuideDatabase::class.java, "guide.db")
                // Schema changes ship with tested migrations; never wipe a user's favourites silently.
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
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

        /** Adds recording rules, recordings and reminders; existing tables are untouched. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `recording_rules` (`id` TEXT NOT NULL, `kind` TEXT NOT NULL, `channelId` TEXT, " +
                        "`title` TEXT, `startEpochSec` INTEGER, `endEpochSec` INTEGER, `localTime` TEXT, `durationSec` INTEGER, " +
                        "`days` TEXT, `zone` TEXT, `createdAtSec` INTEGER NOT NULL, `startEarlySec` INTEGER NOT NULL, " +
                        "`stopLateSec` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `recordings` (`id` TEXT NOT NULL, `channelId` TEXT NOT NULL, `channelName` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, `startEpochSec` INTEGER NOT NULL, `endEpochSec` INTEGER NOT NULL, `status` TEXT NOT NULL, " +
                        "`filePath` TEXT, `sizeBytes` INTEGER NOT NULL, `ruleIds` TEXT NOT NULL, `error` TEXT, PRIMARY KEY(`id`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recordings_status` ON `recordings` (`status`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reminders` (`airingId` TEXT NOT NULL, `channelId` TEXT NOT NULL, `channelName` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, `startEpochSec` INTEGER NOT NULL, `leadSec` INTEGER NOT NULL, `autoSwitch` INTEGER NOT NULL, " +
                        "`status` TEXT NOT NULL, PRIMARY KEY(`airingId`))",
                )
            }
        }

        /** Adds movie/episode resume points and VOD favourites; existing tables are untouched. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `vod_progress` (`contentId` TEXT NOT NULL, `positionMs` INTEGER NOT NULL, " +
                        "`durationMs` INTEGER NOT NULL, `lastWatchedMs` INTEGER NOT NULL, `title` TEXT NOT NULL, " +
                        "`sourceId` TEXT NOT NULL, PRIMARY KEY(`contentId`))",
                )
                db.execSQL("CREATE TABLE IF NOT EXISTS `vod_favorites` (`contentId` TEXT NOT NULL, PRIMARY KEY(`contentId`))")
            }
        }

        /** Keeps each M3U channel's catch-up mode and source template; existing rows get NULL until the next sync. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `channels` ADD COLUMN `catchupMode` TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE `channels` ADD COLUMN `catchupSource` TEXT DEFAULT NULL")
            }
        }

        /** Per-playlist time shift and catch-up options, and the guide's channel list for manual EPG mapping. Nothing is dropped. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sources` ADD COLUMN `timeShiftHours` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `sources` ADD COLUMN `catchupOffsetHours` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `sources` ADD COLUMN `catchupType` TEXT NOT NULL DEFAULT 'auto'")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `xmltv_channels` (`sourceId` TEXT NOT NULL, `id` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                        "PRIMARY KEY(`sourceId`, `id`))",
                )
            }
        }

        /** Recording trash flag, followed shows and favourite teams. Nothing is dropped; existing recordings stay in the library. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `recordings` ADD COLUMN `deletedAtSec` INTEGER DEFAULT NULL")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `followed_shows` (`key` TEXT NOT NULL, `title` TEXT NOT NULL, `channelId` TEXT, " +
                        "`mode` TEXT NOT NULL, `createdAtSec` INTEGER NOT NULL, PRIMARY KEY(`key`))",
                )
                db.execSQL("CREATE TABLE IF NOT EXISTS `favorite_teams` (`key` TEXT NOT NULL, `name` TEXT NOT NULL, PRIMARY KEY(`key`))")
            }
        }
    }
}
