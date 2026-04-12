package com.example.autopkmobileapp.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val AutoPKDarkGreen = Color(0xFF0A150F)

private val AutoPKDarkColorScheme = darkColorScheme(
    primary = AutoPKAccent,
    onPrimary = AutoPKDarkGreen,
    primaryContainer = Color(0xFF1A3D26),
    onPrimaryContainer = Color(0xFFB8E8C4),
    background = Color(0xFF0D120F),
    onBackground = Color(0xFFE8F0EC),
    surface = Color(0xFF161C18),
    onSurface = Color(0xFFE8F0EC),
    surfaceVariant = Color(0xFF2A322D),
    onSurfaceVariant = Color(0xFFB0BDB5),
    outline = Color(0xFF4A5650),
    secondary = PurpleGrey80,
    tertiary = Pink80
)

private val LightColorScheme = lightColorScheme(
    primary = AutoPKAccent,
    onPrimary = Color.White,
    background = AutoPKBackground,
    onBackground = AutoPKDark,
    surface = AutoPKSurface,
    onSurface = AutoPKDark,
    surfaceVariant = AutoPKSurface,
    onSurfaceVariant = AutoPKDark.copy(alpha = 0.75f),
    secondary = PurpleGrey40,
    tertiary = Pink40
)

@Composable
fun AutoPKMobileAppTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> systemDark
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> AutoPKDarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}