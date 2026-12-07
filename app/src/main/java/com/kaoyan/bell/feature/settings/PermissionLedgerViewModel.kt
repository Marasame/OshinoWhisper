package com.kaoyan.bell.feature.settings

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.AlarmManagerCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kaoyan.bell.core.keepalive.AlarmReadinessChecker
import com.kaoyan.bell.core.keepalive.BatteryOptimizationManager
import com.kaoyan.bell.core.keepalive.OemAutostartGuide
import com.kaoyan.bell.util.NotificationChannels
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Aggregates the five "make sure the bell actually rings" permission states. */
@HiltViewModel
class PermissionLedgerViewModel @Inject constructor(
    private val batteryOptimizationManager: BatteryOptimizationManager,
    private val oemAutostartGuide: OemAutostartGuide,
    private val readinessChecker: AlarmReadinessChecker,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    data class PermissionItem(
        val id: String,
        val title: String,
        val description: String,
        /**
         * true/false when the platform can actually be asked, **null when only the user can
         * tell**. The vendor background whitelist has no readable state — reporting it as a
         * plain false would show a permanent red warning for a setting that may well be on.
         */
        val granted: Boolean?,
    )

    data class UiState(val items: List<PermissionItem> = emptyList())

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    /** Non-null when no vendor page could be opened and manual steps should be shown. */
    private val _manualSteps = MutableStateFlow<String?>(null)
    val manualSteps: StateFlow<String?> = _manualSteps.asStateFlow()

    /**
     * Re-reads every permission state.
     *
     * Called on ON_RESUME, i.e. exactly while the Settings tab is animating in. Each check
     * below is a binder round-trip to a system service, so they are collected on the IO
     * dispatcher and published in one shot rather than blocking the incoming transition.
     */
    fun refresh() {
        viewModelScope.launch {
            _uiState.value = UiState(items = withContext(Dispatchers.IO) { collectItems() })
        }
    }

    private fun collectItems(): List<PermissionItem> {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val notificationsGranted = NotificationManagerCompat.from(context).areNotificationsEnabled()
        val exactAlarmGranted = AlarmManagerCompat.canScheduleExactAlarms(alarmManager)
        // Not canUseFullScreenIntent() directly — OriginOS reports true even while it
        // rejects the FSI; the checker cross-checks the raw app-op on vivo/iQOO.
        val fullScreenGranted = readinessChecker.isFullScreenIntentGranted()
        // A full-screen intent is only shown for an IMPORTANCE_HIGH channel. MagicOS has been
        // observed demoting this channel to IMPORTANCE_DEFAULT, after which the system drops
        // the FSI with "NO_FSI_NOT_IMPORTANT_ENOUGH" and the lock-screen page never appears.
        val alarmChannel = context.getSystemService(NotificationManager::class.java)
            .getNotificationChannel(NotificationChannels.CHANNEL_ALARM)
        val channelImportanceHigh = alarmChannel == null ||
            alarmChannel.importance >= NotificationManager.IMPORTANCE_HIGH
        val batteryExempt = batteryOptimizationManager.isExempt()
        val btGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        return buildList {
            add(PermissionItem("notification", "通知权限", "响铃通知与锁屏提醒依赖它", notificationsGranted))
            add(
                PermissionItem(
                    "channel",
                    "响铃通知级别",
                    "必须是「重要」；被系统降到「默认」时锁屏响铃页不会弹出",
                    channelImportanceHigh,
                ),
            )
            add(PermissionItem("exact", "精确闹钟权限", "闹钟到点准时触发（闹钟类应用自动授予）", exactAlarmGranted))
            add(PermissionItem("fsi", "全屏通知", "锁屏时全屏弹出响铃界面", fullScreenGranted))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(PermissionItem("bluetooth", "蓝牙连接权限", "响铃时抢回多设备蓝牙耳机", btGranted))
            }
            add(PermissionItem("battery", "电池优化豁免", "免除省电模式对闹钟投递的延迟", batteryExempt))
            // granted = null: no API exposes the vendor whitelist state, so we neither
            // claim it is on nor imply it is off.
            add(PermissionItem("autostart", "厂商自启动白名单", "防止手机厂商清理后台导致不响（本机：${Build.MANUFACTURER}）", null))
            // OriginOS keeps autostart and background power as two separate switches.
            val manufacturer = Build.MANUFACTURER.lowercase()
            if (manufacturer.contains("vivo") || manufacturer.contains("iqoo")) {
                add(
                    PermissionItem(
                        "oem_battery",
                        "后台耗电/冻结白名单",
                        "OriginOS 灭屏约 5 分钟后会冻结进程：需允许后台高耗电，并关闭智能后台冻结",
                        null,
                    ),
                )
            }
        }
    }

    fun requestBatteryExemption() = batteryOptimizationManager.requestExemption()

    /**
     * Opens the vendor autostart page, falling back to written instructions when this ROM
     * has no page we can reach — otherwise the button would silently do nothing, which is
     * exactly how this shipped broken.
     */
    fun openOemAutostart() {
        if (!oemAutostartGuide.launchAutostartSettings()) {
            _manualSteps.value = oemAutostartGuide.manualSteps()
        }
    }

    /** The vendor power page is a different switch from autostart on OriginOS. */
    fun openOemBatterySettings() {
        if (!oemAutostartGuide.launchBatterySettings()) {
            _manualSteps.value = oemAutostartGuide.manualSteps()
        }
    }

    /**
     * Opens this app's ring channel. A channel's importance can only be raised by the user —
     * there is no API to do it from code (the channel is immutable once created), so the app
     * routes the user to the exact page instead of pretending nothing is wrong.
     */
    fun openAlarmChannelSettings() {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .putExtra(Settings.EXTRA_CHANNEL_ID, NotificationChannels.CHANNEL_ALARM)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    fun dismissManualSteps() {
        _manualSteps.value = null
    }

    fun openExactAlarmSettings() {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    fun openFullScreenSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        Uri.parse("package:${context.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
}
