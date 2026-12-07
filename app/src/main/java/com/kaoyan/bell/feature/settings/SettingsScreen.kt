package com.kaoyan.bell.feature.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaoyan.bell.R
import com.kaoyan.bell.core.data.SettingsRepo
import com.kaoyan.bell.core.model.NoHeadphoneBehavior
import com.kaoyan.bell.core.model.StopMode
import com.kaoyan.bell.ui.components.BackgroundImageRow
import com.kaoyan.bell.ui.components.SectionHeader
import com.kaoyan.bell.ui.components.SettingSwitchRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    permissionViewModel: PermissionLedgerViewModel = hiltViewModel(),
    onAboutClick: () -> Unit = {},
) {
    val settings by settingsViewModel.settings.collectAsStateWithLifecycle()
    val permissions by permissionViewModel.uiState.collectAsStateWithLifecycle()
    val manualSteps by permissionViewModel.manualSteps.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Refresh permission status every time the screen (re)gains focus.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { permissionViewModel.refresh() }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { permissionViewModel.refresh() }

    val bluetoothLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { permissionViewModel.refresh() }

    Scaffold(
        topBar = { TopAppBar(title = { Text("设置") }) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionHeader(
                title = "响铃行为",
                subtitle = "停止方式、耳机与无耳机时的处理",
            )
            RingingSettingsCard(settings, settingsViewModel)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    BackgroundImageRow(
                        label = "全局响铃背景图",
                        uri = settings.globalBgUri,
                        onPicked = { settingsViewModel.setGlobalBgUri(it.toString()) },
                        onClear = { settingsViewModel.setGlobalBgUri(null) },
                    )
                    Text(
                        "全屏响铃页的背景图；单个时间点可单独设置覆盖全局",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            SettingSwitchRow(
                title = "响铃时抢回蓝牙耳机",
                subtitle = "耳机同时在另一台设备播放时，响铃会短暂占用通话通道，把多设备耳机抢回本机（视耳机型号尽力而为）",
                checked = settings.forceStealBtHeadset,
                onCheckedChange = { enabled ->
                    settingsViewModel.setForceStealBtHeadset(enabled)
                    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) !=
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        bluetoothLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    }
                },
            )

            Spacer(Modifier.size(4.dp))
            SectionHeader(
                title = "后台保活",
                subtitle = "保证锁屏、杀后台后依然准时响铃",
            )
            KeepAliveCard(permissions.items) { item ->
                when (item.id) {
                    "notification" -> notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    "channel" -> permissionViewModel.openAlarmChannelSettings()
                    "exact" -> permissionViewModel.openExactAlarmSettings()
                    "fsi" -> permissionViewModel.openFullScreenSettings()
                    "battery" -> permissionViewModel.requestBatteryExemption()
                    "autostart" -> permissionViewModel.openOemAutostart()
                    "oem_battery" -> permissionViewModel.openOemBatterySettings()
                    "bluetooth" -> bluetoothLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                }
            }
            // Shown only when this ROM has no autostart page we could open — better than a
            // button that quietly does nothing.
            manualSteps?.let { steps ->
                AlertDialog(
                    onDismissRequest = { permissionViewModel.dismissManualSteps() },
                    title = { Text("请手动开启后台白名单") },
                    text = { Text(steps) },
                    confirmButton = {
                        TextButton(onClick = { permissionViewModel.dismissManualSteps() }) {
                            Text("知道了")
                        }
                    },
                )
            }
            SettingSwitchRow(
                title = "常驻后台服务",
                subtitle = "以前台服务常驻，提高进程优先级；可在通知栏关闭",
                checked = settings.guardServiceEnabled,
                onCheckedChange = settingsViewModel::setGuardServiceEnabled,
            )

            Card(Modifier.fillMaxWidth().clickable(onClick = onAboutClick)) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("关于应用", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "版本、版权、服务条款与支持作者",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.outline,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RingingSettingsCard(
    settings: SettingsRepo.Settings,
    viewModel: SettingsViewModel,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("未检测到耳机时", style = MaterialTheme.typography.titleSmall)
            NoHeadphoneBehavior.entries.forEach { behavior ->
                RadioOption(
                    label = behavior.label(),
                    selected = settings.noHeadphoneBehavior == behavior,
                    onClick = { viewModel.setNoHeadphoneBehavior(behavior) },
                )
            }

            HorizontalDivider()
            Text("默认停止方式", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = settings.defaultStopMode == StopMode.AUTO_DURATION,
                    onClick = { viewModel.setDefaultStopMode(StopMode.AUTO_DURATION) },
                    label = { Text("固定时长自动停") },
                )
                FilterChip(
                    selected = settings.defaultStopMode == StopMode.FULL_TRACK,
                    onClick = { viewModel.setDefaultStopMode(StopMode.FULL_TRACK) },
                    label = { Text("播放完整音频") },
                )
                FilterChip(
                    selected = settings.defaultStopMode == StopMode.MANUAL,
                    onClick = { viewModel.setDefaultStopMode(StopMode.MANUAL) },
                    label = { Text("手动停止") },
                )
            }
            if (settings.defaultStopMode == StopMode.AUTO_DURATION) {
                Text("默认响铃时长：${settings.defaultDurationSec} 秒", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = settings.defaultDurationSec.toFloat(),
                    onValueChange = { viewModel.setDefaultDurationSec(it.toInt()) },
                    valueRange = 5f..120f,
                    steps = 22,
                )
            }

            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("响铃同时震动", style = MaterialTheme.typography.bodyLarge)
                    Text("耳机在响时是否叠加震动", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                }
                Switch(checked = settings.vibrateWithRing, onCheckedChange = viewModel::setVibrateWithRing)
            }
        }
    }
}

@Composable
private fun KeepAliveCard(
    items: List<PermissionLedgerViewModel.PermissionItem>,
    onAction: (PermissionLedgerViewModel.PermissionItem) -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items.forEach { item ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        when (item.granted) {
                            true -> Icons.Filled.Check
                            false -> Icons.Filled.Warning
                            // Unknown: no API exposes the vendor whitelist state, so show a
                            // neutral hint rather than a red warning we cannot justify.
                            null -> Icons.Filled.Info
                        },
                        contentDescription = null,
                        tint = when (item.granted) {
                            true -> MaterialTheme.colorScheme.primary
                            false -> MaterialTheme.colorScheme.error
                            null -> MaterialTheme.colorScheme.outline
                        },
                    )
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.bodyLarge)
                        Text(item.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                    }
                    OutlinedButton(onClick = { onAction(item) }) {
                        Text(if (item.granted == true) "已开启" else "去设置")
                    }
                }
            }
        }
    }
}

@Composable
private fun RadioOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

private fun NoHeadphoneBehavior.label(): String = when (this) {
    NoHeadphoneBehavior.VIBRATE_ONLY -> "仅震动（不发声）"
    NoHeadphoneBehavior.FALLBACK_SPEAKER -> "扬声器兜底外放"
    NoHeadphoneBehavior.SKIP -> "跳过本次"
}
