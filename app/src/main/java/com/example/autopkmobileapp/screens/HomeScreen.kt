package com.example.autopkmobileapp.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.autopkmobileapp.SpeedUnit
import com.example.autopkmobileapp.components.ConnectionChip
import com.example.autopkmobileapp.components.EmptyHistoryState
import com.example.autopkmobileapp.components.RideHistoryItem
import com.example.autopkmobileapp.data.Ride
import com.example.autopkmobileapp.data.RideRepository
import kotlinx.coroutines.flow.Flow
import androidx.compose.runtime.collectAsState

@Composable
fun HomeScreen(
    userName: String?,
    isConnected: Boolean,
    isConnecting: Boolean,
    unit: SpeedUnit,
    ridesFlow: Flow<List<Ride>>,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val rides by ridesFlow.collectAsState(initial = emptyList())

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(contentPadding)
                .padding(horizontal = 24.dp)
        ) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = greeting(userName),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "SmartDrive Telemetry",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                    )
                }
                ConnectionChip(connected = isConnected, connecting = isConnecting)
            }
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "Recent rides",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (rides.isEmpty()) {
                EmptyHistoryState()
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(rides, key = { it.id }) { ride ->
                        RideHistoryItem(ride = ride, unit = unit)
                    }
                }
            }
        }
    }
}

private fun greeting(userName: String?): String {
    val name = userName?.takeIf { it.isNotBlank() }
    return if (name != null) "Welcome back, $name" else "Welcome back"
}

/** Convenience wrapper that pulls rides from the repository singleton. */
@Composable
fun HomeScreenContainer(
    userName: String?,
    isConnected: Boolean,
    isConnecting: Boolean,
    unit: SpeedUnit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val context = LocalContext.current
    val ridesFlow = remember(context) { RideRepository.get(context).observeAll() }
    HomeScreen(
        userName = userName,
        isConnected = isConnected,
        isConnecting = isConnecting,
        unit = unit,
        ridesFlow = ridesFlow,
        modifier = modifier,
        contentPadding = contentPadding,
    )
}
