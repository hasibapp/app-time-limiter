package com.example.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings

/**
 * Safety guard that prevents system-critical packages—specifically the Phone Settings app,
 * Default Home Launcher (and all installed Home launchers), System UI, and this app
 * itself—from ever appearing in the limitable list or being blocked by AccessibilityService.
 */
object ProtectedAppsHelper {

    /**
     * Baseline critical Android system packages that must never be blocked.
     */
    private val STATIC_PROTECTED_PACKAGES = setOf(
        "android",
        "com.android.settings",
        "com.android.systemui",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller"
    )

    private val TRANSIENT_SYSTEM_UI_PACKAGES = setOf(
        "com.android.systemui",
        "android"
    )

    /**
     * Returns all installed and default Home Launcher package names.
     */
    fun getHomeLauncherPackages(context: Context): Set<String> {
        val pm = context.packageManager
        val launchers = mutableSetOf<String>()
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)

        pm.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo
            ?.packageName
            ?.let { launchers.add(it) }

        pm.queryIntentActivities(homeIntent, 0)
            .mapNotNull { it.activityInfo?.packageName }
            .forEach { launchers.add(it) }

        return launchers
    }

    /**
     * Returns true if [packageName] belongs to the default or any installed Home Launcher.
     */
    fun isHomeLauncherPackage(context: Context, packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        return getHomeLauncherPackages(context).contains(packageName)
    }

    /**
     * Returns true for transient OS chrome packages (such as SystemUI status/nav bars)
     * that may briefly emit window events while an app is rotating or entering fullscreen.
     */
    fun isTransientSystemUiPackage(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        return TRANSIENT_SYSTEM_UI_PACKAGES.contains(packageName)
    }

    /**
     * Dynamically resolves and returns all protected package names on the current device:
     * 1. Own app package (`context.packageName`)
     * 2. The current Default Home Launcher + all installed Home Launchers (`CATEGORY_HOME`)
     * 3. The device's Settings app (`ACTION_SETTINGS`, `ACTION_USAGE_ACCESS_SETTINGS`, `ACTION_ACCESSIBILITY_SETTINGS`)
     * 4. Static critical system UI/framework packages
     */
    fun getProtectedPackages(context: Context): Set<String> {
        val pm = context.packageManager
        val protectedSet = mutableSetOf<String>()
        protectedSet.addAll(STATIC_PROTECTED_PACKAGES)
        protectedSet.add(context.packageName)
        protectedSet.addAll(getHomeLauncherPackages(context))

        val settingsIntents = listOf(
            Intent(Settings.ACTION_SETTINGS),
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        )
        settingsIntents.forEach { intent ->
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo
                ?.packageName
                ?.let { protectedSet.add(it) }

            pm.queryIntentActivities(intent, 0)
                .mapNotNull { it.activityInfo?.packageName }
                .forEach { protectedSet.add(it) }
        }

        return protectedSet
    }

    /**
     * Returns true if [packageName] is protected (own app, Phone Settings, Home Launcher,
     * or critical system component) and must NEVER be limited or blocked.
     */
    fun isProtectedPackage(context: Context, packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return true
        return isPackageInProtectedSet(packageName, getProtectedPackages(context))
    }

    /**
     * Pure helper for checking protection against an already-resolved set of protected packages.
     */
    fun isPackageInProtectedSet(packageName: String?, protectedPackages: Set<String>): Boolean {
        if (packageName.isNullOrBlank()) return true
        return protectedPackages.contains(packageName)
    }
}
