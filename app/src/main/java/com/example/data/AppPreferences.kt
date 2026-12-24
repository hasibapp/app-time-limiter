package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate

/**
 * Local persistence helper backed by [SharedPreferences] for per-app daily usage limits
 * and the user's Dark/Light theme preference.
 */
object AppPreferences {

    private const val PREFS_NAME = "app_time_limiter_prefs"
    private const val KEY_PREFIX_LIMIT = "limit_minutes_"
    private const val KEY_PREFIX_WIFI = "wifi_minutes_"
    private const val KEY_THEME_MODE = "theme_night_mode"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * Saves the daily usage limit in minutes for [packageName].
     * Saving 0 or negative minutes removes/disables the limit for that app.
     */
    fun setAppLimitMinutes(context: Context, packageName: String, totalMinutes: Int) {
        val editor = prefs(context).edit()
        if (totalMinutes <= 0) {
            editor.remove(KEY_PREFIX_LIMIT + packageName)
        } else {
            editor.putInt(KEY_PREFIX_LIMIT + packageName, totalMinutes)
        }
        editor.apply()
    }

    /**
     * Returns the saved daily usage limit in minutes for [packageName], or 0 if no limit is set.
     */
    fun getAppLimitMinutes(context: Context, packageName: String): Int {
        return prefs(context).getInt(KEY_PREFIX_LIMIT + packageName, 0).coerceAtLeast(0)
    }

    /**
     * Removes the saved daily limit for a specific [packageName].
     */
    fun resetAppLimit(context: Context, packageName: String) {
        prefs(context).edit().remove(KEY_PREFIX_LIMIT + packageName).apply()
    }

    /**
     * Clears all saved per-app daily limits while preserving the theme preference.
     */
    fun resetAllLimits(context: Context) {
        val sp = prefs(context)
        val editor = sp.edit()
        sp.all.keys
            .filter { it.startsWith(KEY_PREFIX_LIMIT) || it.startsWith(KEY_PREFIX_WIFI) }
            .forEach { key -> editor.remove(key) }
        editor.apply()
    }

    /**
     * Returns a map of packageName -> daily limit in minutes (> 0) for all limited apps.
     */
    fun getAllAppLimits(context: Context): Map<String, Int> {
        val result = mutableMapOf<String, Int>()
        prefs(context).all.forEach { (key, value) ->
            if (key.startsWith(KEY_PREFIX_LIMIT) && value is Int && value > 0) {
                val pkg = key.removePrefix(KEY_PREFIX_LIMIT)
                result[pkg] = value
            }
        }
        return result
    }

    fun isShizukuModeEnabled(context: Context): Boolean =
        prefs(context).getBoolean("shizuku_mode", false)

    fun setShizukuModeEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("shizuku_mode", enabled).apply()
    }

    /** Per-app usage time after which Wi-Fi is turned off; 0 means disabled. */
    fun getWifiOffMinutes(context: Context, packageName: String): Int =
        prefs(context).getInt(KEY_PREFIX_WIFI + packageName, 0).coerceAtLeast(0)

    fun setWifiOffMinutes(context: Context, packageName: String, totalMinutes: Int) {
        val editor = prefs(context).edit()
        if (totalMinutes <= 0) {
            editor.remove(KEY_PREFIX_WIFI + packageName)
        } else {
            editor.putInt(KEY_PREFIX_WIFI + packageName, totalMinutes)
        }
        editor.apply()
    }

    fun hasAnyRule(context: Context): Boolean =
        prefs(context).all.keys.any { it.startsWith(KEY_PREFIX_LIMIT) || it.startsWith(KEY_PREFIX_WIFI) }

    /**
     * Applies the saved night mode preference on app launch.
     */
    fun applySavedTheme(context: Context) {
        val savedMode = prefs(context).getInt(
            KEY_THEME_MODE,
            AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        )
        AppCompatDelegate.setDefaultNightMode(savedMode)
    }

    /**
     * Returns true if Dark mode is currently active (explicitly or via system setting).
     */
    fun isDarkThemeActive(context: Context): Boolean {
        val savedMode = prefs(context).getInt(
            KEY_THEME_MODE,
            AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        )
        return when (savedMode) {
            AppCompatDelegate.MODE_NIGHT_YES -> true
            AppCompatDelegate.MODE_NIGHT_NO -> false
            else -> {
                val uiMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                uiMode == Configuration.UI_MODE_NIGHT_YES
            }
        }
    }

    /**
     * Toggles between Dark and Light modes, persists the choice, and applies it immediately.
     * Returns true if the newly selected mode is Dark mode.
     */
    fun toggleDarkLightTheme(context: Context): Boolean {
        val nextDark = !isDarkThemeActive(context)
        val nextMode = if (nextDark) {
            AppCompatDelegate.MODE_NIGHT_YES
        } else {
            AppCompatDelegate.MODE_NIGHT_NO
        }
        prefs(context).edit().putInt(KEY_THEME_MODE, nextMode).apply()
        AppCompatDelegate.setDefaultNightMode(nextMode)
        return nextDark
    }
}
