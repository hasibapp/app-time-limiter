package com.example.model

import android.graphics.drawable.Drawable

/**
 * Represents a recently active / background app or installed web browser
 * displayed in the Background Apps & Websites sheet.
 */
data class BackgroundAppItem(
    val packageName: String,
    val appName: String,
    val icon: Drawable,
    val isBrowser: Boolean,
    val isRunningProcess: Boolean,
    val lastActiveTimestampMillis: Long,
    val detectedWebsite: String?
)
