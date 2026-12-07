package com.kaoyan.bell.util

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Looping alarm-style vibration. Handles the API 31+ VibratorManager split. */
object VibratorHelper {

    private val PATTERN = longArrayOf(0, 500, 400, 500)

    fun start(context: Context) {
        getVibrator(context)?.let { v ->
            if (v.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createWaveform(PATTERN, 0))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(PATTERN, 0)
                }
            }
        }
    }

    fun stop(context: Context) {
        getVibrator(context)?.cancel()
    }

    private fun getVibrator(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
}
