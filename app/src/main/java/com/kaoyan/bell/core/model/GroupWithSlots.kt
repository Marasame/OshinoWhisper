package com.kaoyan.bell.core.model

import androidx.room.Embedded
import androidx.room.Relation

/** A [BellGroup] together with all of its [BellSlot]s (sorted by time). */
data class GroupWithSlots(
    @Embedded
    val group: BellGroup,
    @Relation(parentColumn = "id", entityColumn = "groupId")
    val slots: List<BellSlot>,
) {
    /** Slots that are enabled, sorted by time of day. */
    val enabledSlots: List<BellSlot>
        get() = slots.filter { it.enabled }.sortedBy { it.timeMinutes }
}
