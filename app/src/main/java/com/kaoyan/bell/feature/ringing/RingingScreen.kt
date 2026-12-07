package com.kaoyan.bell.feature.ringing

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Full-screen ringing page (shown over the lock screen).
 *
 * Shows a custom background when one is configured (per-slot or global) — with a dark
 * scrim so the bell text stays legible — otherwise the primary-container backdrop.
 * The action buttons are pinned to the bottom with flexible widths, so nothing squeezes.
 */
@Composable
fun RingingScreen(viewModel: RingingViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val ringing by AlarmRingingService.ringingState.collectAsStateWithLifecycle()
    val activity = LocalContext.current as? android.app.Activity

    // Auto-dismiss the full-screen page once the service stops ringing.
    LaunchedEffect(ringing) {
        if (!ringing) activity?.finish()
    }

    val bgUri = state.bgImageUri?.takeIf { it.isNotBlank() }?.let(Uri::parse)
    val contentColor = if (bgUri != null) Color.White else MaterialTheme.colorScheme.onPrimaryContainer

    Box(modifier = Modifier.fillMaxSize()) {
        // Background layer.
        if (bgUri != null) {
            AsyncImage(
                model = bgUri,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
        } else {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primaryContainer))
        }

        // Content.
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))

            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(
                        if (bgUri != null) Color.White.copy(alpha = 0.9f)
                        else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Notifications,
                    contentDescription = null,
                    modifier = Modifier.size(36.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                state.slotLabel.ifBlank { "上课铃" },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = contentColor,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                state.bellTime.ifBlank { currentTime() },
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                textAlign = TextAlign.Center,
            )
            if (state.groupName.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    state.groupName,
                    style = MaterialTheme.typography.labelLarge,
                    color = contentColor.copy(alpha = 0.85f),
                )
            }
            val ringtoneName = state.ringtoneName
            if (!ringtoneName.isNullOrBlank()) {
                Text(
                    ringtoneName,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.7f),
                )
            }

            if (state.vibrateOnly) {
                Spacer(Modifier.height(16.dp))
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = Color.White.copy(alpha = 0.9f),
                    ),
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Filled.Notifications,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text("未检测到耳机，仅震动提醒", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = viewModel::stop,
                    modifier = Modifier.weight(1f).height(56.dp),
                ) {
                    Text("停止", style = MaterialTheme.typography.titleMedium)
                }
                FilledTonalButton(
                    onClick = viewModel::snooze,
                    modifier = Modifier.weight(1f).height(56.dp),
                ) {
                    Text("稍后提醒", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

private fun currentTime(): String =
    LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
