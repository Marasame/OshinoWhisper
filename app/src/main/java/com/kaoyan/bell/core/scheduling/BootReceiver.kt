package com.kaoyan.bell.core.scheduling

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.kaoyan.bell.core.di.SchedulingEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Re-arms the next bell after boot, time/time-zone changes, or app upgrade.
 * Android 15 forbids starting a foreground service from a BOOT_COMPLETED receiver,
 * so this receiver ONLY reschedules — never starts the ringing service.
 *
 * Uses [SchedulingEntryPoint] instead of @AndroidEntryPoint so the re-arm actually
 * runs on a cold start (Hilt cannot inject into manifest-registered receivers).
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        // Protected broadcasts only — ignore anything else.
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED, // broadcast string is "android.intent.action.TIME_SET"
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            // Granting/revoking SCHEDULE_EXACT_ALARM must immediately re-arm: otherwise a bell
            // that had degraded to setWindow() stays inexact until the next launch.
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            -> Unit
            else -> return
        }
        Log.i(TAG, "rescheduling after ${intent.action}")
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            SchedulingEntryPoint::class.java,
        )
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                entryPoint.rescheduleUseCase().reschedule()
            } catch (_: Exception) {
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        const val TAG = "KaoyanBell.Boot"
    }
}
