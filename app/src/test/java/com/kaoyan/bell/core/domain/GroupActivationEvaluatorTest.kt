package com.kaoyan.bell.core.domain

import com.kaoyan.bell.core.model.BellGroup
import com.kaoyan.bell.core.model.SelectionMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GroupActivationEvaluatorTest {

    private val evaluator = GroupActivationEvaluator()

    // Verified calendar facts (2026): Aug 3 = Monday, Aug 9 = Sunday.
    private val monday = LocalDate.of(2026, 8, 3)
    private val sunday = LocalDate.of(2026, 8, 9)
    private val outsideRange = LocalDate.of(2026, 10, 1)

    @Test
    fun `manual group wins over auto matches`() {
        val manual = BellGroup(name = "manual", selectionMode = SelectionMode.MANUAL, isManualActive = true)
        val auto = BellGroup(name = "auto", selectionMode = SelectionMode.WEEKDAY, weekdays = 0b1111111)

        val active = evaluator.activeGroups(listOf(manual, auto), monday)

        assertEquals(listOf(manual.id), active.map { it.id })
    }

    @Test
    fun `weekday bitmask matches monday bit`() {
        val group = BellGroup(name = "g", selectionMode = SelectionMode.WEEKDAY, weekdays = 1 shl 0) // Monday
        assertTrue(evaluator.matchesAuto(group, monday))
        assertTrue(!evaluator.matchesAuto(group, sunday))
    }

    @Test
    fun `date range is inclusive on both ends`() {
        val day = monday.toEpochDay()
        val group = BellGroup(
            name = "g",
            selectionMode = SelectionMode.DATE_RANGE,
            startEpochDay = day - 1,
            endEpochDay = day + 1,
        )
        assertTrue(evaluator.matchesAuto(group, monday))
        assertTrue(evaluator.matchesAuto(group, LocalDate.ofEpochDay(day + 1)))
        assertTrue(!evaluator.matchesAuto(group, LocalDate.ofEpochDay(day + 2)))
    }

    @Test
    fun `weekday and date range must both match`() {
        val group = BellGroup(
            name = "g",
            selectionMode = SelectionMode.WEEKDAY_AND_DATE_RANGE,
            weekdays = 1 shl 0, // Monday
            startEpochDay = monday.minusDays(1).toEpochDay(),
            endEpochDay = monday.plusDays(1).toEpochDay(),
        )
        assertTrue(evaluator.matchesAuto(group, monday))
        // Same date range but wrong weekday.
        val sundayInside = BellGroup(
            name = "g2",
            selectionMode = SelectionMode.WEEKDAY_AND_DATE_RANGE,
            weekdays = 1 shl 6, // Sunday
            startEpochDay = monday.minusDays(1).toEpochDay(),
            endEpochDay = monday.plusDays(1).toEpochDay(),
        )
        assertTrue(!evaluator.matchesAuto(sundayInside, monday))
    }

    @Test
    fun `overlapping auto groups stay active together`() {
        val weekday = BellGroup(name = "w", selectionMode = SelectionMode.WEEKDAY, weekdays = 1 shl 0)
        val range = BellGroup(
            name = "r",
            selectionMode = SelectionMode.DATE_RANGE,
            startEpochDay = monday.toEpochDay(),
            endEpochDay = sunday.toEpochDay(),
        )
        val active = evaluator.activeGroups(listOf(weekday, range), monday)
        assertEquals(setOf(weekday.id, range.id), active.map { it.id }.toSet())
    }

    @Test
    fun `default group is the fallback when nothing matches`() {
        val auto = BellGroup(name = "w", selectionMode = SelectionMode.WEEKDAY, weekdays = 1 shl 0)
        val fallback = BellGroup(name = "default", selectionMode = SelectionMode.MANUAL, isDefault = true)
        // Sunday is not in the weekday group, and no manual group is active.
        val active = evaluator.activeGroups(listOf(auto, fallback), sunday)
        assertEquals(listOf(fallback.id), active.map { it.id })
    }

    @Test
    fun `empty and unmatched return empty list`() {
        assertTrue(evaluator.activeGroups(emptyList(), monday).isEmpty())
        val auto = BellGroup(name = "w", selectionMode = SelectionMode.WEEKDAY, weekdays = 1 shl 0)
        assertTrue(evaluator.activeGroups(listOf(auto), sunday).isEmpty())
    }

    @Test
    fun `manual group not toggled on stays inactive`() {
        val manual = BellGroup(name = "m", selectionMode = SelectionMode.MANUAL, isManualActive = false)
        assertTrue(evaluator.activeGroups(listOf(manual), monday).isEmpty())
    }
}
