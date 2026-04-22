package com.example.autopkmobileapp.navigation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.autopkmobileapp.SpeedDisplay
import com.example.autopkmobileapp.SpeedUnit
import com.example.autopkmobileapp.UserPreferences
import com.example.autopkmobileapp.components.BottomNavBar
import com.example.autopkmobileapp.components.BottomTab
import com.example.autopkmobileapp.screens.HomeScreenContainer
import com.example.autopkmobileapp.screens.LiveRideScreen
import com.example.autopkmobileapp.screens.NameEntryScreen
import com.example.autopkmobileapp.screens.SettingsScreen
import com.example.autopkmobileapp.screens.WelcomeScreen
import com.example.autopkmobileapp.ui.theme.ThemeMode

object Routes {
    const val WELCOME = "welcome"
    const val NAME_ENTRY = "nameEntry"
    const val HOME = "home"
    const val LIVE_RIDE = "liveRide"
    const val SETTINGS = "settings"
}

private val MainTabRoutes = setOf(Routes.HOME, Routes.LIVE_RIDE, Routes.SETTINGS)

@Composable
fun AppNavigation(
    userName: String?,
    onUserNameChange: (String) -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    speedDisplay: SpeedDisplay,
    onSpeedDisplayChange: (SpeedDisplay) -> Unit,
    speedUnit: SpeedUnit,
    onSpeedUnitChange: (SpeedUnit) -> Unit,
    isConnected: Boolean,
    isConnecting: Boolean,
    currentSpeedMph: Float?,
    batteryPct: Int?,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    appVersion: String = "",
    navController: NavHostController = rememberNavController(),
) {
    val context = LocalContext.current
    val startDestination = remember(context) {
        if (UserPreferences.isOnboarded(context)) Routes.HOME else Routes.WELCOME
    }

    val currentEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentEntry?.destination?.route
    val showBottomBar = currentRoute in MainTabRoutes

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            if (showBottomBar) {
                val selected = when (currentRoute) {
                    Routes.LIVE_RIDE -> BottomTab.LiveRide
                    Routes.SETTINGS -> BottomTab.Settings
                    else -> BottomTab.Home
                }
                BottomNavBar(
                    selected = selected,
                    onSelect = { tab ->
                        val target = when (tab) {
                            BottomTab.Home -> Routes.HOME
                            BottomTab.LiveRide -> Routes.LIVE_RIDE
                            BottomTab.Settings -> Routes.SETTINGS
                        }
                        if (currentRoute != target) {
                            navController.navigate(target) {
                                popUpTo(Routes.HOME) { saveState = true; inclusive = false }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.fillMaxSize()
        ) {
            composable(Routes.WELCOME) {
                WelcomeScreen(
                    onGetStarted = {
                        navController.navigate(Routes.NAME_ENTRY) {
                            popUpTo(Routes.WELCOME) { inclusive = true }
                        }
                    }
                )
            }
            composable(Routes.NAME_ENTRY) {
                NameEntryScreen(
                    onContinue = { name ->
                        onUserNameChange(name)
                        UserPreferences.setOnboarded(context, true)
                        navController.navigate(Routes.HOME) {
                            popUpTo(Routes.NAME_ENTRY) { inclusive = true }
                        }
                    }
                )
            }
            composable(Routes.HOME) {
                HomeScreenContainer(
                    userName = userName,
                    isConnected = isConnected,
                    isConnecting = isConnecting,
                    unit = speedUnit,
                    contentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding())
                )
            }
            composable(Routes.LIVE_RIDE) {
                LiveRideScreen(
                    speedDisplay = speedDisplay,
                    unit = speedUnit,
                    isConnected = isConnected,
                    isConnecting = isConnecting,
                    currentSpeedMph = currentSpeedMph,
                    batteryPct = batteryPct,
                    onConnect = onConnect,
                    onDisconnect = onDisconnect,
                    contentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding())
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    themeMode = themeMode,
                    onThemeModeChange = onThemeModeChange,
                    speedDisplay = speedDisplay,
                    onSpeedDisplayChange = onSpeedDisplayChange,
                    speedUnit = speedUnit,
                    onSpeedUnitChange = onSpeedUnitChange,
                    userName = userName,
                    onUserNameChange = onUserNameChange,
                    appVersion = appVersion,
                    contentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding())
                )
            }
        }
    }
}
