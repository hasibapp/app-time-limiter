package com.example.model

import android.graphics.drawable.Drawable

/**
 * UI model representing an installed launchable application with today's usage and saved daily limit.
 */
data class AppLimitItem(
    val packageName: String,
    val appName: String,
    val icon: Drawable,
    val usageMinutesToday: Int,
    val limitMinutes: Int
) {
    val hasLimit: Boolean
        get() = limitMinutes > 0

    val isLimitReached: Boolean
        get() = limitMinutes > 0 && usageMinutesToday >= limitMinutes

    val usageProgressPercent: Int
        get() = if (limitMinutes <= 0) {
            0
        } else {
            ((usageMinutesToday.toFloat() / limitMinutes.toFloat()) * 100f)
                .toInt()
                .coerceIn(0, 100)
        }
}
