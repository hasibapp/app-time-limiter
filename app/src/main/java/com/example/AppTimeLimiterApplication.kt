package com.example

import android.app.Application
import com.example.data.AppPreferences

/**
 * Custom [Application] class that applies the user's saved Dark/Light theme preference
 * immediately on process startup.
 */
class AppTimeLimiterApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppPreferences.applySavedTheme(this)
    }
}
