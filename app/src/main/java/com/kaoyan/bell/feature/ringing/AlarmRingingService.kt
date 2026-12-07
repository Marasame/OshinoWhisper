package com.kaoyan.bell.feature.ringing

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import android.support.v4.media.session.MediaSessionCompat
import androidx.media.app.NotificationCompat.MediaStyle
import com.kaoyan.bell.R
import com.kaoyan.bell.core.audio.AudioPlayer
import com.kaoyan.bell.core.audio.BtStealManager
import com.kaoyan.bell.core.audio.HeadphoneMonitor
import com.kaoyan.bell.core.data.GroupRepository
import com.kaoyan.bell.core.data.SettingsRepo
import com.kaoyan.bell.core.model.HeadphoneState
import com.kaoyan.bell.core.model.NoHeadphoneBehavior
import com.kaoyan.bell.core.model.StopMode
import com.kaoyan.bell.core.scheduling.AlarmScheduler
import com.kaoyan.bell.core.scheduling.SnoozeUseCase
import com.kaoyan.bell.util.NotificationChannels
import com.kaoyan.bell.util.VibratorHelper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Plays the bell as a `mediaPlayback` foreground service (no 6-hour timeout,
 * no while-in-use prerequisite). Owns: high-priority CATEGORY_ALARM notification,
 * full-screen intent to [AlarmActivity], headphone-aware playback, and auto-stop.
 *
 * Android 15+ silently mutes audio played in the background when the app has no active
 * MediaSession (this app targets SDK 35). The ringing service therefore activates a
 * [MediaSessionCompat] and marks its notification as a media session via [MediaStyle],
 * so the system treats the bell as legitimate media playback even with the screen off.
 */
@AndroidEntryPoint
class AlarmRingingService : Service() {

    @Inject lateinit var repository: GroupRepository
    @Inject lateinit var settingsRepo: SettingsRepo
    @Inject lateinit var headphoneMonitor: HeadphoneMonitor
    @Inject lateinit var audioPlayer: AudioPlayer
    @Inject lateinit var snoozeUseCase: SnoozeUseCase

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var stopTimerJob: Job? = null
    private var currentSlotId = -1L
    private var currentGroupId = -1L
    private var mediaSession: MediaSessionCompat? = null
    private var ringWakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val slotId = intent?.getLongExtra(AlarmScheduler.EXTRA_SLOT_ID, -1L) ?: -1L
        val groupId = intent?.getLongExtra(AlarmScheduler.EXTRA_GROUP_ID, -1L) ?: -1L
        Log.i(
            TAG,
            "onStartCommand action=${intent?.action} slot=$slotId group=$groupId " +
                "pid=${android.os.Process.myPid()}",
        )

        // Dedupe: both the AlarmManager receiver and GuardService may fire the same bell.
        // If this slot is already ringing, keep the first ring going untouched.
        if (intent?.action == null && isRingingSameSlot(slotId)) {
            Log.d(TAG, "slot $slotId already ringing — ignoring duplicate start")
            return START_NOT_STICKY
        }

        when (intent?.action) {
            ACTION_STOP -> {
                stopRinging()
                return START_NOT_STICKY
            }
            ACTION_SNOOZE -> {
                snooze()
                stopRinging()
                return START_NOT_STICKY
            }
            else -> {
                currentSlotId = slotId
                currentGroupId = groupId
                RingingSlot.current = slotId
                RingingSlot.currentGroupId = groupId
                RingingSlot.visibleSlot = -1L
                ringingState.value = true
                activateMediaSession()
                acquireRingWakeLock()
                startForegroundInternal(slotId, groupId)
                startRinging(slotId, groupId)
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        clearRingingSlot()
        ringingState.value = false
        releaseRingWakeLock()
        deactivateMediaSession()
        super.onDestroy()
    }

    private fun startForegroundInternal(slotId: Long, groupId: Long) {
        val target = Intent(this, AlarmActivity::class.java)
            .putExtra(EXTRA_SLOT_ID, slotId)
            .putExtra(EXTRA_GROUP_ID, groupId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

        // A PendingIntent's identity is (requestCode, Intent.filterEquals), and filterEquals
        // deliberately ignores extras. Two intents that differ only in extras therefore MUST
        // NOT share a request code, or FLAG_UPDATE_CURRENT would fold them into one object
        // and the notification tap would keep clobbering the full-screen intent.
        val fullScreenPi = PendingIntent.getActivity(this, REQ_FULLSCREEN, target, PI_FLAGS)
        val contentPi = PendingIntent.getActivity(this, REQ_CONTENT, target, PI_FLAGS)

        // MediaStyle + active session marks this as a media session so the bell is
        // audible with the screen off on Android 15+.
        val mediaStyle = MediaStyle()
            .setMediaSession(mediaSession?.sessionToken)
            .setShowActionsInCompactView(0, 1)
        val notification = NotificationCompat.Builder(this, NotificationChannels.CHANNEL_ALARM)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle("铃声响起")
            .setContentText("耳语小忍")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setColor(0xFFF5C518.toInt())
            // Tapping the body used to do nothing at all, which left a user whose
            // full-screen page never surfaced with no way back to it. This is the one
            // stop route the platform guarantees on every OEM, so it must open the page.
            .setContentIntent(contentPi)
            // Lock-screen alarm: the default PRIVATE visibility would redact the body.
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setStyle(mediaStyle)
            .setFullScreenIntent(fullScreenPi, true)
            // The icon is NOT optional. A MediaStyle notification's action row is rendered
            // from the action icons, so addAction(0, ...) draws a zero-sized button and the
            // actions effectively vanish on MagicOS/HyperOS — verified on a Honor tablet.
            // Keep an icon on every action here.
            .addAction(R.drawable.ic_action_stop, "关闭闹钟", actionPendingIntent(ACTION_STOP))
            .addAction(R.drawable.ic_action_snooze, "稍后提醒", actionPendingIntent(ACTION_SNOOZE))
            .build()

        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
        )

        // Double insurance: some OEMs block full-screen intents, so raise the activity directly.
        runCatching {
            startActivity(
                Intent(this, AlarmActivity::class.java)
                    .putExtra(EXTRA_SLOT_ID, slotId)
                    .putExtra(EXTRA_GROUP_ID, groupId)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
        }.onFailure { Log.e(TAG, "startActivity(AlarmActivity) failed", it) }
    }

    /** Registers an active media session so Android 15+ lets background audio through. */
    private fun activateMediaSession() {
        runCatching {
            mediaSession?.release()
            mediaSession = MediaSessionCompat(this, TAG).apply {
                setFlags(
                    MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS or
                        MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS,
                )
                setCallback(object : MediaSessionCompat.Callback() {
                    override fun onStop() = stopRinging()

                    // A session that carries no PlaybackState is typically rendered by an
                    // OEM media card as a bare transport button, and the pause glyph is the
                    // usual one. The base class onPause is a NO-OP, so without this override
                    // that button silently does nothing. Nothing but a media card can send
                    // transport commands to a session with no controllers, and for a bell
                    // the only sensible meaning is "stop".
                    override fun onPause() = stopRinging()
                })
                setActive(true)
            }
            Log.d(TAG, "media session active=${mediaSession?.isActive}")
        }.onFailure { Log.e(TAG, "activateMediaSession failed", it) }
    }

    private fun acquireRingWakeLock() {
        if (ringWakeLock?.isHeld == true) return
        ringWakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kaoyanbell:ringing")
            .apply { acquire() }
    }

    private fun startRinging(slotId: Long, groupId: Long) {
        stopTimerJob?.cancel()
        scope.launch {
            val slot = if (slotId > 0) repository.getSlot(slotId) else null
            val settings = settingsRepo.settings.first()
            val headset = headphoneMonitor.current()
            val noHeadphone = headset == HeadphoneState.NONE
            val fallbackSpeaker =
                noHeadphone && settings.noHeadphoneBehavior == NoHeadphoneBehavior.FALLBACK_SPEAKER
            val stopMode = resolvedStopMode(slot, settings)
            Log.i(
                TAG,
                "startRinging headset=$headset noHeadphone=$noHeadphone " +
                    "fallbackSpeaker=$fallbackSpeaker stopMode=$stopMode uri=${slot?.ringtoneUri}",
            )

            when {
                !noHeadphone || fallbackSpeaker -> {
                    // Headphones in → media stream routed to the headset by the system.
                    // No headphone (speaker fallback) → alarm stream (DND-exempt).
                    // Bluetooth headset + steal setting → briefly occupy the call channel
                    // so a multipoint headset switches away from the other device to here.
                    // Never gates the ring; best-effort (adds up to ~1.5 s before playing).
                    if (headset == HeadphoneState.BLUETOOTH && settings.forceStealBtHeadset) {
                        runCatching { BtStealManager.nudge(this@AlarmRingingService) }
                            .onFailure { Log.e(TAG, "bt steal nudge failed", it) }
                    }
                    if (stopMode == StopMode.FULL_TRACK) {
                        // Play the ringtone exactly once; stop when the track ends.
                        audioPlayer.play(
                            slot?.ringtoneUri?.let(Uri::parse),
                            headphonesIn = !noHeadphone,
                            loop = false,
                            onComplete = { stopRinging() },
                        )
                    } else {
                        audioPlayer.play(slot?.ringtoneUri?.let(Uri::parse), headphonesIn = !noHeadphone)
                    }
                    if (slot?.vibrate != false && settings.vibrateWithRing) {
                        VibratorHelper.start(this@AlarmRingingService)
                    }
                }
                settings.noHeadphoneBehavior == NoHeadphoneBehavior.VIBRATE_ONLY -> {
                    VibratorHelper.start(this@AlarmRingingService)
                }
                else -> {
                    // SKIP: the notification + full-screen page already tells the user.
                }
            }

            // Auto-stop. FULL_TRACK normally stops from the completion callback, but that
            // callback can never arrive when no audio is actually played (VIBRATE_ONLY /
            // SKIP fall into the branches above without calling audioPlayer) or when the
            // URI fails to load. Without a cap the service then stays "ringing" forever —
            // and on a locked phone, where the page never surfaced, the user cannot even
            // tap 停止. Verified on vivo V2502A: a screen-off ring with no headphones sat
            // on the ringing notification until the app was force-stopped.
            val playedAudio = !noHeadphone || fallbackSpeaker
            val duration = when (stopMode) {
                StopMode.AUTO_DURATION ->
                    slot?.let { repository.getGroup(it.groupId)?.group?.autoDurationSeconds }
                        ?: settings.defaultDurationSec
                StopMode.FULL_TRACK ->
                    if (playedAudio) FULL_TRACK_SAFETY_SEC else settings.defaultDurationSec
                StopMode.MANUAL -> 0
                else -> 0
            }
            if (duration > 0) {
                stopTimerJob = scope.launch {
                    delay(duration * 1000L)
                    stopRinging()
                }
            }
        }
    }

    /** The effective stop mode: the group's own choice, or the app-wide default. */
    private suspend fun resolvedStopMode(
        slot: com.kaoyan.bell.core.model.BellSlot?,
        settings: SettingsRepo.Settings,
    ): StopMode {
        val group = slot?.let { repository.getGroup(it.groupId)?.group }
        return when (group?.stopMode) {
            StopMode.AUTO_DURATION, StopMode.FULL_TRACK, StopMode.MANUAL -> group.stopMode
            else -> settings.defaultStopMode
        }
    }

    private fun snooze() {
        snoozeUseCase.snooze(currentSlotId, currentGroupId)
    }

    fun stopRinging() {
        Log.i(TAG, "stopRinging")
        stopTimerJob?.cancel()
        audioPlayer.stop()
        VibratorHelper.stop(this)
        releaseRingWakeLock()
        deactivateMediaSession()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        clearRingingSlot()
        ringingState.value = false
        stopSelf()
    }

    private fun clearRingingSlot() {
        RingingSlot.current = -1L
        RingingSlot.currentGroupId = -1L
        RingingSlot.visibleSlot = -1L
    }

    private fun deactivateMediaSession() {
        runCatching {
            mediaSession?.let {
                it.setActive(false)
                it.release()
            }
        }
        mediaSession = null
    }

    private fun releaseRingWakeLock() {
        runCatching {
            if (ringWakeLock?.isHeld == true) ringWakeLock?.release()
        }
        ringWakeLock = null
    }

    private fun actionPendingIntent(action: String): PendingIntent =
        PendingIntent.getService(
            this,
            action.hashCode(),
            Intent(this, AlarmRingingService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    companion object {
        const val TAG = "KaoyanBell.Ring"
        const val ACTION_STOP = "com.kaoyan.bell.action.STOP"
        const val ACTION_SNOOZE = "com.kaoyan.bell.action.SNOOZE"
        const val EXTRA_SLOT_ID = "extra_slot_id"
        const val EXTRA_GROUP_ID = "extra_group_id"
        const val NOTIFICATION_ID = 100
        const val DEFAULT_SNOOZE_MINUTES = 5

        /** Hard cap for FULL_TRACK when the completion callback might never fire. */
        private const val FULL_TRACK_SAFETY_SEC = 600

        /** Must differ: see the PendingIntent identity note in [startForegroundInternal]. */
        private const val REQ_FULLSCREEN = 0
        private const val REQ_CONTENT = 1

        /**
         * FLAG_IMMUTABLE is mandatory at targetSdk 31+; FLAG_UPDATE_CURRENT refreshes the
         * extras on every re-arm. Deliberately NOT FLAG_CANCEL_CURRENT — that would
         * invalidate the previous intent, which can cancel one the system is still handling
         * in the window between one bell stopping and the next starting.
         */
        private val PI_FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        /** True while a bell is ringing; the ringing UI collects this to auto-dismiss. */
        val ringingState = MutableStateFlow(false)

        /** True when this service is already ringing [slotId]. Guards against double-start. */
        fun isRingingSameSlot(slotId: Long): Boolean =
            RingingSlot.current == slotId && ringingState.value
    }
}

/**
 * Live state of the currently ringing bell, readable from other components so the
 * ringing UI can be surfaced when the app is opened mid-ring (e.g. after the full-screen
 * launch was blocked on the lock screen).
 */
internal object RingingSlot {
    @Volatile
    var current: Long = -1L

    @Volatile
    var currentGroupId: Long = -1L

    /**
     * slotId whose [AlarmActivity] is currently started (i.e. on screen), or -1 when none.
     *
     * Deliberately a slot id rather than a boolean. [AlarmActivity] is `singleInstance`, so
     * one instance is reused across consecutive rings; recording *which* ring is on screen
     * lets its `onStop` clear the marker only while it still owns it, so a late callback
     * from a reused instance can never un-mark a newer ring.
     *
     * Read by [com.kaoyan.bell.MainActivity.surfaceRingingIfActive] to decide whether the
     * ringing page still needs to be raised.
     */
    @Volatile
    var visibleSlot: Long = -1L
}
