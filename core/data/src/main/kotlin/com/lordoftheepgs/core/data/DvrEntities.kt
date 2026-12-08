package com.lordoftheepgs.core.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A saved recording rule. [kind] is "once", "airing", "series" or "timeslot"; columns a kind does not use stay null.
 * For "series" [title] holds the title match; for "once" it is unused.
 */
@Entity(tableName = "recording_rules")
data class RecordingRuleEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val channelId: String?,
    val title: String?,
    val startEpochSec: Long?,
    val endEpochSec: Long?,
    val localTime: String?,
    val durationSec: Long?,
    /** ISO day numbers 1..7, comma-separated. */
    val days: String?,
    val zone: String?,
    val createdAtSec: Long,
    val startEarlySec: Long,
    val stopLateSec: Long,
)

/** One planned or made recording. Times include padding. The stream URL is never stored here. */
@Entity(tableName = "recordings", indices = [Index("status")])
data class RecordingEntity(
    @PrimaryKey val id: String,
    val channelId: String,
    val channelName: String,
    val title: String,
    val startEpochSec: Long,
    val endEpochSec: Long,
    /** A [com.lordoftheepgs.core.model.RecordingStatus] name. */
    val status: String,
    val filePath: String?,
    val sizeBytes: Long,
    /** Rule ids that asked for this recording, comma-separated. */
    val ruleIds: String,
    /** Short failure code, never a URL. */
    val error: String?,
)

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey val airingId: String,
    val channelId: String,
    val channelName: String,
    val title: String,
    val startEpochSec: Long,
    val leadSec: Long,
    val autoSwitch: Boolean,
    /** A [com.lordoftheepgs.core.model.ReminderStatus] name. */
    val status: String,
)
