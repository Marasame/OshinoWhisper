package com.kaoyan.bell.core.scheduling

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.kaoyan.bell.core.di.SchedulingEntryPoint
import com.kaoyan.bell.feature.ringing.AlarmRingingService
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Fired by the [AlarmScheduler]'s setAlarmClock() PendingIntent.
 *
 * Deliberately NOT `@AndroidEntryPoint`: Hilt cannot inject into manifest-registered
 * receivers (the system instantiates them), so on the cold-start case — exactly the
 * "app was killed, alarm must still ring" case — injected fields would be null and the
 * chain re-arm would silently fail. Dependencies come from the app-level Hilt component
 * via [SchedulingEntryPoint], which works for cold-started manifest receivers.
 *
 * Order matters:
 *  1. De-duplicate the redundant backup alarm.
 *  2. Acquire a short WAKE_LOCK so aggressive OEM power managers don't freeze the
 *     process while the foreground service boots.
 *  3. Chain-reschedule the next bell (so one missed process won't kill the schedule).
 *  4. Start the ringing foreground service. Launching a FGS from an exact-alarm
 *     broadcast is explicitly exempt from the Android 12+ background-start restriction.
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val slotId = intent.getLongExtra(AlarmScheduler.EXTRA_SLOT_ID, -1L)
        val groupId = intent.getLongExtra(AlarmScheduler.EXTRA_GROUP_ID, -1L)
        val isBackup = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_BACKUP, false)
        // Log.i, not d: vivo/OriginOS silently drops Log.d from third-party apps, which made
        // the exact device where alarms fail the only one with no trace.
        Log.i(TAG, "onReceive slot=$slotId group=$groupId backup=$isBackup time=${System.currentTimeMillis()}")

        // The backup alarm fired. If the main alarm already rang within the window,
        // this is the normal redundant wake-up — drop it without a sound.
        if (isBackup && RingDedupe.lastRangRecently(context)) return
        RingDedupe.markRang(context)

        // Keep the CPU up while the FGS (and thus the ring) boots. Released after re-arm.
        val wakeLock = (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kaoyanbell:alarm_receiver")
            .apply { acquire(10_000L) }

        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            SchedulingEntryPoint::class.java,
        )
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                entryPoint.rescheduleUseCase().reschedule()
            } catch (_: Exception) {
                // Scheduling must never crash the receiver; the ringtone still fires.
            } finally {
                pendingResult.finish()
                runCatching { if (wakeLock.isHeld) wakeLock.release() }
            }
        }

        ContextCompat.startForegroundService(
            context,
            Intent(context, AlarmRingingService::class.java)
                .putExtra(AlarmScheduler.EXTRA_SLOT_ID, slotId)
                .putExtra(AlarmScheduler.EXTRA_GROUP_ID, groupId),
        )
        Log.i(TAG, "startForegroundService(AlarmRingingService) dispatched")
    }

    companion object {
        private const val TAG = "KaoyanBell.AlarmRecv"
    }
}
