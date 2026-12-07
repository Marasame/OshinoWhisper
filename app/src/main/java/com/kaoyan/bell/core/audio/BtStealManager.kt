package com.kaoyan.bell.core.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Best-effort "steal the multipoint headset back to this phone" nudge.
 *
 * Multipoint headsets (incl. vivo 多设备流转) treat an HFP/SCO *call* channel as higher
 * priority than A2DP music, so a plain A2DP bell will NOT pull the headset away from
 * another device that is streaming media. The one event every multipoint headset
 * firmware preempts for is a call. This nudges the headset by briefly opening its SCO
 * (call) channel from this phone — a ~0.4 s voice-stream pulse — which pauses the other
 * device and switches audio here; the SCO is then released and the A2DP bell keeps
 * playing on this phone.
 *
 * Inherently best-effort and headset-firmware dependent. The ring must never depend on
 * it succeeding.
 */
object BtStealManager {

    private const val TAG = "KaoyanBell.BtSteal"

    /** Opens the headset's SCO channel for [holdMs], then restores normal routing. */
    suspend fun nudge(context: Context, holdMs: Long = 500): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            nudgeModern(context, holdMs)
        } else {
            nudgeLegacy(context, holdMs)
        }

    /**
     * API 31+: select the BT SCO device as the communication device and play a short
     * voice-stream pulse so the HFP call channel actually opens (the act that makes a
     * multipoint headset leave the other device), then restore normal routing.
     */
    private suspend fun nudgeModern(context: Context, holdMs: Long): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val sco = am.availableCommunicationDevices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        } ?: return false // headset not HFP-connected → nothing to steal via SCO
        val confirmed = AtomicBoolean(false)
        val listener = AudioManager.OnCommunicationDeviceChangedListener { device ->
            if (device?.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) confirmed.set(true)
        }
        am.addOnCommunicationDeviceChangedListener(context.mainExecutor, listener)
        return try {
            am.setCommunicationDevice(sco)
            val pulse = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(16_000)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(16_000 * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            runCatching { pulse.write(ByteArray(16_000 * 2), 0, 16_000 * 2) }
            pulse.play()
            delay(holdMs)
            runCatching { pulse.stop() }
            runCatching { pulse.release() }
            Log.d(TAG, "SCO confirmed=$confirmed")
            confirmed.get()
        } catch (t: Throwable) {
            Log.e(TAG, "nudgeModern failed", t)
            false
        } finally {
            runCatching { am.clearCommunicationDevice() }
            am.removeOnCommunicationDeviceChangedListener(listener)
        }
    }

    /** API 26-30: the classic startBluetoothSco() path. */
    @Suppress("DEPRECATION")
    private suspend fun nudgeLegacy(context: Context, holdMs: Long): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (!am.isBluetoothScoAvailableOffCall) return false
        am.startBluetoothSco()
        if (!waitForScoConnected(context, timeoutMs = 1_500)) {
            runCatching { am.stopBluetoothSco() }
            return false
        }
        return try {
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            am.isBluetoothScoOn = true
            delay(holdMs)
            true
        } finally {
            am.isBluetoothScoOn = false
            am.mode = AudioManager.MODE_NORMAL
            runCatching { am.stopBluetoothSco() }
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun waitForScoConnected(context: Context, timeoutMs: Long): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (am.mode == AudioManager.MODE_IN_COMMUNICATION && am.isBluetoothScoOn) return true
        val connected = CompletableDeferred<Boolean>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                if (intent?.action == AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED &&
                    intent.getIntExtra(AudioManager.EXTRA_SCO_AUDIO_STATE, -1) ==
                    AudioManager.SCO_AUDIO_STATE_CONNECTED
                ) {
                    connected.complete(true)
                }
            }
        }
        runCatching {
            context.registerReceiver(
                receiver,
                IntentFilter(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED),
            )
        }
        return try {
            withTimeoutOrNull(timeoutMs) { connected.await() } ?: false
        } finally {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
}
