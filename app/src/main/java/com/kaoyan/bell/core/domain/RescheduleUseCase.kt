package com.kaoyan.bell.core.domain

import android.util.Log
import com.kaoyan.bell.core.data.GroupRepository
import com.kaoyan.bell.core.data.SettingsRepo
import com.kaoyan.bell.core.scheduling.AlarmScheduler
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single entry point that recomputes and re-arms the nearest bell.
 * Every data change (group edit, manual switch, slot add/remove, settings change)
 * must flow through this use case so exactly one `setAlarmClock` is in flight.
 */
@Singleton
class RescheduleUseCase @Inject constructor(
    private val repository: GroupRepository,
    private val settingsRepo: SettingsRepo,
    private val evaluator: GroupActivationEvaluator,
    private val calculator: NextAlarmCalculator,
    private val scheduler: AlarmScheduler,
) {

    suspend fun reschedule(
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ) {
        val groups = repository.getGroupsSnapshot()
        val active = evaluator.activeGroups(groups.map { it.group }, now.atZone(zone).toLocalDate())
        val activeIds = active.map { it.id }.toSet()
        val candidates = groups
            .filter { it.group.id in activeIds }
            .flatMap { gw -> gw.enabledSlots.map { SlotCandidate(it, gw.group) } }

        val next = calculator.next(candidates, now, zone)
        if (next == null) {
            scheduler.cancelAll()
            settingsRepo.setNextAlarm("", 0L, 0L, 0L)
            return
        }

        if (scheduler.canScheduleExact()) {
            scheduler.setAlarmClock(next)
        } else {
            // Degraded path (user revoked exact alarms): approximate window.
            scheduler.setInexactFallback(next.epochMillis, next.slot.id, next.groupId)
        }
        // Log.i, not d: vivo drops Log.d, and "was the alarm actually armed, and exact?" is
        // the first question every background-ring report comes down to.
        Log.i(
            TAG,
            "armed ${if (scheduler.canScheduleExact()) "EXACT" else "INEXACT"} at " +
                "${next.epochMillis} slot=${next.slot.id} group=${next.groupId}",
        )
        // Redundancy net: an inexact wake-up ~90s later in case the OEM drops the exact
        // alarm. The receiver de-duplicates so this normally stays silent.
        scheduler.scheduleBackup(next.epochMillis, next.slot.id, next.groupId)

        val text = formatNext(next, zone)
        settingsRepo.setNextAlarm(text, next.epochMillis, next.slot.id, next.groupId)
    }

    private fun formatNext(next: NextAlarm, zone: ZoneId): String {
        val zdt = Instant.ofEpochMilli(next.epochMillis).atZone(zone)
        val label = next.slot.label.ifBlank { "" }
        val hhmm = "%02d:%02d".format(zdt.hour, zdt.minute)
        return buildString {
            append(hhmm)
            if (label.isNotBlank()) append("  ").append(label)
            append("  · ").append(next.groupName)
        }
    }

    private companion object {
        const val TAG = "KaoyanBell.Schedule"
    }
}
