package com.kaoyan.bell.core.scheduling

import com.kaoyan.bell.feature.ringing.AlarmRingingService
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Re-arms the same slot after a few minutes, still through setAlarmClock (Doze-exempt). */
@Singleton
class SnoozeUseCase @Inject constructor(
    private val scheduler: AlarmScheduler,
) {
    fun snooze(slotId: Long, groupId: Long, minutes: Int = AlarmRingingService.DEFAULT_SNOOZE_MINUTES) {
        val triggerAt = Instant.now().plus(minutes.toLong(), ChronoUnit.MINUTES)
        scheduler.scheduleSnooze(triggerAt.toEpochMilli(), slotId, groupId)
    }
}
