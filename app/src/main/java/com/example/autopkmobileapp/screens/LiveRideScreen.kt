package com.example.autopkmobileapp.screens

import android.os.SystemClock
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.autopkmobileapp.SpeedDisplay
import com.example.autopkmobileapp.SpeedUnit
import com.example.autopkmobileapp.components.ConnectionChip
import com.example.autopkmobileapp.components.MetricCard
import com.example.autopkmobileapp.components.Speedometer
import com.example.autopkmobileapp.convertSpeed
import com.example.autopkmobileapp.data.Ride
import com.example.autopkmobileapp.data.RideRepository
import com.example.autopkmobileapp.displayDistance
import com.example.autopkmobileapp.distanceUnitLabel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MPH_TO_MPS = 0.44704f
private const val TICK_MS = 500L
private const val GAUGE_MAX_MPH = 30f

@Composable
fun LiveRideScreen(
    speedDisplay: SpeedDisplay,
    unit: SpeedUnit,
    isConnected: Boolean,
    isConnecting: Boolean,
    currentSpeedMph: Float?,
    batteryPct: Int?,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val context = LocalContext.current
    val repository = remember(context) { RideRepository.get(context) }
    val scope = rememberCoroutineScope()

    var isRecording by remember { mutableStateOf(false) }
    var startedAtWall by remember { mutableLongStateOf(0L) }
    var startedAtElapsed by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var distanceMeters by remember { mutableFloatStateOf(0f) }
    var maxSpeedMph by remember { mutableFloatStateOf(0f) }

    val speedState = rememberUpdatedState(currentSpeedMph ?: 0f)

    LaunchedEffect(isRecording) {
        if (!isRecording) return@LaunchedEffect
        var lastTick = SystemClock.elapsedRealtime()
        while (true) {
            delay(TICK_MS)
            val now = SystemClock.elapsedRealtime()
            val dtSec = (now - lastTick) / 1000f
            lastTick = now
            durationMs = now - startedAtElapsed
            val s = speedState.value
            if (s > 0f) {
                distanceMeters += s * MPH_TO_MPS * dtSec
                if (s > maxSpeedMph) maxSpeedMph = s
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(contentPadding)
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Live Ride",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
                BatteryChip(batteryPct = batteryPct)
            }

            ConnectionChip(connected = isConnected, connecting = isConnecting)

            SpeedCard(
                speedDisplay = speedDisplay,
                speedMph = currentSpeedMph,
                unit = unit
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricCard(
                    title = "Time",
                    value = formatDurationMs(durationMs),
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "Distance",
                    value = String.format(
                        "%.2f %s",
                        displayDistance(distanceMeters, unit),
                        distanceUnitLabel(unit)
                    ),
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            RideControls(
                isConnected = isConnected,
                isConnecting = isConnecting,
                isRecording = isRecording,
                onConnect = onConnect,
                onDisconnect = onDisconnect,
                onStart = {
                    startedAtWall = System.currentTimeMillis()
                    startedAtElapsed = SystemClock.elapsedRealtime()
                    durationMs = 0L
                    distanceMeters = 0f
                    maxSpeedMph = 0f
                    isRecording = true
                },
                onStop = {
                    val finalDuration = durationMs.coerceAtLeast(0L)
                    val finalDistance = distanceMeters
                    val finalMax = maxSpeedMph
                    val avg = if (finalDuration > 0) {
                        val seconds = finalDuration / 1000f
                        val metersPerSecond = finalDistance / seconds
                        metersPerSecond / MPH_TO_MPS
                    } else 0f
                    val ride = Ride(
                        startedAt = startedAtWall,
                        durationMs = finalDuration,
                        distanceMeters = finalDistance,
                        avgSpeedMph = avg,
                        maxSpeedMph = finalMax
                    )
                    isRecording = false
                    scope.launch { repository.insert(ride) }
                }
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SpeedCard(
    speedDisplay: SpeedDisplay,
    speedMph: Float?,
    unit: SpeedUnit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Speed",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            when (speedDisplay) {
                SpeedDisplay.DIGITAL -> DigitalSpeed(speedMph = speedMph, unit = unit)
                SpeedDisplay.GAUGE -> Speedometer(
                    speed = convertSpeed(speedMph ?: 0f, unit),
                    maxSpeed = convertSpeed(GAUGE_MAX_MPH, unit),
                    unitLabel = unit.label
                )
            }
        }
    }
}

@Composable
private fun DigitalSpeed(speedMph: Float?, unit: SpeedUnit) {
    val value = if (speedMph == null) "--" else String.format("%.1f", convertSpeed(speedMph, unit))
    Row(
        modifier = Modifier.padding(vertical = 24.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = unit.label,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 14.dp)
        )
    }
}

@Composable
private fun BatteryChip(batteryPct: Int?) {
    val label = batteryPct?.let { "$it%" } ?: "\u2014"
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.BatteryFull,
            contentDescription = "Battery",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.size(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun RideControls(
    isConnected: Boolean,
    isConnecting: Boolean,
    isRecording: Boolean,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    if (!isConnected) {
        Button(
            onClick = onConnect,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) {
            Text(if (isConnecting) "Connecting\u2026" else "Connect to AutoPK")
        }
        return
    }

    if (!isRecording) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onDisconnect,
                modifier = Modifier.weight(1f).height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                Text("Disconnect")
            }
            Button(
                onClick = onStart,
                modifier = Modifier.weight(1f).height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text("Start ride")
            }
        }
    } else {
        Button(
            onClick = onStop,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) {
            Text("Stop and save ride")
        }
    }
}

private fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) {
        String.format("%d:%02d:%02d", h, m, s)
    } else {
        String.format("%02d:%02d", m, s)
    }
}
