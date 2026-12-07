package com.kaoyan.bell.core.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import com.kaoyan.bell.core.model.HeadphoneState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks the current headphone output state.
 *
 * Preferred: [AudioManager.getDevices] (covers wired + Bluetooth A2DP/SCO + USB).
 * Changes are observed via [AudioManager.registerAudioDeviceCallback] plus the sticky
 * [AudioManager.ACTION_HEADSET_PLUG] broadcast as a compatibility backstop.
 * (AudioManager.isWiredHeadsetOn() is deprecated and unreliable — not used.)
 */
@Singleton
class HeadphoneMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val audioManager
        get() = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _state = MutableStateFlow(detect())
    val state: StateFlow<HeadphoneState> = _state.asStateFlow()

    @Volatile
    private var started = false

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = refresh()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = refresh()
    }

    private val headsetPlugReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_HEADSET_PLUG) refresh()
        }
    }

    fun start() {
        if (started) return
        started = true
        audioManager.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
        // Android 14+ requires the exported flag even for system-only dynamic receivers.
        context.registerReceiver(
            headsetPlugReceiver,
            IntentFilter(AudioManager.ACTION_HEADSET_PLUG),
            Context.RECEIVER_EXPORTED, // Constant (0x2); ignored pre-API 26, safe on all.
        )
        refresh()
    }

    fun current(): HeadphoneState = _state.value

    /**
     * The physical headphone output device currently present, or null.
     * Used to force audio routing to the headphones (setPreferredDevice) — the
     * only way to guarantee "headphone-only" ringing on OEMs that route the
     * alarm stream to the speaker by default.
     */
    fun headphoneDevice(): AudioDeviceInfo? {
        val headphones = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter {
            when (it.type) {
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_DEVICE,
                -> true
                else -> false
            }
        }
        return headphones.firstOrNull()
    }

    private fun refresh() {
        _state.value = detect()
    }

    private fun detect(): HeadphoneState {
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        if (devices.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        }) return HeadphoneState.BLUETOOTH
        if (devices.any { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }) return HeadphoneState.WIRED
        return HeadphoneState.NONE
    }
}
