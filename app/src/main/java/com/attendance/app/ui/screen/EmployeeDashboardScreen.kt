package com.attendance.app.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.attendance.app.model.AttendanceLog
import com.attendance.app.model.PunchType
import com.attendance.app.model.SecurityStatus
import com.attendance.app.ui.theme.AppColors
import com.attendance.app.viewmodel.EmployeeViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Cache SimpleDateFormat untuk hindari recreate tiap recompose
private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmployeeDashboardScreen(
    viewModel: EmployeeViewModel,
    onLogout: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    // Snackbar untuk success message
    LaunchedEffect(uiState.successMessage) {
        uiState.successMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessages()
        }
    }

    // Load today's logs on first composition
    LaunchedEffect(Unit) {
        viewModel.loadTodayLogs()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Employee Dashboard") },
                actions = {
                    IconButton(onClick = onLogout) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Logout")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ─── SECURITY STATUS CARD ─────────────────────
            item { SecurityStatusCard(uiState) }

            // ─── DISTANCE CARD ────────────────────────────
            item { DistanceStatusCard(uiState) }

            // ─── ERROR MESSAGE ────────────────────────────
            uiState.error?.let { error ->
                item {
                    ErrorCard(error) { viewModel.clearMessages() }
                }
            }

            // ─── PUNCH BUTTON ─────────────────────────────
            item { PunchButton(uiState, viewModel) }

            // ─── TODAY LOGS ───────────────────────────────
            item {
                Text(
                    text = "Today's Logs",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            if (uiState.todayLogs.isEmpty()) {
                item {
                    Text(
                        text = "No attendance records yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
            } else {
                items(uiState.todayLogs, key = { it.id }) { log ->
                    AttendanceLogItem(log)
                }
            }

            item { Spacer(modifier = Modifier.height(40.dp)) }
        }
    }
}

// ─── COMPONENTS ───────────────────────────────────────────

@Composable
private fun SecurityStatusCard(state: com.attendance.app.viewmodel.EmployeeUiState) {
    val (icon, title, color) = when {
        !state.securityStatus.isSecure -> Triple(
            Icons.Default.Security,
            "Security Alert",
            AppColors.dangerRed
        )
        state.isInRange -> Triple(
            Icons.Default.Security,
            "Secure & In Range",
            AppColors.secureGreen
        )
        else -> Triple(
            Icons.Default.Security,
            "Out of Range",
            AppColors.warningYellow
        )
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = color.copy(alpha = 0.1f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = color
                )
                if (!state.securityStatus.isSecure && state.securityStatus.failureReason != null) {
                    Text(
                        text = state.securityStatus.failureReason,
                        style = MaterialTheme.typography.bodySmall,
                        color = color.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}

@Composable
private fun DistanceStatusCard(state: com.attendance.app.viewmodel.EmployeeUiState) {
    val isInRange = state.distanceFromOffice <= state.geofence.radiusInMeters && state.distanceFromOffice >= 0f

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Distance from Office",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (state.distanceFromOffice >= 0f)
                    "${state.distanceFromOffice.toInt()} m / ${state.geofence.radiusInMeters.toInt()} m"
                else
                    "Waiting for GPS...",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = if (isInRange) AppColors.secureGreen else AppColors.warningYellow
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (isInRange) "You are within the geofence."
                else if (state.distanceFromOffice >= 0f)
                    "You are too far from the office."
                else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
            )
        }
    }
}

@Composable
private fun ErrorCard(error: String, onDismiss: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = AppColors.dangerRed.copy(alpha = 0.1f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Security,
                contentDescription = null,
                tint = AppColors.dangerRed,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = AppColors.dangerRed,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onDismiss) {
                Text("Dismiss", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun PunchButton(
    state: com.attendance.app.viewmodel.EmployeeUiState,
    viewModel: EmployeeViewModel
) {
    val punchLabel = when (state.lastPunchType) {
        PunchType.PUNCH_IN -> "PUNCH OUT"
        else -> "PUNCH IN"
    }

    Button(
        onClick = { viewModel.performPunch() },
        enabled = state.canPunch && !state.isLoading,
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp),
        shape = MaterialTheme.shapes.large,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (state.canPunch) AppColors.secureGreen else Color.Gray
        )
    ) {
        if (state.isLoading) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = Color.White,
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text("Processing...", style = MaterialTheme.typography.titleMedium)
            }
        } else {
            Text(
                text = punchLabel,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        }
    }
}

@Composable
private fun AttendanceLogItem(log: AttendanceLog) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Type badge
            val badgeColor = if (log.type == PunchType.PUNCH_IN)
                AppColors.secureGreen else AppColors.primaryBlue

            AssistChip(
                onClick = {},
                label = { Text(log.type.firestoreValue) },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = badgeColor.copy(alpha = 0.15f),
                    labelColor = badgeColor
                )
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = timeFormat.format(Date(log.timestamp)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
                Text(
                    text = "${log.distanceFromOffice.toInt()}m from office",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }

            // Security badge
            val secIcon = when (log.securityStatus) {
                SecurityStatus.VERIFIED_SECURE -> "✅"
                SecurityStatus.REJECTED_MOCK_GPS -> "📍❌"
                SecurityStatus.REJECTED_ROOTED -> "🔓❌"
                SecurityStatus.REJECTED_OUT_OF_BOUNDS -> "🗺️❌"
            }
            Text(text = secIcon, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
