package com.kaoyan.bell.core.keepalive

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Aggressive keep-alive: requests a direct battery-optimization exemption.
 * (Domestic-only distribution; Play policy would reject REQUEST_IGNORE_BATTERY_OPTIMIZATIONS.)
 */
@Singleton
class BatteryOptimizationManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val powerManager
        get() = context.getSystemService(Context.POWER_SERVICE) as PowerManager

    fun isExempt(): Boolean =
        powerManager.isIgnoringBatteryOptimizations(context.packageName)

    /** Shows the system "allow battery optimization" dialog (may be a no-op on some OEMs). */
    fun requestExemption() {
        runCatching {
            val intent = Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    /** Opens the battery-optimization list so the user can whitelist the app manually. */
    fun openSettings() {
        runCatching {
            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
