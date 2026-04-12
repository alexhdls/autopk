package com.example.autopkmobileapp

import android.content.Context
import com.example.autopkmobileapp.ui.theme.ThemeMode

private const val PREFS_NAME = "autopk_user_prefs"
private const val KEY_USER_NAME = "user_name"
private const val KEY_THEME_MODE = "theme_mode"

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

    fun hasCompletedOnboarding(context: Context): Boolean =
        getUserName(context) != null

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
}
