package com.kaoyan.bell.core.domain

import com.kaoyan.bell.core.model.BellGroup
import com.kaoyan.bell.core.model.BellSlot
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

/** A [BellSlot] plus the group it belongs to (orderIndex used for tie-breaking). */
data class SlotCandidate(
    val slot: BellSlot,
    val group: BellGroup,
)

/** The next moment a bell should ring. */
data class NextAlarm(
    val epochMillis: Long,
    val groupId: Long,
    val groupName: String,
    val slot: BellSlot,
)

/**
 * Computes the nearest future bell from a union of active-group slots.
 * Slots sharing the same time-of-day are deduplicated (keeps the lowest orderIndex group).
 */
@Singleton
class NextAlarmCalculator @Inject constructor() {

    fun next(candidates: List<SlotCandidate>, now: Instant, zone: ZoneId): NextAlarm? {
        if (candidates.isEmpty()) return null

        val zonedNow = now.atZone(zone)
        val today = zonedNow.toLocalDate()

        // Union semantics: one alarm per minute-of-day, lowest orderIndex group wins.
        val picks = candidates
            .filter { it.slot.enabled && it.slot.timeMinutes in 0..1439 }
            .groupBy { it.slot.timeMinutes }
            .values
            .mapNotNull { list -> list.minByOrNull { it.group.orderIndex } }

        return picks
            .map { cand ->
                NextAlarm(
                    epochMillis = nextOccurrence(cand.slot.timeMinutes, today, zonedNow).toInstant().toEpochMilli(),
                    groupId = cand.group.id,
                    groupName = cand.group.name,
                    slot = cand.slot,
                )
            }
            .minByOrNull { it.epochMillis }
    }

    private fun nextOccurrence(
        minutesOfDay: Int,
        today: java.time.LocalDate,
        zonedNow: ZonedDateTime,
    ): ZonedDateTime {
        val occurrence = today.atTime(minutesOfDay / 60, minutesOfDay % 60)
        // If it is now or already past today, schedule for tomorrow.
        val local = zonedNow.toLocalDateTime()
        val target = if (!occurrence.isAfter(local)) occurrence.plusDays(1) else occurrence
        return target.atZone(zonedNow.zone)
    }
}
