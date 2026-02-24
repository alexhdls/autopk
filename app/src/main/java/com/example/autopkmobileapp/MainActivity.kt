package com.example.autopkmobileapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.example.autopkmobileapp.ui.theme.AutoPKMobileAppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            AutoPKMobileAppTheme {
                AutoPKDashboardScreen()
            }
        }
    }
}

@Composable
fun ConnectionIndicator(connected: Boolean) {
    Box(
        modifier = Modifier
            .size(12.dp)
            .clip(CircleShape)
            .background(
                if (connected) Color(0xFF4CAF50)
                else Color.Gray
            )
    )
}

@Composable
fun AutoPKDashboardScreen() {
    var isConnected by remember { mutableStateOf(false) }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {

            Text(
                text = "AutoPK Dashboard",
                style = MaterialTheme.typography.headlineMedium
            )

            MetricCard(title = "Battery Level", value = "85%")
            MetricCard(title = "Wheel Speed", value = "12 mph")
            MetricCard(title = "Ride Time", value = "00:14:32")

            Spacer(modifier = Modifier.weight(1f))

            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                ConnectionIndicator(connected = isConnected)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Status: ${if (isConnected) "Connected" else "Disconnected"}",
                    style = MaterialTheme.typography.bodyLarge
                )
            }

            Button(
                onClick = { isConnected = !isConnected },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isConnected) "Disconnect from AutoPK" else "Connect to AutoPK")
            }
        }
    }
}

@Composable
fun MetricCard(title: String, value: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = title, style = MaterialTheme.typography.labelLarge)
            Text(text = value, style = MaterialTheme.typography.headlineLarge)
        }
    }
}

@Preview(showBackground = true)
@Composable
fun AutoPKDashboardPreview() {
    AutoPKMobileAppTheme {
        AutoPKDashboardScreen()
    }
}