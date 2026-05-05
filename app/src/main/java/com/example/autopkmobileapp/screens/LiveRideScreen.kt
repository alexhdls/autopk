package com.example.autopkmobileapp.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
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
import androidx.core.content.ContextCompat
import com.example.autopkmobileapp.SpeedDisplay
import com.example.autopkmobileapp.SpeedUnit
import com.example.autopkmobileapp.UserPreferences
import com.example.autopkmobileapp.components.ConnectionChip
import com.example.autopkmobileapp.components.MetricCard
import com.example.autopkmobileapp.components.Speedometer
import com.example.autopkmobileapp.convertSpeed
import com.example.autopkmobileapp.data.Ride
import com.example.autopkmobileapp.data.RideRepository
import com.example.autopkmobileapp.displayDistance
import com.example.autopkmobileapp.distanceUnitLabel
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MPH_TO_MPS = 0.44704f
private const val TICK_MS = 500L
private const val GAUGE_MAX_MPH = 30f
private const val MAP_ZOOM = 17f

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
    val fusedLocationClient = remember(context) {
        LocationServices.getFusedLocationProviderClient(context)
    }

    var isRecording by remember { mutableStateOf(false) }
    var startedAtWall by remember { mutableLongStateOf(0L) }
    var startedAtElapsed by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var distanceMeters by remember { mutableFloatStateOf(0f) }
    var maxSpeedMph by remember { mutableFloatStateOf(0f) }
    var currentLocation by remember { mutableStateOf<Location?>(null) }
    var previousGpsLocation by remember { mutableStateOf<Location?>(null) }
    var gpsDistanceMeters by remember { mutableDoubleStateOf(0.0) }
    var hasLocationPermission by remember {
        mutableStateOf(context.hasLocationPermission())
    }
    var showLocationInfoDialog by remember {
        mutableStateOf(false)
    }

    val speedState = rememberUpdatedState(currentSpeedMph ?: 0f)
    val isRecordingState = rememberUpdatedState(isRecording)
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasLocationPermission = grants.values.any { it }
    }

    DisposableEffect(fusedLocationClient, hasLocationPermission) {
        if (!hasLocationPermission) return@DisposableEffect onDispose { }

        val request = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY,
            2_000L
        ).setMinUpdateIntervalMillis(1_000L).build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val location = result.lastLocation ?: return
                currentLocation = location

                if (isRecordingState.value) {
                    previousGpsLocation?.let { previous ->
                        val delta = previous.distanceTo(location)
                        if (delta in 0.5f..100f) {
                            gpsDistanceMeters += delta.toDouble()
                        }
                    }
                    previousGpsLocation = location
                } else {
                    previousGpsLocation = location
                }
            }
        }

        try {
            fusedLocationClient.requestLocationUpdates(
                request,
                callback,
                Looper.getMainLooper()
            )
        } catch (_: SecurityException) {
            hasLocationPermission = false
        }

        onDispose {
            fusedLocationClient.removeLocationUpdates(callback)
        }
    }

    LaunchedEffect(hasLocationPermission, currentLocation) {
        if (
            hasLocationPermission &&
            currentLocation != null &&
            !UserPreferences.hasSeenLiveRideMapInfo(context)
        ) {
            showLocationInfoDialog = true
        }
    }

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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(contentPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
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

                if (isRecording && gpsDistanceMeters > 0.0) {
                    Text(
                        text = String.format(
                            "GPS comparison: %.2f %s",
                            displayDistance(gpsDistanceMeters.toFloat(), unit),
                            distanceUnitLabel(unit)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                LocationMapCard(
                    location = currentLocation,
                    hasLocationPermission = hasLocationPermission,
                    onRequestLocationPermission = {
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    },
                    onOpenGoogleMaps = {
                        openGoogleMaps(context = context, location = currentLocation)
                    }
                )
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                color = MaterialTheme.colorScheme.background,
                shadowElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                ) {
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
                            gpsDistanceMeters = 0.0
                            previousGpsLocation = currentLocation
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
                }
            }
        }
    }

    if (showLocationInfoDialog) {
        AlertDialog(
            onDismissRequest = {
                showLocationInfoDialog = false
                UserPreferences.setLiveRideMapInfoSeen(context)
            },
            title = { Text("Current location") },
            text = {
                Text(
                    "Live Ride can now show your current street on the map, so you can stay in AutoPK while riding. Use Google Maps if you want full navigation."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLocationInfoDialog = false
                        UserPreferences.setLiveRideMapInfoSeen(context)
                    }
                ) {
                    Text("OK")
                }
            }
        )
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
                .padding(vertical = 12.dp),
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
        modifier = Modifier.padding(vertical = 12.dp),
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
private fun LocationMapCard(
    location: Location?,
    hasLocationPermission: Boolean,
    onRequestLocationPermission: () -> Unit,
    onOpenGoogleMaps: () -> Unit,
) {
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(
            location?.toLatLng() ?: LatLng(37.4221, -122.0841),
            MAP_ZOOM
        )
    }

    LaunchedEffect(location) {
        location?.let {
            cameraPositionState.animate(
                CameraUpdateFactory.newLatLngZoom(it.toLatLng(), MAP_ZOOM)
            )
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (hasLocationPermission) {
                GoogleMap(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                        .clip(RoundedCornerShape(16.dp)),
                    cameraPositionState = cameraPositionState,
                    properties = MapProperties(isMyLocationEnabled = location != null),
                    uiSettings = MapUiSettings(
                        compassEnabled = true,
                        mapToolbarEnabled = false,
                        myLocationButtonEnabled = true,
                        zoomControlsEnabled = false
                    )
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Show your current street without leaving AutoPK.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = onRequestLocationPermission) {
                        Text("Enable location")
                    }
                }
            }

            OutlinedButton(
                onClick = onOpenGoogleMaps,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Use Google Maps")
            }
        }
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

private fun android.content.Context.hasLocationPermission(): Boolean =
    ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

private fun Location.toLatLng(): LatLng = LatLng(latitude, longitude)

private fun openGoogleMaps(context: android.content.Context, location: Location?) {
    if (location == null) {
        Toast.makeText(context, "Waiting for your current location.", Toast.LENGTH_SHORT).show()
        return
    }

    val lat = location.latitude
    val lng = location.longitude
    val geoUri = Uri.parse("geo:$lat,$lng?q=$lat,$lng(Current location)&z=$MAP_ZOOM")
    val mapsIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
        setPackage("com.google.android.apps.maps")
    }

    try {
        context.startActivity(mapsIntent)
    } catch (_: ActivityNotFoundException) {
        val browserUri = Uri.parse("https://www.google.com/maps/search/?api=1&query=$lat,$lng")
        context.startActivity(Intent(Intent.ACTION_VIEW, browserUri))
    }
}
