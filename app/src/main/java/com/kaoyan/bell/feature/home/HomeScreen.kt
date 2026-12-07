package com.kaoyan.bell.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaoyan.bell.core.keepalive.AlarmReadinessChecker
import com.kaoyan.bell.ui.components.SectionHeader
import java.time.LocalTime

@Composable
fun HomeScreen(
    onEntryClick: (HomeViewModel.TimelineEntry) -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Permission state lives in system settings; re-read it whenever we come back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshReadiness() }
    HomeContent(state = state, onEntryClick = onEntryClick, onOpenSettings = onOpenSettings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeContent(
    state: HomeViewModel.UiState,
    onEntryClick: (HomeViewModel.TimelineEntry) -> Unit,
    onOpenSettings: () -> Unit,
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("耳语小忍") }) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                NextAlarmCard(
                    state = state,
                    onClick = {
                        if (state.nextAlarmGroupId > 0) {
                            onEntryClick(
                                HomeViewModel.TimelineEntry(
                                    timeMinutes = -1,
                                    label = "",
                                    groupName = "",
                                    ringtoneName = null,
                                    isUpcoming = true,
                                    groupId = state.nextAlarmGroupId,
                                ),
                            )
                        }
                    },
                )
            }

            if (state.permissionIssues.isNotEmpty()) {
                item { PermissionBanner(state.permissionIssues, onOpenSettings) }
            }

            if (!state.hasAnyGroup) {
                item { EmptyState() }
                return@LazyColumn
            }

            item { ActiveGroupsRow(state.activeGroupNames) }

            item {
                SectionHeader(
                    title = "今日铃声",
                    subtitle = if (state.isEmpty) null else "共 ${state.timeline.size} 个时间点",
                )
            }

            if (state.isEmpty) {
                item {
                    Text(
                        "当前生效的铃声组在今天没有安排。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            } else {
                items(state.timeline, key = { it.timeMinutes }) { entry ->
                    TimelineItem(entry, onClick = { onEntryClick(entry) })
                }
            }
        }
    }
}

/** Hero widget: the next bell as a big clock-style card. */
@Composable
private fun NextAlarmCard(
    state: HomeViewModel.UiState,
    onClick: () -> Unit,
) {
    val (time, rest) = splitNextAlarm(state.nextAlarmText)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (state.nextAlarmGroupId > 0) Modifier.clickable(onClick = onClick) else Modifier,
            ),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Filled.Notifications,
                contentDescription = null,
                modifier = Modifier.size(26.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "下次响铃",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
            )
            Spacer(Modifier.height(4.dp))
            if (state.nextAlarmText.isBlank()) {
                Text(
                    "未设置",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            } else {
                Text(
                    time,
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    textAlign = TextAlign.Center,
                )
                if (rest.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        rest,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** Splits "HH:mm  label · group" into the clock part and the descriptive part. */
private fun splitNextAlarm(text: String): Pair<String, String> {
    if (text.isBlank()) return "" to ""
    val m = Regex("^(\\d{1,2}:\\d{2})\\s*(.*)$").find(text)
    return if (m != null) m.groupValues[1] to m.groupValues[2] else "" to text
}

@Composable
private fun ActiveGroupsRow(names: List<String>) {
    if (names.isEmpty()) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        names.forEach { name ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                ),
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Filled.DateRange,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Text(
                        name,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineItem(
    entry: HomeViewModel.TimelineEntry,
    onClick: () -> Unit,
) {
    val time = LocalTime.of(entry.timeMinutes / 60, entry.timeMinutes % 60)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (entry.isUpcoming) 1f else 0.55f)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (entry.isUpcoming) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "%02d:%02d".format(time.hour, time.minute),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = if (entry.isUpcoming) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Column(Modifier.padding(start = 16.dp).weight(1f)) {
                Text(
                    entry.label.ifBlank { "未命名铃声" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    buildString {
                        append(entry.groupName)
                        if (!entry.ringtoneName.isNullOrBlank()) append(" · ").append(entry.ringtoneName)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            if (entry.isUpcoming) {
                Text(
                    "待响",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(end = 4.dp),
                )
            }
            Icon(
                Icons.Filled.Edit,
                contentDescription = "编辑",
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

/**
 * Loud, non-dismissible warning that the bell cannot be shown properly right now.
 *
 * Every issue listed here degrades silently at the platform level — the alarm still fires,
 * but no page pops up and nothing tells the user why, which is how "后台不响铃" bug reports
 * are produced. Tapping goes to the Settings tab, where each item opens its system page.
 */
@Composable
private fun PermissionBanner(
    issues: List<AlarmReadinessChecker.Issue>,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Row(Modifier.fillMaxWidth().padding(16.dp)) {
            Icon(Icons.Filled.Warning, contentDescription = null)
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "锁屏响铃可能不生效",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                issues.forEach { issue ->
                    Text("· ${issue.title}", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "点此去「设置 → 后台保活」逐项开启",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun EmptyState() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.AutoMirrored.Filled.List,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.outline,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "还没有任何铃声组",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "去「铃声组」新建一套课表铃声吧",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline,
        )
    }
}
