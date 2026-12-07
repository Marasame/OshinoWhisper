package com.kaoyan.bell.core.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A named collection of [BellSlot]s — one "timetable" / "bell group".
 * Only one group (or the union of matching groups) is scheduled at a time.
 */
@Entity(tableName = "bell_group")
data class BellGroup(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val selectionMode: SelectionMode = SelectionMode.MANUAL,
    /** Bitmask, bit 0 = Monday .. bit 6 = Sunday. Only read when mode involves WEEKDAY. */
    val weekdays: Int = 0,
    /** Start of the date range (epoch day, local). Null when not a DATE_RANGE mode. */
    val startEpochDay: Long? = null,
    /** Inclusive end of the date range (epoch day, local). Null when not a DATE_RANGE mode. */
    val endEpochDay: Long? = null,
    /** Per-group stop behaviour; [StopMode.GLOBAL] falls back to app settings. */
    val stopMode: StopMode = StopMode.GLOBAL,
    /** Seconds to ring when [stopMode] is [StopMode.AUTO_DURATION]. */
    val autoDurationSeconds: Int = 30,
    /** Manual on/off switch — the primary toggle for [SelectionMode.MANUAL] groups. */
    val isManualActive: Boolean = false,
    /** Fallback group used when no manual/auto group matches. */
    val isDefault: Boolean = false,
    /** Stable ordering for lists and tie-breaking on overlaps. */
    val orderIndex: Int = 0,
)
