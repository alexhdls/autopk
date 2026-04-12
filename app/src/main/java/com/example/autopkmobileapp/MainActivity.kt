package com.example.autopkmobileapp

import android.app.Activity
import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.autopkmobileapp.ui.theme.AutoPKMobileAppTheme
import com.example.autopkmobileapp.ui.theme.ThemeMode
import kotlinx.coroutines.delay

private fun blePermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT
        )
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

private fun hasAllBlePermissions(context: Context, perms: Array<String>): Boolean =
    perms.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

private fun Context.findComponentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is android.content.ContextWrapper -> baseContext.findComponentActivity()
    else -> null
}

private fun formatRideTime(totalSeconds: Long): String {
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return String.format("%02d:%02d:%02d", h, m, s)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            var themeMode by remember {
                mutableStateOf(UserPreferences.getThemeMode(this@MainActivity))
            }
            AutoPKMobileAppTheme(themeMode = themeMode) {
                AutoPKDashboardScreen(
                    themeMode = themeMode,
                    onThemeModeChange = { new ->
                        themeMode = new
                        UserPreferences.setThemeMode(this@MainActivity, new)
                    }
                )
            }
        }
    }
}

@Composable
fun ConnectionIndicator(connected: Boolean) {
    val color = if (connected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline
    }
    Box(
        modifier = Modifier
            .size(12.dp)
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
fun AutoPKDashboardScreen(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeModeChange: (ThemeMode) -> Unit = {},
) {
    val context = LocalContext.current
    val activity = context.findComponentActivity()

    var isConnected by remember { mutableStateOf(false) }
    var isConnecting by remember { mutableStateOf(false) }
    var speedMph by remember { mutableStateOf<Float?>(null) }
    var batteryPct by remember { mutableStateOf<Int?>(null) }
    var rideDisplay by remember { mutableStateOf("00:00:00") }

    val bleClient = remember(activity) {
        if (activity == null) return@remember null
        BleTelemetryClient(
            context = activity.applicationContext,
            onConnectionState = { connected ->
                isConnected = connected
                if (!connected) {
                    isConnecting = false
                    speedMph = null
                    batteryPct = null
                }
            },
            onTelemetry = { speed, battery ->
                speedMph = speed
                batteryPct = battery
            }
        )
    }

    DisposableEffect(bleClient) {
        onDispose { bleClient?.release() }
    }

    LaunchedEffect(isConnected) {
        if (!isConnected) {
            rideDisplay = "00:00:00"
            return@LaunchedEffect
        }
        val start = SystemClock.elapsedRealtime()
        while (true) {
            delay(1000)
            val sec = (SystemClock.elapsedRealtime() - start) / 1000
            rideDisplay = formatRideTime(sec)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val allOk = grants.values.all { it }
        if (!allOk || activity == null || bleClient == null) {
            isConnecting = false
        } else {
            val adapter =
                (activity.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
            if (adapter?.isEnabled == true) {
                isConnecting = true
                bleClient.connect()
            } else {
                isConnecting = false
            }
        }
    }

    val enableBluetoothLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK || activity == null || bleClient == null) {
            isConnecting = false
        } else {
            val perms = blePermissions()
            if (hasAllBlePermissions(activity, perms)) {
                isConnecting = true
                bleClient.connect()
            } else {
                permissionLauncher.launch(perms)
            }
        }
    }

    fun beginConnect() {
        val act = activity ?: return
        val client = bleClient ?: return
        val adapter =
            (act.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
        if (adapter == null || !adapter.isEnabled) {
            isConnecting = true
            enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            return
        }
        val perms = blePermissions()
        if (!hasAllBlePermissions(act, perms)) {
            isConnecting = true
            permissionLauncher.launch(perms)
            return
        }
        isConnecting = true
        client.connect()
    }

    fun beginDisconnect() {
        bleClient?.disconnect()
        isConnecting = false
    }

    val batteryText = batteryPct?.let { "$it%" } ?: "—"
    val speedText = speedMph?.let { String.format("%.1f mph", it) } ?: "—"
    val statusLabel = when {
        isConnected -> "Connected"
        isConnecting -> "Connecting…"
        else -> "Disconnected"
    }
    val statusConnectedDot = isConnected

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Auto",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "PK",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = " Dashboard",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Text(
                    text = "SmartDrive Telemetry",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            MetricCard(title = "Battery Level", value = batteryText)
            MetricCard(title = "Wheel Speed", value = speedText)
            MetricCard(title = "Ride Time", value = rideDisplay)

            AppearanceSetting(
                mode = themeMode,
                onModeChange = onThemeModeChange
            )

            Spacer(modifier = Modifier.weight(1f))

            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                ConnectionIndicator(connected = statusConnectedDot)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Status: $statusLabel",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            Button(
                onClick = {
                    if (bleClient == null) return@Button
                    when {
                        isConnecting && !isConnected -> beginDisconnect()
                        isConnected -> beginDisconnect()
                        else -> beginConnect()
                    }
                },
                enabled = bleClient != null,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(
                    when {
                        bleClient == null -> "Connect to AutoPK"
                        isConnecting && !isConnected -> "Cancel"
                        isConnected -> "Disconnect from AutoPK"
                        else -> "Connect to AutoPK"
                    }
                )
            }
        }
    }
}

@Composable
fun MetricCard(title: String, value: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "●",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 20.sp
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun AppearanceSetting(
    mode: ThemeMode,
    onModeChange: (ThemeMode) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Appearance",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val modes = listOf(
                ThemeMode.SYSTEM to "System",
                ThemeMode.LIGHT to "Light",
                ThemeMode.DARK to "Dark"
            )
            modes.forEach { (m, label) ->
                FilterChip(
                    selected = mode == m,
                    onClick = { onModeChange(m) },
                    label = { Text(label) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun AutoPKDashboardPreview() {
    AutoPKMobileAppTheme(themeMode = ThemeMode.LIGHT) {
        MetricCard(title = "Battery Level", value = "85%")
        MetricCard(title = "Wheel Speed", value = "12 mph")
    }
}
