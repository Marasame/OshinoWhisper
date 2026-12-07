package com.kaoyan.bell.core.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One ring moment inside a [BellGroup]: a time of day mapped to a ringtone.
 */
@Entity(
    tableName = "bell_slot",
    foreignKeys = [
        ForeignKey(
            entity = BellGroup::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("groupId")],
)
data class BellSlot(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val groupId: Long,
    /** e.g. "第1节" / "早自习". */
    val label: String,
    /** Minutes after midnight, 0..1439. */
    val timeMinutes: Int,
    /** Ringtone content:// URI; null → system default alarm sound. */
    val ringtoneUri: String? = null,
    /** Display name for the chosen ringtone (resolving a URI is slow). */
    val ringtoneName: String? = null,
    /** Disable a slot without deleting it. */
    val enabled: Boolean = true,
    /** Vibrate in parallel with the ringtone. */
    val vibrate: Boolean = true,
    /** User-defined display order (drag-reordered in the editor). Ties fall back to time. */
    val sortOrder: Int = 0,
    /** Per-slot background image shown on the full-screen ringing page (content:// URI). */
    val bgImageUri: String? = null,
)
