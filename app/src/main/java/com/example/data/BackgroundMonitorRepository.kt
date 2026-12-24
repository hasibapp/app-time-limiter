package com.example.data

import android.app.ActivityManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import com.example.model.BackgroundAppItem
import com.example.util.ProtectedAppsHelper
import com.example.util.UsageTracker

/**
 * Detects recently active / background apps and installed browsers using [UsageStatsManager],
 * [ActivityManager] (where permitted), [PackageManager], and [BrowserSiteStore].
 *
 * Protected system packages (Phone Settings, Default Home Launcher, System UI, and this app)
 * are strictly excluded.
 */
class BackgroundMonitorRepository(private val context: Context) {

    fun loadBackgroundAppsAndWebsites(): List<BackgroundAppItem> {
        val pm = context.packageManager
        val protectedPackages = ProtectedAppsHelper.getProtectedPackages(context)
        val browserPackages = BrowserSiteStore.getInstalledBrowserPackages(context)

        val now = System.currentTimeMillis()
        val lookbackStart = now - RECENT_LOOKBACK_MS

        val recentTimestamps = HashMap<String, Long>()
        val runningProcesses = HashSet<String>()

        // 1. Collect recent foreground/background transitions from UsageStatsManager.queryEvents
        val usageStatsManager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager

        if (usageStatsManager != null) {
            try {
                val events = usageStatsManager.queryEvents(lookbackStart, now)
                val event = UsageEvents.Event()
                while (events != null && events.hasNextEvent()) {
                    events.getNextEvent(event)
                    val pkg = event.packageName ?: continue
                    if (ProtectedAppsHelper.isPackageInProtectedSet(pkg, protectedPackages)) continue

                    @Suppress("DEPRECATION")
                    val isActivityTransition =
                        event.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                            event.eventType == UsageEvents.Event.ACTIVITY_PAUSED ||
                            event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND ||
                            event.eventType == UsageEvents.Event.MOVE_TO_BACKGROUND

                    if (isActivityTransition) {
                        val existing = recentTimestamps[pkg] ?: 0L
                        if (event.timeStamp > existing) {
                            recentTimestamps[pkg] = event.timeStamp
                        }
                    }
                }
            } catch (_: SecurityException) {
                // Usage Access not granted yet
            }

            // Also merge today's UsageStats lastTimeUsed for broader OEM compatibility
            try {
                val startOfDay = UsageTracker.getStartOfDayMillis(now)
                val stats = usageStatsManager.queryUsageStats(
                    UsageStatsManager.INTERVAL_DAILY,
                    startOfDay,
                    now
                )
                stats?.forEach { stat ->
                    val pkg = stat.packageName ?: return@forEach
                    if (ProtectedAppsHelper.isPackageInProtectedSet(pkg, protectedPackages)) return@forEach
                    if (stat.lastTimeUsed >= lookbackStart) {
                        val existing = recentTimestamps[pkg] ?: 0L
                        if (stat.lastTimeUsed > existing) {
                            recentTimestamps[pkg] = stat.lastTimeUsed
                        }
                    }
                }
            } catch (_: SecurityException) {
                // Usage Access not granted yet
            }
        }

        // 2. Check ActivityManager.runningAppProcesses where permitted
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        try {
            activityManager?.runningAppProcesses?.forEach { processInfo ->
                processInfo.pkgList?.forEach { pkg ->
                    if (!ProtectedAppsHelper.isPackageInProtectedSet(pkg, protectedPackages)) {
                        runningProcesses.add(pkg)
                        recentTimestamps.putIfAbsent(pkg, now)
                    }
                }
            }
        } catch (_: SecurityException) {
            // Restricted on newer Android builds for third-party processes
        }

        // 3. Ensure installed browsers are always included so users can inspect/stop browser sessions
        val candidatePackages = LinkedHashSet<String>(recentTimestamps.keys)
        browserPackages.forEach { browserPkg ->
            if (!ProtectedAppsHelper.isPackageInProtectedSet(browserPkg, protectedPackages)) {
                candidatePackages.add(browserPkg)
            }
        }

        val items = ArrayList<BackgroundAppItem>(candidatePackages.size)
        for (pkg in candidatePackages) {
            val appInfo = try {
                pm.getApplicationInfo(pkg, 0)
            } catch (_: PackageManager.NameNotFoundException) {
                continue
            }

            // Skip apps without a launchable entry unless they are a known browser or active process
            val isBrowser = browserPackages.contains(pkg)
            val isRunning = runningProcesses.contains(pkg)
            val lastActive = recentTimestamps[pkg] ?: 0L
            if (!isBrowser && !isRunning && lastActive <= 0L) continue
            if (!isBrowser && pm.getLaunchIntentForPackage(pkg) == null) continue

            val appName = pm.getApplicationLabel(appInfo).toString().trim()
                .takeIf { it.isNotEmpty() } ?: pkg
            val icon = pm.getApplicationIcon(appInfo)
            val detectedWebsite = if (isBrowser) {
                BrowserSiteStore.getVisitedSite(context, pkg)
            } else {
                null
            }

            items.add(
                BackgroundAppItem(
                    packageName = pkg,
                    appName = appName,
                    icon = icon,
                    isBrowser = isBrowser,
                    isRunningProcess = isRunning,
                    lastActiveTimestampMillis = lastActive,
                    detectedWebsite = detectedWebsite
                )
            )
        }

        // Sort: browsers with detected sites & most recently active apps first
        items.sortWith(
            compareByDescending<BackgroundAppItem> { !it.detectedWebsite.isNullOrBlank() }
                .thenByDescending { it.lastActiveTimestampMillis }
                .thenByDescending { it.isBrowser }
                .thenBy { it.appName.lowercase() }
        )

        return items
    }

    companion object {
        private const val RECENT_LOOKBACK_MS = 24L * 60L * 60L * 1000L
    }
}
