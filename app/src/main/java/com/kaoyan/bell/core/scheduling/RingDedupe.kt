package com.kaoyan.bell.core.scheduling

import android.content.Context

/**
 * Persistent "did the main alarm already ring?" marker so the redundant backup alarm
 * (AlarmScheduler.scheduleBackup) stays silent when the main alarm fired normally —
 * even across process death (the state lives in SharedPreferences, not memory).
 */
object RingDedupe {

    private const val PREFS = "ring_meta"
    private const val KEY_LAST_RING_EPOCH = "last_ring_epoch"
    private const val DEDUPE_WINDOW_MS = 150_000L

    fun lastRangRecently(context: Context): Boolean {
        val last = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_RING_EPOCH, 0L)
        return last > 0L && System.currentTimeMillis() - last < DEDUPE_WINDOW_MS
    }

    fun markRang(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_RING_EPOCH, System.currentTimeMillis())
            .apply()
    }
}
