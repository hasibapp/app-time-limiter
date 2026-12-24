package com.example.util

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import com.example.R
import com.example.service.AppBlockerAccessibilityService

/**
 * Checks live status and launches system settings screens for:
 * 1. Usage Access (AppOpsManager)
 * 2. Accessibility Service (AppBlockerAccessibilityService)
 * 3. Battery Optimization exemption
 */
object PermissionHelper {

    @Suppress("DEPRECATION")
    fun hasUsageAccessPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val expectedComponent = ComponentName(context, AppBlockerAccessibilityService::class.java)

        // Primary check via AccessibilityManager enabled services list
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val enabledServices = am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        if (enabledServices != null) {
            for (serviceInfo in enabledServices) {
                val serviceComponent = ComponentName.unflattenFromString(serviceInfo.id)
                if (serviceComponent == expectedComponent) {
                    return true
                }
            }
        }

        // Secondary fallback check via Settings.Secure string
        val enabledSetting = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val flattenedFull = expectedComponent.flattenToString()
        val flattenedShort = expectedComponent.flattenToShortString()
        return enabledSetting.split(':')
            .any { it.equals(flattenedFull, ignoreCase = true) || it.equals(flattenedShort, ignoreCase = true) }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun openUsageAccessSettings(context: Context) {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        if (!launchSettingsIntent(context, intent)) {
            launchSettingsIntent(context, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
    }

    fun openAccessibilitySettings(context: Context) {
        if (!launchSettingsIntent(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))) {
            Toast.makeText(context, R.string.toast_settings_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    fun openBatteryOptimizationSettings(context: Context) {
        if (!launchSettingsIntent(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) {
            openAppDetailsSettings(context, context.packageName)
        }
    }

    fun openAppDetailsSettings(context: Context, packageName: String) {
        val appDetailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
        }
        if (!launchSettingsIntent(context, appDetailsIntent)) {
            Toast.makeText(context, R.string.toast_settings_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    private fun launchSettingsIntent(context: Context, intent: Intent): Boolean {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
