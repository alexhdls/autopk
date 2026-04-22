package com.example.autopkmobileapp

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.example.autopkmobileapp.navigation.AppNavigation
import com.example.autopkmobileapp.ui.theme.AutoPKMobileAppTheme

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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appVersion = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        } catch (_: Exception) { "" }

        setContent {
            val context = LocalContext.current
            val activity = context.findComponentActivity()

            var themeMode by remember {
                mutableStateOf(UserPreferences.getThemeMode(this@MainActivity))
            }
            var speedDisplay by remember {
                mutableStateOf(UserPreferences.getSpeedDisplay(this@MainActivity))
            }
            var speedUnit by remember {
                mutableStateOf(UserPreferences.getSpeedUnit(this@MainActivity))
            }
            var userName by remember {
                mutableStateOf(UserPreferences.getUserName(this@MainActivity))
            }

            var isConnected by remember { mutableStateOf(false) }
            var isConnecting by remember { mutableStateOf(false) }
            var speedMph by remember { mutableStateOf<Float?>(null) }
            var batteryPct by remember { mutableStateOf<Int?>(null) }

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

            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { grants ->
                val allOk = grants.values.all { it }
                if (!allOk || activity == null || bleClient == null) {
                    isConnecting = false
                } else {
                    val adapter = (activity.getSystemService(Context.BLUETOOTH_SERVICE)
                            as BluetoothManager).adapter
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
                val adapter = (act.getSystemService(Context.BLUETOOTH_SERVICE)
                        as BluetoothManager).adapter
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

            AutoPKMobileAppTheme(themeMode = themeMode) {
                AppNavigation(
                    userName = userName,
                    onUserNameChange = { newName ->
                        userName = newName
                        UserPreferences.setUserName(this@MainActivity, newName)
                    },
                    themeMode = themeMode,
                    onThemeModeChange = { m ->
                        themeMode = m
                        UserPreferences.setThemeMode(this@MainActivity, m)
                    },
                    speedDisplay = speedDisplay,
                    onSpeedDisplayChange = { d ->
                        speedDisplay = d
                        UserPreferences.setSpeedDisplay(this@MainActivity, d)
                    },
                    speedUnit = speedUnit,
                    onSpeedUnitChange = { u ->
                        speedUnit = u
                        UserPreferences.setSpeedUnit(this@MainActivity, u)
                    },
                    isConnected = isConnected,
                    isConnecting = isConnecting,
                    currentSpeedMph = speedMph,
                    batteryPct = batteryPct,
                    onConnect = { beginConnect() },
                    onDisconnect = { beginDisconnect() },
                    appVersion = appVersion,
                )
            }
        }
    }
}
