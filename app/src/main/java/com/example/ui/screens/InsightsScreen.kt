package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.database.DeviceEvent
import com.example.ui.JustHappenedViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsightsScreen(
    viewModel: JustHappenedViewModel,
    onNavigateBack: () -> Unit
) {
    val events by viewModel.filteredEvents.collectAsState()
    val scrollState = rememberScrollState()

    // 1. Compute Analytics locally
    val notificationCounts = remember(events) {
        events.filter { it.type == "NOTIFICATION_RECEIVED" && it.relatedAppName != null }
            .groupBy { it.relatedAppName!! }
            .map { it.key to it.value.size }
            .sortedByDescending { it.second }
            .take(3)
    }

    val backgroundActiveApps = remember(events) {
        events.filter { it.type == "APP_USAGE" && it.relatedAppName != null }
            .groupBy { it.relatedAppName!! }
            .map { it.key to it.value.size }
            .sortedByDescending { it.second }
            .take(3)
    }

    val chargerDisconnectCount = remember(events) {
        events.count { it.type == "CHARGER_DISCONNECTED" }
    }

    val bluetoothDisconnectCount = remember(events) {
        events.count { it.type == "BLUETOOTH_CHANGED" && it.description.contains("Disconnected", ignoreCase = true) }
    }

    val wifiDisconnectCount = remember(events) {
        events.count { it.type == "WIFI_CHANGED" && it.description.contains("Disconnected", ignoreCase = true) }
    }

    // Screen wake reasons
    val screenWakeTriggers = remember(events) {
        var notificationWakes = 0
        var chargerWakes = 0
        var otherWakes = 0

        val screenOnEvents = events.filter { it.type == "SCREEN_ON" }
        for (screenOn in screenOnEvents) {
            // Find what happened right before screenOn
            val precedingEvent = events.find { it.timestamp < screenOn.timestamp && (screenOn.timestamp - it.timestamp) < 5000 }
            if (precedingEvent != null) {
                when (precedingEvent.type) {
                    "NOTIFICATION_RECEIVED" -> notificationWakes++
                    "CHARGER_CONNECTED", "CHARGER_DISCONNECTED" -> chargerWakes++
                    else -> otherWakes++
                }
            } else {
                otherWakes++
            }
        }
        Triple(notificationWakes, chargerWakes, otherWakes)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Local Phone Insights", fontWeight = FontWeight.ExtraBold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            
            // Helpful Intro Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.05f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Analytics,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Text(
                        text = "These statistics are generated locally using device event logs stored inside your offline database. Wording is suggestive and cautious.",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Medium,
                            lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                        )
                    )
                }
            }

            // 1. Notification Leaders Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "NOTIFICATION LEADERS",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 1.sp
                        )
                    )
                    Text(
                        text = "Applications triggering the highest alerts",
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)),
                        modifier = Modifier.padding(bottom = 16.dp)
                    )

                    if (notificationCounts.isEmpty()) {
                        Text(
                            text = "No notification events captured yet.",
                            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                        )
                    } else {
                        val maxCount = notificationCounts.first().second.toFloat()
                        for ((appName, count) in notificationCounts) {
                            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(appName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                    Text("$count alerts", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { count / maxCount },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 2. Active Background Apps Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "BACKGROUND ACTIVITY LEADERS",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary,
                            letterSpacing = 1.sp
                        )
                    )
                    Text(
                        text = "Applications active most frequently",
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)),
                        modifier = Modifier.padding(bottom = 16.dp)
                    )

                    if (backgroundActiveApps.isEmpty()) {
                        Text(
                            text = "No application foreground usage captured yet. (Requires Usage Access permission).",
                            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)),
                            fontSize = 13.sp
                        )
                    } else {
                        val maxCount = backgroundActiveApps.first().second.toFloat()
                        for ((appName, count) in backgroundActiveApps) {
                            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(appName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                    Text("$count active states", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { count / maxCount },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = MaterialTheme.colorScheme.secondary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 3. Hardware / Connectivity Instabilities
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "HARDWARE & CONNECTION STABILITY",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.tertiary,
                            letterSpacing = 1.sp
                        )
                    )
                    Text(
                        text = "Detected instability counts",
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)),
                        modifier = Modifier.padding(bottom = 16.dp)
                    )

                    StabilityMetricRow(title = "Repeated Charger Disconnects", count = chargerDisconnectCount, unit = "blips") {
                        if (chargerDisconnectCount >= 2) "May indicate a loose cable connection or dusty socket port."
                        else "Normal charger connectivity recorded."
                    }
                    Divider(modifier = Modifier.padding(vertical = 12.dp))
                    StabilityMetricRow(title = "Bluetooth Device Dropouts", count = bluetoothDisconnectCount, unit = "disconnections") {
                        if (bluetoothDisconnectCount >= 2) "Possible device battery drain or out of range situations."
                        else "Stable Bluetooth connections recorded."
                    }
                    Divider(modifier = Modifier.padding(vertical = 12.dp))
                    StabilityMetricRow(title = "Wi-Fi Oscillation Rate", count = wifiDisconnectCount, unit = "disconnections") {
                        if (wifiDisconnectCount >= 2) "May indicate a weak Wi-Fi signal or router IP renewal loops."
                        else "No Wi-Fi disconnect issues detected."
                    }
                }
            }

            // 4. Common Screen Wake Reasons
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "WHAT WAKES YOUR SCREEN?",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            letterSpacing = 1.sp
                        )
                    )
                    Text(
                        text = "Common triggers activating your screen",
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)),
                        modifier = Modifier.padding(bottom = 16.dp)
                    )

                    val (notif, charger, other) = screenWakeTriggers
                    val total = notif + charger + other
                    if (total == 0) {
                        Text("No screen-on events registered in history.", style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)))
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            WakeReasonRow(reason = "Notification Alerts", count = notif, percentage = notif.toFloat() / total)
                            WakeReasonRow(reason = "Charger Plug/Unplug", count = charger, percentage = charger.toFloat() / total)
                            WakeReasonRow(reason = "User Press or Motion", count = other, percentage = other.toFloat() / total)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
fun StabilityMetricRow(
    title: String,
    count: Int,
    unit: String,
    suggestion: () -> String
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(2.dp))
            Text(suggestion(), style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)))
        }
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = "$count $unit",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = FontWeight.ExtraBold,
                color = if (count >= 2) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
            )
        )
    }
}

@Composable
fun WakeReasonRow(
    reason: String,
    count: Int,
    percentage: Float
) {
    val pctStr = (percentage * 100).toInt()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = reason,
            modifier = Modifier.width(160.dp),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
        )
        Spacer(modifier = Modifier.width(10.dp))
        LinearProgressIndicator(
            progress = { percentage },
            modifier = Modifier
                .weight(1f)
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = "$pctStr%",
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.width(36.dp),
            textAlign = TextAlign.End
        )
    }
}
