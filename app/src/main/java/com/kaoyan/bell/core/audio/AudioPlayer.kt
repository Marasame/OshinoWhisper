package com.kaoyan.bell.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Looping bell playback via MediaPlayer.
 *
 * Stream choice is deliberate — tested on a vivo device where this is what works:
 *  - Headphones in ([headphonesIn] == true): use the MEDIA stream and let the system
 *    route it (BT A2DP / wired headset). The alarm stream carries FLAG_AUDIBILITY_ENFORCED
 *    and on many OEMs is hard-wired to the speaker, so playing on it never reaches
 *    headphones; and forcing an output device with [MediaPlayer.setPreferredDevice] was
 *    observed to make playback go completely silent on vivo. Media + natural routing is
 *    the combination that reliably lands on the headphones.
 *  - No headphones (only reached for the speaker-fallback behavior): use the ALARM stream
 *    — DND-exempt with its own dedicated volume.
 *
 * Audio focus is requested only as a HINT and is NEVER allowed to gate the ring:
 * on Android 15/16, requestAudioFocus can return FAILED for a background FGS with no
 * visible activity (issuetracker 375228130), and an alarm must ring regardless.
 */
@Singleton
class AudioPlayer @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private var mediaPlayer: MediaPlayer? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var focusListener: AudioManager.OnAudioFocusChangeListener? = null

    private val audioManager
        get() = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    /**
     * Starts playing [uri] (or the default system alarm tone when null).
     *
     * @param loop        Repeat forever; [FULL_TRACK] bells pass false so the audio
     *                    plays once and [onComplete] fires.
     * @param onComplete  Invoked when a non-looping playback finishes (its entire
     *                    duration was played through).
     */
    fun play(uri: Uri?, headphonesIn: Boolean, loop: Boolean = true, onComplete: (() -> Unit)? = null) {
        stop()
        val source = uri ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        val attrs = if (headphonesIn) {
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
        } else {
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        }
        requestFocusHint(attrs)
        runCatching {
            MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(context, source)
                isLooping = loop
                setOnPreparedListener {
                    Log.d(TAG, "prepared, starting uri=$source headphonesIn=$headphonesIn loop=$loop")
                    it.start()
                }
                if (!loop) {
                    setOnCompletionListener {
                        Log.d(TAG, "playback completed (full track played)")
                        onComplete?.invoke()
                    }
                }
                setOnErrorListener { _, what, extra ->
                    Log.e(TAG, "MediaPlayer error what=$what extra=$extra uri=$source")
                    false
                }
                prepareAsync()
            }.also { mediaPlayer = it }
        }.onFailure {
            // Unreadable/removed URI (e.g. revoked SAF permission) → fall back silently.
            Log.e(TAG, "play failed", it)
            mediaPlayer = null
        }
    }

    fun stop() {
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        abandonFocus()
    }

    /**
     * Requests audio focus but ignores the result. A bell must ring even if the request
     * fails (background FGS, no visible activity); the listener only stops on a hard,
     * exclusive loss — e.g. a phone call or another alarm taking over.
     */
    private fun requestFocusHint(attrs: AudioAttributes) {
        runCatching {
            focusListener?.let { runCatching { audioManager.abandonAudioFocus(it) } }
            focusListener = AudioManager.OnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS) {
                    Log.d(TAG, "audio focus hard loss — stopping")
                    stop()
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val builder = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(attrs)
                    .setOnAudioFocusChangeListener(focusListener!!)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    builder.setAcceptsDelayedFocusGain(true)
                }
                audioFocusRequest = builder.build()
                val result = audioManager.requestAudioFocus(audioFocusRequest!!)
                Log.d(TAG, "audio focus request result=$result")
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(focusListener!!, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            }
        }.onFailure { Log.e(TAG, "requestFocusHint failed", it) }
    }

    private fun abandonFocus() {
        runCatching {
            focusListener?.let { runCatching { audioManager.abandonAudioFocus(it) } }
            audioFocusRequest?.let { runCatching { audioManager.abandonAudioFocusRequest(it) } }
        }
        focusListener = null
        audioFocusRequest = null
    }

    private companion object {
        const val TAG = "KaoyanBell.Audio"
    }
}
