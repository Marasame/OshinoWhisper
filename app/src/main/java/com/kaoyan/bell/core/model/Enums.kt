package com.kaoyan.bell.core.model

/**
 * How a bell group decides whether it is currently active.
 */
enum class SelectionMode {
    /** Only active while the user's manual switch is on. */
    MANUAL,

    /** Active on the weekdays whose bits are set in [BellGroup.weekdays]. */
    WEEKDAY,

    /** Active inside the [BellGroup.startEpochDay]..[BellGroup.endEpochDay] range. */
    DATE_RANGE,

    /** Active only when both weekday and date-range conditions match. */
    WEEKDAY_AND_DATE_RANGE,
}

/**
 * How a bell stops after firing.
 * [GLOBAL] means "follow the app-wide default" from settings.
 */
enum class StopMode {
    GLOBAL,
    AUTO_DURATION,

    /** Play the whole ringtone once (non-looping), then stop. For music ringtones. */
    FULL_TRACK,

    MANUAL,
}

/**
 * What to do when a bell fires but no headphone is connected.
 * Stored in Preferences DataStore, default [VIBRATE_ONLY].
 */
enum class NoHeadphoneBehavior {
    /** Vibrate only; do not play sound. */
    VIBRATE_ONLY,

    /** Play through the speaker as a last resort. */
    FALLBACK_SPEAKER,

    /** Skip silently (notification only, no sound/vibration). */
    SKIP,
}

/**
 * Current headphone output state exposed by the audio monitor.
 */
enum class HeadphoneState {
    BLUETOOTH,
    WIRED,
    NONE,
}
