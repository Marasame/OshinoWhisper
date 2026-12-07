package com.kaoyan.bell.feature.ringing

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.kaoyan.bell.ui.theme.KaoyanBellTheme
import dagger.hilt.android.AndroidEntryPoint

/** Full-screen ringing page. Manifest flags wake the device and show it over the lock screen. */
@AndroidEntryPoint
class AlarmActivity : ComponentActivity() {

    private val viewModel: RingingViewModel by viewModels()
    private var slotId = -1L
    private var groupId = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Manifest flags cover API 26; the programmatic calls need API 27+.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        // The service sets ringingState before it posts the full-screen intent and before
        // the notification becomes tappable, so this only trips when the bell ended in the
        // window between the notification going up and the user tapping it. Degrade to
        // nothing rather than showing a ringing page for an alarm that is already over.
        if (!AlarmRingingService.ringingState.value) {
            finish()
            return
        }

        readExtras(intent)
        setContent {
            KaoyanBellTheme {
                RingingScreen(viewModel)
            }
        }
    }

    /**
     * `singleInstance` means re-raising this page lands here rather than in [onCreate].
     * Without this override the new extras are dropped and the page keeps showing whichever
     * ring it was originally created for.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readExtras(intent)
    }

    /**
     * Records which ring is on screen, for
     * [com.kaoyan.bell.MainActivity.surfaceRingingIfActive] to consult.
     *
     * onStart/onStop are used as a symmetric pair — onResume/onStop are not, so pairing them
     * would report "not visible" in windows where the page is visible but not interactive
     * (multi-window, a translucent system dialog, the keyguard animating away).
     */
    override fun onStart() {
        super.onStart()
        if (slotId > 0) RingingSlot.visibleSlot = slotId
    }

    override fun onStop() {
        // Only clear while this instance still owns the marker. The instance is reused
        // across consecutive rings, so a late onStop must never un-mark a newer one.
        if (RingingSlot.visibleSlot == slotId) RingingSlot.visibleSlot = -1L
        super.onStop()
    }

    /** Reads the ring identity, keeping the previous value for any extra that is absent. */
    private fun readExtras(intent: Intent?) {
        val incomingSlot = intent?.getLongExtra(AlarmRingingService.EXTRA_SLOT_ID, -1L) ?: -1L
        val incomingGroup = intent?.getLongExtra(AlarmRingingService.EXTRA_GROUP_ID, -1L) ?: -1L
        if (incomingSlot > 0) slotId = incomingSlot
        if (incomingGroup > 0) groupId = incomingGroup
        viewModel.load(slotId, groupId)
    }
}
