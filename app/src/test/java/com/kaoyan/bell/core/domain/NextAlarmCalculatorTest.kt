package com.kaoyan.bell.core.domain

import com.kaoyan.bell.core.model.BellGroup
import com.kaoyan.bell.core.model.BellSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class NextAlarmCalculatorTest {

    private val calculator = NextAlarmCalculator()
    private val zone = ZoneId.of("Asia/Shanghai")

    private fun group(order: Int = 0, id: Long = 1L) = BellGroup(name = "g$id", id = id, orderIndex = order)

    private fun slot(minutes: Int, groupId: Long = 1L, enabled: Boolean = true, id: Long = 0L) =
        BellSlot(id = id, groupId = groupId, label = "s", timeMinutes = minutes, enabled = enabled)

    // 2026-08-03T00:00:00Z == 2026-08-03T08:00:00+08:00
    private val now = Instant.parse("2026-08-03T00:00:00Z")

    @Test
    fun `slot later today is chosen today`() {
        val candidates = listOf(SlotCandidate(slot(8 * 60 + 30), group()))
        val next = calculator.next(candidates, now, zone)

        assertNotNull(next)
        val expected = ZonedDateTime.of(2026, 8, 3, 8, 30, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expected, next!!.epochMillis)
    }

    @Test
    fun `passed slot rolls to tomorrow`() {
        val candidates = listOf(SlotCandidate(slot(8 * 60 - 30), group()))
        val next = calculator.next(candidates, now, zone)

        val expected = ZonedDateTime.of(2026, 8, 4, 7, 30, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expected, next!!.epochMillis)
    }

    @Test
    fun `disabled slots are excluded`() {
        val candidates = listOf(SlotCandidate(slot(8 * 60 - 30, enabled = false), group()))
        assertNull(calculator.next(candidates, now, zone))
    }

    @Test
    fun `same minute deduped keeping lowest orderIndex`() {
        val low = group(order = 0, id = 1)
        val high = group(order = 5, id = 2)
        val candidates = listOf(
            SlotCandidate(slot(9 * 60, groupId = 1), low),
            SlotCandidate(slot(9 * 60, groupId = 2), high),
        )
        val next = calculator.next(candidates, now, zone)
        assertEquals(1L, next!!.groupId)
    }

    @Test
    fun `nearest of several slots wins`() {
        val candidates = listOf(
            SlotCandidate(slot(10 * 60), group(id = 1)),
            SlotCandidate(slot(8 * 60 + 30), group(id = 2)),
            SlotCandidate(slot(12 * 60), group(id = 3)),
        )
        val next = calculator.next(candidates, now, zone)
        assertEquals(2L, next!!.groupId)
        assertEquals(8 * 60 + 30, next.slot.timeMinutes)
    }

    @Test
    fun `empty candidates return null`() {
        assertNull(calculator.next(emptyList(), now, zone))
    }

    @Test
    fun `crosses month boundary correctly`() {
        // 2026-08-31T16:00:00Z == 2026-09-01T00:00:00+08:00; slot at 00:30 is next month.
        val late = Instant.parse("2026-08-31T16:00:00Z")
        val candidates = listOf(SlotCandidate(slot(30), group()))
        val next = calculator.next(candidates, late, zone)
        val expected = ZonedDateTime.of(2026, 9, 1, 0, 30, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expected, next!!.epochMillis)
    }
}
