package com.kaoyan.bell.core.scheduling

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.AlarmManagerCompat
import com.kaoyan.bell.core.domain.NextAlarm
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The single scheduling entry point.
 *
 * Strategy (per the approved design):
 *  - One-shot [AlarmManager.setAlarmClock] only — never setRepeating(). The next bell
 *    is re-armed from AlarmReceiver (chained rescheduling).
 *  - setAlarmClock() is Doze-exempt and also exempts the app from the Android 12+
 *    background foreground-service start restriction.
 *  - All arms use one request code so re-arming is idempotent (overwrites the old alarm).
 */
@Singleton
class AlarmScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val alarmManager
        get() = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    /** Main next-bell alarm. */
    fun setAlarmClock(next: NextAlarm) {
        val pi = pendingIntent(REQUEST_MAIN, next.slot.id, next.groupId)
        val info = AlarmManager.AlarmClockInfo(next.epochMillis, null)
        alarmManager.setAlarmClock(info, pi)
    }

    /** Degraded scheduling when the user revoked exact alarms. */
    fun setInexactFallback(epochMillis: Long, slotId: Long, groupId: Long) {
        val pi = pendingIntent(REQUEST_MAIN, slotId, groupId)
        alarmManager.setWindow(AlarmManager.RTC_WAKEUP, epochMillis, 60_000L, pi)
    }

    /** Snooze: a second request code so it never overwrites the chained main alarm. */
    fun scheduleSnooze(epochMillis: Long, slotId: Long, groupId: Long) {
        val pi = pendingIntent(REQUEST_SNOOZE, slotId, groupId)
        val info = AlarmManager.AlarmClockInfo(epochMillis, null)
        alarmManager.setAlarmClock(info, pi)
    }

    /**
     * Redundancy net against OEMs that silently drop exact alarms for backgrounded
     * apps: an inexact wake-up ~90s after the main alarm. The receiver de-duplicates
     * against the main ring (see RingDedupe), so normally this never produces a sound.
     */
    fun scheduleBackup(epochMillis: Long, slotId: Long, groupId: Long) {
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_BACKUP,
            Intent(context, AlarmReceiver::class.java)
                .putExtra(EXTRA_SLOT_ID, slotId)
                .putExtra(EXTRA_GROUP_ID, groupId)
                .putExtra(EXTRA_IS_BACKUP, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarmManager.setWindow(
            AlarmManager.RTC_WAKEUP,
            epochMillis + BACKUP_DELAY_MS,
            BACKUP_WINDOW_MS,
            pi,
        )
    }

    fun cancelAll() {
        alarmManager.cancel(pendingIntent(REQUEST_MAIN, -1, -1))
        alarmManager.cancel(pendingIntent(REQUEST_SNOOZE, -1, -1))
        alarmManager.cancel(
            PendingIntent.getBroadcast(
                context,
                REQUEST_BACKUP,
                Intent(context, AlarmReceiver::class.java).putExtra(EXTRA_IS_BACKUP, true),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )
    }

    fun canScheduleExact(): Boolean = AlarmManagerCompat.canScheduleExactAlarms(alarmManager)

    private fun pendingIntent(requestCode: Int, slotId: Long, groupId: Long): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode,
            Intent(context, AlarmReceiver::class.java)
                .putExtra(EXTRA_SLOT_ID, slotId)
                .putExtra(EXTRA_GROUP_ID, groupId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    companion object {
        const val REQUEST_MAIN = 1001
        const val REQUEST_SNOOZE = 1002
        const val REQUEST_BACKUP = 1003

        const val EXTRA_SLOT_ID = "extra_slot_id"
        const val EXTRA_GROUP_ID = "extra_group_id"
        const val EXTRA_IS_BACKUP = "extra_is_backup"

        const val BACKUP_DELAY_MS = 90_000L
        const val BACKUP_WINDOW_MS = 20_000L
    }
}
