package com.kaoyan.bell.core.keepalive

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.kaoyan.bell.R
import com.kaoyan.bell.core.data.SettingsRepo
import com.kaoyan.bell.core.domain.RescheduleUseCase
import com.kaoyan.bell.core.scheduling.AlarmScheduler
import com.kaoyan.bell.core.scheduling.RingDedupe
import com.kaoyan.bell.feature.ringing.AlarmRingingService
import com.kaoyan.bell.util.NotificationChannels
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Aggressive keep-alive guardian (domestic channels). A long-lived `specialUse`
 * foreground service that:
 *  - holds a PARTIAL_WAKE_LOCK for its whole lifetime, so the process is never frozen
 *    and the in-process timer below fires precisely even with the screen off,
 *  - runs an IN-PROCESS exact timer to the next bell and starts the ringing service
 *    directly — a ring path that does not depend on AlarmManager delivery at all
 *    (covers OEMs that drop exact alarms for backgrounded apps),
 *  - periodically re-arms the next bell, self-healing any alarm that a vendor ROM
 *    dropped or that was lost across date/time-zone changes.
 *
 * The AlarmManager setAlarmClock → AlarmReceiver path stays as the system-level
 * backup for the "process fully killed anyway" case.
 */
@AndroidEntryPoint
class GuardService : Service() {

    @Inject lateinit var rescheduleUseCase: RescheduleUseCase
    @Inject lateinit var settingsRepo: SettingsRepo

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var rescheduleJob: Job? = null
    private var alarmWatcherJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(TAG, "onStartCommand pid=${android.os.Process.myPid()}")
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        )
        acquireWakeLock()
        startPeriodicReschedule()
        startAlarmWatcher()
        return START_STICKY
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kaoyanbell:guardian")
            .apply { acquire() }
        Log.i(TAG, "guardian wake lock held")
    }

    private fun startPeriodicReschedule() {
        if (rescheduleJob?.isActive == true) return
        rescheduleJob = scope.launch {
            while (isActive) {
                runCatching { rescheduleUseCase.reschedule() }
                delay(RESCHEDULE_INTERVAL_MS)
            }
        }
    }

    /**
     * In-process exact timer. Reads the armed next-bell epoch from Settings and fires
     * the ringing service directly when the wall clock reaches it. Re-checks every
     * few seconds so a reschedule (from the UI, receiver, or our own periodic task)
     * is picked up, and sleeps precisely to the target when the bell is close.
     */
    private fun startAlarmWatcher() {
        if (alarmWatcherJob?.isActive == true) return
        alarmWatcherJob = scope.launch {
            while (isActive) {
                runCatching {
                    val s = settingsRepo.settings.first()
                    val epoch = s.nextAlarmMillis
                    val now = System.currentTimeMillis()
                    if (epoch > 0) {
                        if (now >= epoch) {
                            if (!RingDedupe.lastRangRecently(this@GuardService)) {
                                RingDedupe.markRang(this@GuardService)
                                Log.i(TAG, "GUARD FIRING slot=${s.nextAlarmSlotId} group=${s.nextAlarmGroupId} at $now")
                                startRingingService(s.nextAlarmSlotId, s.nextAlarmGroupId)
                                runCatching { rescheduleUseCase.reschedule() }
                            }
                        } else {
                            val delta = epoch - now
                            delay(if (delta > POLL_MS) POLL_MS else delta)
                        }
                    } else {
                        delay(POLL_MS)
                    }
                }.onFailure { Log.e(TAG, "alarm watcher error", it) }
            }
        }
    }

    private fun startRingingService(slotId: Long, groupId: Long) {
        runCatching {
            ContextCompat.startForegroundService(
                this,
                Intent(this, AlarmRingingService::class.java)
                    .putExtra(AlarmScheduler.EXTRA_SLOT_ID, slotId)
                    .putExtra(AlarmScheduler.EXTRA_GROUP_ID, groupId),
            )
        }.onFailure { Log.e(TAG, "startRingingService failed", it) }
    }

    override fun onDestroy() {
        Log.d(TAG, "onDestroy")
        alarmWatcherJob?.cancel()
        rescheduleJob?.cancel()
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val largeIcon = runCatching {
            android.graphics.BitmapFactory.decodeResource(resources, R.drawable.ic_notification_large)
        }.getOrNull()
        return NotificationCompat.Builder(this, NotificationChannels.CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_guard_notification)
            .setLargeIcon(largeIcon)
            // Brand tint — otherwise the OEM renders the small icon in its own colour.
            .setColor(0xFFF5C518.toInt())
            .setContentTitle("小忍守护中(ง •̀_•́)ง")
            .setContentText("小忍正在守护闹钟后台服务，吾之主人务必按时休息哦！")
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    companion object {
        const val TAG = "KaoyanBell.Guard"
        const val NOTIFICATION_ID = 200
        private const val RESCHEDULE_INTERVAL_MS = 30 * 60 * 1000L
        private const val POLL_MS = 5_000L

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, GuardService::class.java),
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, GuardService::class.java))
        }
    }
}
