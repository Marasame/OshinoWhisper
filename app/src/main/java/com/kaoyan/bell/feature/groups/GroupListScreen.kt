package com.kaoyan.bell.feature.groups

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaoyan.bell.core.model.BellGroup
import com.kaoyan.bell.core.model.GroupWithSlots
import com.kaoyan.bell.core.model.SelectionMode

@Composable
fun GroupListScreen(
    onGroupClick: (Long) -> Unit,
    onAddGroup: () -> Unit,
    viewModel: GroupListViewModel = hiltViewModel(),
) {
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val activeIds by viewModel.activeIds.collectAsStateWithLifecycle()

    GroupListContent(
        groups = groups,
        activeIds = activeIds,
        onGroupClick = onGroupClick,
        onAddGroup = onAddGroup,
        onToggle = viewModel::toggleManual,
        onDelete = viewModel::deleteGroup,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupListContent(
    groups: List<GroupWithSlots>,
    activeIds: Set<Long>,
    onGroupClick: (Long) -> Unit,
    onAddGroup: () -> Unit,
    onToggle: (Long, Boolean) -> Unit,
    onDelete: (Long) -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<GroupWithSlots?>(null) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("铃声组") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddGroup) {
                Icon(Icons.Filled.Add, contentDescription = "新建铃声组")
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(groups, key = { it.group.id }) { gw ->
                GroupCard(
                    gw = gw,
                    active = gw.group.id in activeIds,
                    onToggle = { onToggle(gw.group.id, it) },
                    onClick = { onGroupClick(gw.group.id) },
                    onDelete = { pendingDelete = gw },
                )
            }
            if (groups.isEmpty()) {
                item { EmptyState(onAddGroup) }
            }
        }
    }

    // Native Material 3 confirmation before deleting a group.
    pendingDelete?.let { gw ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除铃声组？") },
            text = {
                Text(
                    "确定要删除「${gw.group.name.ifBlank { "未命名组" }}」吗？\n该组的所有时间点将一并删除，且无法恢复。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(gw.group.id)
                    pendingDelete = null
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupCard(
    gw: GroupWithSlots,
    active: Boolean,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(
            containerColor = if (active) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Leading bell mark.
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(
                        if (active) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.secondaryContainer,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Notifications,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = if (active) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        gw.group.name.ifBlank { "未命名组" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.size(6.dp))
                    ModeBadges(gw.group)
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "${gw.enabledSlots.size} 个时间点",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "删除",
                    tint = MaterialTheme.colorScheme.outline,
                )
            }
            Switch(
                checked = gw.group.isManualActive,
                onCheckedChange = onToggle,
            )
        }
    }
}

@Composable
private fun ModeBadges(group: BellGroup) {
    val badges = mutableListOf<String>()
    when (group.selectionMode) {
        SelectionMode.MANUAL -> badges += "手动"
        SelectionMode.WEEKDAY -> badges += "按星期"
        SelectionMode.DATE_RANGE -> badges += "按日期"
        SelectionMode.WEEKDAY_AND_DATE_RANGE -> badges += "星期+日期"
    }
    if (group.isDefault) badges += "兜底"
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        badges.forEach { badge ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                ),
            ) {
                Text(
                    badge,
                    Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

@Composable
private fun EmptyState(onAddGroup: () -> Unit) {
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
            "还没有铃声组",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "每一组是一套「时间段 × 铃声」的课表",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline,
        )
        Spacer(Modifier.height(16.dp))
        FilledTonalButton(onClick = onAddGroup) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text("新建铃声组")
        }
    }
}
