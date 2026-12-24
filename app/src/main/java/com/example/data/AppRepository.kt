package com.example.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.example.model.AppLimitItem
import com.example.util.ProtectedAppsHelper
import com.example.util.UsageTracker

/**
 * Loads launchable installed applications, excludes protected system packages
 * (this app, Phone Settings, and Default/all Home Launchers), and merges today's
 * foreground usage with saved daily limits.
 */
class AppRepository(private val context: Context) {

    fun loadLaunchableApps(): List<AppLimitItem> {
        val pm = context.packageManager
        val protectedPackages = ProtectedAppsHelper.getProtectedPackages(context)
        val usageMapMillis = UsageTracker.getTodayUsageMapMillis(context)
        val limitsMap = AppPreferences.getAllAppLimits(context)

        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos = pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)

        val seenPackages = HashSet<String>(resolveInfos.size)
        val items = ArrayList<AppLimitItem>(resolveInfos.size)

        for (resolveInfo in resolveInfos) {
            val activityInfo = resolveInfo.activityInfo ?: continue
            val packageName = activityInfo.packageName ?: continue

            // Skip duplicates and protected packages (own app, Settings, Home launchers)
            if (!seenPackages.add(packageName)) continue
            if (ProtectedAppsHelper.isPackageInProtectedSet(packageName, protectedPackages)) continue

            val appName = resolveInfo.loadLabel(pm).toString().trim()
                .takeIf { it.isNotEmpty() } ?: packageName
            val icon = resolveInfo.loadIcon(pm)
            val usageMinutes = UsageTracker.millisToWholeMinutes(usageMapMillis[packageName] ?: 0L)
            val limitMinutes = limitsMap[packageName] ?: 0

            items.add(
                AppLimitItem(
                    packageName = packageName,
                    appName = appName,
                    icon = icon,
                    usageMinutesToday = usageMinutes,
                    limitMinutes = limitMinutes
                )
            )
        }

        items.sortBy { it.appName.lowercase() }
        return items
    }
}
