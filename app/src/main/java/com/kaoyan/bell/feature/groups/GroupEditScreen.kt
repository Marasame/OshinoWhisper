package com.kaoyan.bell.feature.groups

import android.app.Activity
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaoyan.bell.core.audio.RingtonePicker
import com.kaoyan.bell.core.domain.BellTemplate
import com.kaoyan.bell.core.model.BellSlot
import com.kaoyan.bell.core.model.SelectionMode
import com.kaoyan.bell.core.model.StopMode
import com.kaoyan.bell.ui.components.BackgroundImageRow
import com.kaoyan.bell.ui.components.SectionHeader
import java.time.LocalDate

private const val DAY_MILLIS = 86_400_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupEditScreen(
    groupId: String,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    viewModel: GroupEditViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // Top bar renders immediately (even while the group loads) so navigation feels
    // instant; the body is a LazyColumn so groups with many slots only compose the
    // visible ones instead of all cards at once (removes the entry stutter).
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (groupId == "new") "新建铃声组" else "编辑铃声组") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
                },
                actions = {
                    TextButton(onClick = { viewModel.save(onSaved) }, enabled = state.loaded) { Text("保存") }
                },
            )
        },
    ) { padding ->
        if (!state.loaded) {
            Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { GroupIdentitySection(viewModel, state.group.name, state.group.isManualActive) }

                item {
                    TemplateSection(
                        slotCount = state.slots.size,
                        onApplyTemplate = viewModel::applyTemplate,
                    )
                }

                item {
                    ModeSection(
                        mode = state.group.selectionMode,
                        onModeChange = viewModel::setSelectionMode,
                    )
                }
                if (state.group.selectionMode == SelectionMode.WEEKDAY ||
                    state.group.selectionMode == SelectionMode.WEEKDAY_AND_DATE_RANGE
                ) {
                    item { WeekdaySection(weekdays = state.group.weekdays, onToggle = viewModel::setWeekday) }
                }
                if (state.group.selectionMode == SelectionMode.DATE_RANGE ||
                    state.group.selectionMode == SelectionMode.WEEKDAY_AND_DATE_RANGE
                ) {
                    item {
                        DateRangeSection(
                            start = state.group.startEpochDay,
                            end = state.group.endEpochDay,
                            onRangeChange = viewModel::setDateRange,
                        )
                    }
                }

                item {
                    StopSection(
                        stopMode = state.group.stopMode,
                        duration = state.group.autoDurationSeconds,
                        onStopModeChange = viewModel::setStopMode,
                        onDurationChange = viewModel::setDuration,
                    )
                }

                item {
                    Card(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("设为默认兜底组", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "没有其他组生效时自动使用本组",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.outline,
                                )
                            }
                            Switch(checked = state.group.isDefault, onCheckedChange = viewModel::setDefault)
                        }
                    }
                }

                item {
                    SectionHeader(
                        title = "铃声时间点",
                        subtitle = "用箭头调整顺序 · 到点自动响铃",
                    )
                }
                items(
                    count = state.slots.size,
                    // Without a key the index *is* the key, so moving or deleting a row
                    // rebuilt every card below it — and each card's dialog and text-field
                    // state is remembered per slot, so that state moved with the index too.
                    // Saved slots key off their Room id; rows added in this session keep
                    // id == 0 until the first save, so those fall back to the index.
                    key = { index ->
                        val slot = state.slots.getOrNull(index)
                        // Mixed key types are fine (Long for saved rows, String for rows added
                        // in this session) as long as each is unique and stable per row.
                        val rowKey: Any = if (slot != null && slot.id != 0L) slot.id else "new-$index"
                        rowKey
                    },
                ) { index ->
                    val slot = state.slots[index]
                    SlotCard(
                        slot = slot,
                        canMoveUp = index > 0,
                        canMoveDown = index < state.slots.lastIndex,
                        onMoveUp = { viewModel.moveSlot(index, index - 1) },
                        onMoveDown = { viewModel.moveSlot(index, index + 1) },
                        onChange = { updated -> viewModel.updateSlot(index, updated) },
                        onRingtoneNameResolved = { viewModel.setRingtoneName(index, it) },
                        onDelete = { viewModel.removeSlot(index) },
                    )
                }
                item {
                    FilledTonalButton(
                        onClick = { viewModel.addSlot(currentMinutes()) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("添加时间点")
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupIdentitySection(
    viewModel: GroupEditViewModel,
    name: String,
    manualActive: Boolean,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = viewModel::setGroupName,
                label = { Text("组名称") },
                placeholder = { Text("如：冲刺期课表") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("启用本组", style = MaterialTheme.typography.titleSmall)
                    Text("手动开关，立即生效", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                }
                Switch(checked = manualActive, onCheckedChange = viewModel::setManualActive)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TemplateSection(
    slotCount: Int,
    onApplyTemplate: (BellTemplate) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<BellTemplate?>(null) }
    var showConfirm by remember { mutableStateOf(false) }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("预设模板", style = MaterialTheme.typography.titleSmall)
            Text(
                "一键生成整套时间段并自动命名，之后仍可自由编辑",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
            )
            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = it },
            ) {
                OutlinedTextField(
                    value = selected?.title ?: "自定义（不使用模板）",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("选择模板") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("自定义（不使用模板）") },
                        onClick = {
                            selected = null
                            expanded = false
                        },
                    )
                    BellTemplate.entries.forEach { template ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(template.title, style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        template.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.outline,
                                    )
                                }
                            },
                            onClick = {
                                selected = template
                                expanded = false
                                showConfirm = true
                            },
                        )
                    }
                }
            }
        }
    }

    if (showConfirm && selected != null) {
        val template = selected!!
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("应用「${template.title}」？") },
            text = {
                Text(
                    "将替换当前 ${slotCount} 个时间点为模板时间段（自动命名）。生成后你仍可自由增删、调整顺序与铃声。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showConfirm = false
                    onApplyTemplate(template)
                }) { Text("应用") }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) { Text("取消") }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModeSection(mode: SelectionMode, onModeChange: (SelectionMode) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("生效方式", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectionMode.entries.forEach { m ->
                FilterChip(
                    selected = mode == m,
                    onClick = { onModeChange(m) },
                    label = { Text(m.displayName()) },
                )
            }
        }
    }
}

private fun SelectionMode.displayName(): String = when (this) {
    SelectionMode.MANUAL -> "手动开关"
    SelectionMode.WEEKDAY -> "按星期"
    SelectionMode.DATE_RANGE -> "按日期区间"
    SelectionMode.WEEKDAY_AND_DATE_RANGE -> "星期+日期"
}

private val WEEKDAY_LABELS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeekdaySection(weekdays: Int, onToggle: (Int, Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("适用星期", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WEEKDAY_LABELS.forEachIndexed { index, label ->
                val bit = 1 shl index
                FilterChip(
                    selected = weekdays and bit != 0,
                    onClick = { onToggle(bit, weekdays and bit == 0) },
                    label = { Text(label) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateRangeSection(start: Long?, end: Long?, onRangeChange: (Long?, Long?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("适用日期区间", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DatePickerButton(label = "开始日期", epochDay = start) { onRangeChange(it, end) }
            DatePickerButton(label = "结束日期", epochDay = end) { onRangeChange(start, it) }
        }
        if (start != null && end != null) {
            if (end < start) {
                Text("结束日期早于开始日期", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            } else {
                Text(
                    "${LocalDate.ofEpochDay(start)} ~ ${LocalDate.ofEpochDay(end)}",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickerButton(label: String, epochDay: Long?, onPicked: (Long) -> Unit) {
    var showDialog by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { showDialog = true }) {
        Text(epochDay?.let { LocalDate.ofEpochDay(it).toString() } ?: label)
    }
    if (showDialog) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = epochDay?.times(DAY_MILLIS),
        )
        DatePickerDialog(
            onDismissRequest = { showDialog = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onPicked(it / DAY_MILLIS) }
                    showDialog = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) { Text("取消") }
            },
        ) { DatePicker(state = state) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StopSection(
    stopMode: StopMode,
    duration: Int,
    onStopModeChange: (StopMode) -> Unit,
    onDurationChange: (Int) -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("停止方式", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = stopMode == StopMode.GLOBAL,
                    onClick = { onStopModeChange(StopMode.GLOBAL) },
                    label = { Text("跟随全局设置") },
                )
                FilterChip(
                    selected = stopMode == StopMode.AUTO_DURATION,
                    onClick = { onStopModeChange(StopMode.AUTO_DURATION) },
                    label = { Text("固定时长自动停") },
                )
                FilterChip(
                    selected = stopMode == StopMode.FULL_TRACK,
                    onClick = { onStopModeChange(StopMode.FULL_TRACK) },
                    label = { Text("播放完整音频") },
                )
                FilterChip(
                    selected = stopMode == StopMode.MANUAL,
                    onClick = { onStopModeChange(StopMode.MANUAL) },
                    label = { Text("手动停止") },
                )
            }
            if (stopMode == StopMode.AUTO_DURATION) {
                Text("响铃时长：${duration} 秒", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = duration.toFloat(),
                    onValueChange = { onDurationChange(it.toInt()) },
                    valueRange = 5f..120f,
                    steps = 22,
                )
            }
        }
    }
}


@Composable
private fun SlotCard(
    slot: BellSlot,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onChange: (BellSlot) -> Unit,
    onRingtoneNameResolved: (String) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Card(
        modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = slot.label,
                        onValueChange = { onChange(slot.copy(label = it)) },
                        label = { Text("名称") },
                        placeholder = { Text("如：第1节") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.size(8.dp))
                    TimePickerButton(minutes = slot.timeMinutes) { onChange(slot.copy(timeMinutes = it)) }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = "删除时间点")
                    }
                }
                SlotRingtoneRow(
                    ringtoneUri = slot.ringtoneUri,
                    ringtoneName = slot.ringtoneName,
                    onRingtonePicked = { uri ->
                        // Record the choice straight away so the label reflects it without
                        // waiting on a provider round-trip. Clearing the stale name drops the
                        // text to the URI-based branch below until the new one arrives.
                        onChange(slot.copy(ringtoneUri = uri.toString(), ringtoneName = null))
                        // Resolving a name queries the media provider and may open the audio
                        // file, so keep it off the main thread.
                        scope.launch {
                            val name = withContext(Dispatchers.IO) {
                                RingtonePicker.resolveName(context, uri)
                            }
                            onRingtoneNameResolved(name)
                        }
                    },
                )
                BackgroundImageRow(
                    label = "响铃背景图",
                    uri = slot.bgImageUri,
                    onPicked = { onChange(slot.copy(bgImageUri = it.toString())) },
                    onClear = { onChange(slot.copy(bgImageUri = null)) },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("响铃同时震动", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = slot.vibrate, onCheckedChange = { onChange(slot.copy(vibrate = it)) })
                }
            }
            // Reorder arrows.
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                    Icon(
                        Icons.Filled.KeyboardArrowUp,
                        contentDescription = "上移",
                        tint = if (canMoveUp) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.outlineVariant,
                    )
                }
                IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = "下移",
                        tint = if (canMoveDown) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.outlineVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SlotRingtoneRow(
    ringtoneUri: String?,
    ringtoneName: String?,
    onRingtonePicked: (Uri) -> Unit,
) {
    val context = LocalContext.current
    val systemLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.let { data ->
                androidx.core.content.IntentCompat.getParcelableExtra(
                    data,
                    RingtoneManager.EXTRA_RINGTONE_PICKED_URI,
                    Uri::class.java,
                )
            }
            uri?.let { onRingtonePicked(it) }
        }
    }
    val safLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri?.let {
            RingtonePicker.takePersistableReadPermission(context, it)
            onRingtonePicked(it)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            // Key off the URI, not the name. The name is a denormalised cache that can
            // legitimately come back blank (provider exposes no title / OEM picker returns
            // an opaque URI); reporting "default" for a ringtone that is in fact set makes
            // the app misdescribe itself.
            when {
                !ringtoneName.isNullOrBlank() -> "铃声：$ringtoneName"
                !ringtoneUri.isNullOrBlank() -> "铃声：${RingtonePicker.FALLBACK_NAME}"
                else -> "铃声：默认系统闹钟声"
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        Row {
            TextButton(onClick = { systemLauncher.launch(RingtonePicker.systemPickerIntent()) }) { Text("系统铃声") }
            TextButton(onClick = { safLauncher.launch(arrayOf("audio/*")) }) { Text("本地音频") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerButton(minutes: Int, onChange: (Int) -> Unit) {
    var show by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { show = true }) {
        Text("%02d:%02d".format(minutes / 60, minutes % 60))
    }
    if (show) {
        val state = rememberTimePickerState(
            initialHour = minutes / 60,
            initialMinute = minutes % 60,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { show = false },
            confirmButton = {
                TextButton(onClick = {
                    onChange(state.hour * 60 + state.minute)
                    show = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { show = false }) { Text("取消") } },
            text = { TimePicker(state = state) },
        )
    }
}

private fun currentMinutes(): Int = java.time.LocalTime.now().hour * 60 + java.time.LocalTime.now().minute
