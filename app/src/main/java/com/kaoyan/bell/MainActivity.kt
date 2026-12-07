package com.kaoyan.bell

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.kaoyan.bell.core.data.SettingsRepo
import com.kaoyan.bell.core.domain.RescheduleUseCase
import com.kaoyan.bell.core.keepalive.BatteryOptimizationManager
import com.kaoyan.bell.core.keepalive.GuardService
import com.kaoyan.bell.feature.ringing.AlarmActivity
import com.kaoyan.bell.feature.ringing.AlarmRingingService
import com.kaoyan.bell.feature.ringing.RingingSlot
import com.kaoyan.bell.ui.BellApp
import com.kaoyan.bell.ui.theme.KaoyanBellTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var settingsRepo: SettingsRepo

    @Inject
    lateinit var rescheduleUseCase: RescheduleUseCase

    @Inject
    lateinit var batteryOptimizationManager: BatteryOptimizationManager

    /** Debounce state for [surfaceRingingIfActive]; see the note there. */
    private var lastSurfacedSlot = Long.MIN_VALUE
    private var lastSurfacedAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        lifecycleScope.launch {
            val settings = settingsRepo.settings.first()
            // Start the guardian from a foreground context only (Android 15 forbids it at boot).
            if (settings.guardServiceEnabled) GuardService.start(this@MainActivity)
            // Self-heal: re-arm the next bell on every app open (covers fresh install / restore).
            runCatching { rescheduleUseCase.reschedule() }
            // Aggressive keep-alive (domestic-only): ask for the battery-optimization
            // exemption once, the first time the app opens while not exempt.
            requestBatteryExemptionIfNeeded()
        }

        setContent {
            KaoyanBellTheme {
                BellApp()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        surfaceRingingIfActive()
    }

    override fun onResume() {
        super.onResume()
        surfaceRingingIfActive()
    }

    /**
     * If a bell is ringing but its full-screen page was never shown (e.g. the launch
     * was blocked while the screen was off), open it now so the user can stop the alarm.
     */
    private fun surfaceRingingIfActive() {
        if (!AlarmRingingService.ringingState.value) return
        val slot = RingingSlot.current
        if (slot <= 0) return
        // The page for this ring is already on screen — nothing to raise.
        if (RingingSlot.visibleSlot == slot) return
        // A singleTask activity raised from a stopped state receives both onNewIntent and
        // onResume, and AlarmActivity will not have reached onStart at either point, so
        // both would judge it "not visible" and fire their own startActivity. Debounce the
        // pairing; a different slot or a later attempt still goes through.
        val now = SystemClock.elapsedRealtime()
        if (slot == lastSurfacedSlot && now - lastSurfacedAt < SURFACE_DEBOUNCE_MS) return
        lastSurfacedSlot = slot
        lastSurfacedAt = now

        runCatching {
            startActivity(
                Intent(this, AlarmActivity::class.java)
                    .putExtra(AlarmRingingService.EXTRA_SLOT_ID, slot)
                    .putExtra(AlarmRingingService.EXTRA_GROUP_ID, RingingSlot.currentGroupId)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
        }.onFailure {
            // This used to be swallowed with no trace at all, which is part of why the
            // page silently never came back. Log.w, not Log.d — vivo filters Log.d.
            Log.w(TAG, "surfaceRingingIfActive: could not raise the ringing page", it)
        }
    }

    /** Shows the battery-optimization exemption dialog exactly once if still not exempt. */
    private fun requestBatteryExemptionIfNeeded() {
        if (batteryOptimizationManager.isExempt()) return
        val prefs = getSharedPreferences("keepalive_meta", MODE_PRIVATE)
        if (prefs.getBoolean(PREFS_BATTERY_PROMPTED, false)) return
        prefs.edit().putBoolean(PREFS_BATTERY_PROMPTED, true).apply()
        batteryOptimizationManager.requestExemption()
    }

    private companion object {
        const val TAG = "KaoyanBell.Main"
        const val PREFS_BATTERY_PROMPTED = "battery_exempt_prompted"
        const val SURFACE_DEBOUNCE_MS = 1_000L
    }
}
