package com.example.autopkmobileapp

import android.content.Context
import com.example.autopkmobileapp.ui.theme.ThemeMode

private const val PREFS_NAME = "autopk_user_prefs"
private const val KEY_USER_NAME = "user_name"
private const val KEY_THEME_MODE = "theme_mode"
private const val KEY_ONBOARDING_COMPLETE = "onboarding_complete"
private const val KEY_SPEED_DISPLAY = "speed_display"
private const val KEY_SPEED_UNIT = "speed_unit"
private const val KEY_LIVE_RIDE_MAP_INFO_SEEN = "live_ride_map_info_seen"

object UserPreferences {

    fun getUserName(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val name = prefs.getString(KEY_USER_NAME, null)?.trim().orEmpty()
        return name.ifEmpty { null }
    }

    fun setUserName(context: Context, name: String) {
        val trimmed = name.trim()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_USER_NAME, trimmed)
            .apply()
    }

    fun isOnboarded(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        // Either flag or a saved name indicates onboarding is complete; keeps older
        // installs from being forced through onboarding again.
        return prefs.getBoolean(KEY_ONBOARDING_COMPLETE, false) || getUserName(context) != null
    }

    fun setOnboarded(context: Context, onboarded: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ONBOARDING_COMPLETE, onboarded)
            .apply()
    }

    @Deprecated(
        "Use isOnboarded instead",
        ReplaceWith("isOnboarded(context)")
    )
    fun hasCompletedOnboarding(context: Context): Boolean = isOnboarded(context)

    fun getThemeMode(context: Context): ThemeMode {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_THEME_MODE, null)
        return when (raw) {
            "light" -> ThemeMode.LIGHT
            "dark" -> ThemeMode.DARK
            else -> ThemeMode.SYSTEM
        }
    }

    fun setThemeMode(context: Context, mode: ThemeMode) {
        val value = when (mode) {
            ThemeMode.LIGHT -> "light"
            ThemeMode.DARK -> "dark"
            ThemeMode.SYSTEM -> "system"
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, value)
            .apply()
    }

    fun getSpeedDisplay(context: Context): SpeedDisplay {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SPEED_DISPLAY, null)
        return when (raw) {
            "gauge" -> SpeedDisplay.GAUGE
            else -> SpeedDisplay.DIGITAL
        }
    }

    fun setSpeedDisplay(context: Context, display: SpeedDisplay) {
        val value = when (display) {
            SpeedDisplay.DIGITAL -> "digital"
            SpeedDisplay.GAUGE -> "gauge"
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SPEED_DISPLAY, value)
            .apply()
    }

    fun getSpeedUnit(context: Context): SpeedUnit {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SPEED_UNIT, null)
        return when (raw) {
            "mph" -> SpeedUnit.MPH
            else -> SpeedUnit.KMH
        }
    }

    fun setSpeedUnit(context: Context, unit: SpeedUnit) {
        val value = when (unit) {
            SpeedUnit.KMH -> "kmh"
            SpeedUnit.MPH -> "mph"
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SPEED_UNIT, value)
            .apply()
    }

    fun hasSeenLiveRideMapInfo(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_LIVE_RIDE_MAP_INFO_SEEN, false)

    fun setLiveRideMapInfoSeen(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_LIVE_RIDE_MAP_INFO_SEEN, true)
            .apply()
    }
}
