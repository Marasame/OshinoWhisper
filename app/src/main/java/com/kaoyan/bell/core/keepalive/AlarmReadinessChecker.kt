package com.kaoyan.bell.core.keepalive

import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.Process
import androidx.core.app.AlarmManagerCompat
import androidx.core.app.NotificationManagerCompat
import com.kaoyan.bell.util.NotificationChannels
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Answers one question: **can the next bell actually be seen and heard right now?**
 *
 * Everything here is a platform state that silently degrades the ring instead of throwing:
 *
 *  - The full-screen intent. Since Android 14 (targetSdk 34+) `USE_FULL_SCREEN_INTENT` is
 *    app-op gated. A sideloaded build starts at `default`, and the system then *rejects* the
 *    full-screen intent — `dumpsys notification` records a `rejectTime` at the exact moment
 *    of the ring — so with the screen off the ringing page never comes up. The background
 *    `startActivity` fallback cannot cover this on Android 12+, which blocks activity starts
 *    from the background.
 *  - The alarm notification channel. MagicOS has been observed demoting `alarm_ringing` from
 *    IMPORTANCE_HIGH to IMPORTANCE_DEFAULT. A full-screen intent is only shown for a HIGH
 *    channel, so a demoted channel silently kills the lock-screen page.
 *  - Notifications and exact alarms, as before.
 *
 * The vendor background whitelists cannot be read, so they are not included — see
 * [OemAutostartGuide] for the user-driven part.
 */
@Singleton
class AlarmReadinessChecker @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    data class Issue(
        /** Matches the ledger item id so the Settings tab can route the tap. */
        val id: String,
        val title: String,
        val detail: String,
    )

    private val notificationManager
        get() = context.getSystemService(NotificationManager::class.java)

    fun issues(): List<Issue> = buildList {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            add(
                Issue(
                    id = "notification",
                    title = "通知权限没有开启",
                    detail = "响铃页和提醒都依赖通知，开启后才会显示",
                ),
            )
        }

        val alarmManager = context.getSystemService(AlarmManager::class.java)
        if (!AlarmManagerCompat.canScheduleExactAlarms(alarmManager)) {
            add(
                Issue(
                    id = "exact",
                    title = "「闹钟和提醒」没有授权",
                    detail = "系统会把闹钟延后投递，请允许本应用的精确闹钟",
                ),
            )
        }

        if (!isFullScreenIntentGranted()) {
            add(
                Issue(
                    id = "fsi",
                    title = "「全屏通知」没有开启",
                    detail = "锁屏或熄屏时不会自动弹出响铃页，只会有通知",
                ),
            )
        }

        // The channel cannot be re-raised by code once the user/ROM locked it; only the
        // user can. Detect it so the app stops pretending the ring is healthy.
        val channel = notificationManager.getNotificationChannel(NotificationChannels.CHANNEL_ALARM)
        if (channel != null && channel.importance < NotificationManager.IMPORTANCE_HIGH) {
            add(
                Issue(
                    id = "channel",
                    title = "响铃通知被降低到「默认」",
                    detail = "通知级别不是「重要」，锁屏响铃页不会弹出，请调回「重要」",
                ),
            )
        }
    }

    /**
     * The one permission whose public API lies on some ROMs.
     *
     * A/B on vivo V2502A / Android 16 (same app, same bell, screen off):
     *  - app-op `default`: ring fires, screen wakes, `USE_FULL_SCREEN_INTENT` gets a
     *    `rejectTime`, **no page** — the reported "闹钟没响".
     *  - app-op `allow`: `Displayed ...AlarmActivity for user 0: +141ms`.
     * But `canUseFullScreenIntent()` returned `true` in BOTH cases on this ROM, so the
     * documented API cannot be trusted there. Cross-check the raw op on vivo/iQOO only:
     * MagicOS keeps the op at `default` even after its own switch is turned on (verified on
     * HONOR), so a blanket raw-op check would leave a permanent warning there.
     */
    fun isFullScreenIntentGranted(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val byApi = notificationManager.canUseFullScreenIntent()
        if (!isVivoFamily()) return byApi
        val mode = runCatching {
            context.getSystemService(AppOpsManager::class.java).unsafeCheckOpNoThrow(
                // No public AppOpsManager constant for this op on compileSdk 35; the string
                // is the platform's own op name (see AppOpsManager.OP_USE_FULL_SCREEN_INTENT,
                // @SystemApi).
                "android:use_full_screen_intent",
                Process.myUid(),
                context.packageName,
            )
        }.getOrDefault(AppOpsManager.MODE_DEFAULT)
        return byApi && mode == AppOpsManager.MODE_ALLOWED
    }

    private fun isVivoFamily(): Boolean {
        val manufacturer = Build.MANUFACTURER.lowercase()
        return manufacturer.contains("vivo") || manufacturer.contains("iqoo") ||
            Build.BRAND.lowercase().contains("iqoo")
    }
}
