package com.kaoyan.bell.core.domain

import com.kaoyan.bell.core.model.BellGroup
import com.kaoyan.bell.core.model.SelectionMode
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Decides which bell groups are active for a given date.
 *
 * Priority: manually-enabled groups → auto-matched groups (weekday / date range) →
 * the [BellGroup.isDefault] fallback group. Overlapping auto groups all stay active
 * (the scheduler unions their slots).
 */
@Singleton
class GroupActivationEvaluator @Inject constructor() {

    fun activeGroups(groups: List<BellGroup>, date: LocalDate): List<BellGroup> {
        val manual = groups.filter { it.selectionMode == SelectionMode.MANUAL && it.isManualActive }
        val auto = groups.filter {
            it.selectionMode != SelectionMode.MANUAL && matchesAuto(it, date)
        }
        val matched = (manual + auto).distinctBy { it.id }
        if (matched.isNotEmpty()) return matched

        val fallback = groups.firstOrNull { it.isDefault }
        return if (fallback != null) listOf(fallback) else emptyList()
    }

    fun matchesAuto(group: BellGroup, date: LocalDate): Boolean = when (group.selectionMode) {
        SelectionMode.MANUAL -> false
        SelectionMode.WEEKDAY -> matchesWeekday(group, date)
        SelectionMode.DATE_RANGE -> matchesDateRange(group, date)
        SelectionMode.WEEKDAY_AND_DATE_RANGE ->
            matchesWeekday(group, date) && matchesDateRange(group, date)
    }

    private fun matchesWeekday(group: BellGroup, date: LocalDate): Boolean {
        // LocalDate.dayOfWeek.value: Monday=1..Sunday=7 → bit index 0..6.
        val bit = 1 shl (date.dayOfWeek.value - 1)
        return group.weekdays and bit != 0
    }

    private fun matchesDateRange(group: BellGroup, date: LocalDate): Boolean {
        val day = date.toEpochDay()
        val start = group.startEpochDay ?: return false
        val end = group.endEpochDay ?: return false
        return day in start..end
    }
}
