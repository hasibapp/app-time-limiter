package com.example.util

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import com.example.R
import java.util.Calendar

/**
 * Queries today's foreground app usage from [UsageStatsManager] starting at 00:00:00 local time.
 *
 * Combines `queryUsageStats(INTERVAL_DAILY, startOfDay, now)` with real-time `queryEvents(startOfDay, now)`
 * (`ACTIVITY_RESUMED`/`MOVE_TO_FOREGROUND` and `ACTIVITY_PAUSED`/`MOVE_TO_BACKGROUND`) so active
 * foreground seconds/minutes are never stale when a user is right at their daily limit.
 */
object UsageTracker {

    data class ForegroundEventRecord(
        val packageName: String,
        val timestampMillis: Long,
        val isForegroundEnter: Boolean,
        val isForegroundExit: Boolean,
        val className: String = ""
    )

    data class Snapshot(
        val usageMillis: Map<String, Long>,
        /** Package of the most recently resumed activity that has not been paused yet. */
        val foregroundPackage: String?
    )

    /**
     * Returns epoch milliseconds for 00:00:00.000 of the current local day.
     */
    fun getStartOfDayMillis(nowMillis: Long = System.currentTimeMillis()): Long {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return calendar.timeInMillis
    }

    private const val LOOKBACK_MS = 6L * 60L * 60L * 1000L
    private const val EVENT_SCREEN_OFF = 16 // SCREEN_NON_INTERACTIVE
    private const val EVENT_KEYGUARD_SHOWN = 17
    private const val EVENT_SHUTDOWN = 26

    /**
     * Today's usage and the current foreground app, both built from the live usage event log.
     * A small lookback before midnight keeps sessions that started yesterday correct.
     */
    fun takeSnapshot(context: Context): Snapshot {
        val empty = Snapshot(emptyMap(), null)
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return empty
        val now = System.currentTimeMillis()
        val startOfDay = getStartOfDayMillis(now)
        val records = ArrayList<ForegroundEventRecord>()
        try {
            val events = manager.queryEvents(startOfDay - LOOKBACK_MS, now) ?: return empty
            val event = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val type = event.eventType
                if (type == EVENT_SCREEN_OFF || type == EVENT_KEYGUARD_SHOWN || type == EVENT_SHUTDOWN) {
                    records.add(ForegroundEventRecord("", event.timeStamp, false, true))
                    continue
                }
                // 1 = resumed, 2 = paused. STOPPED is ignored on purpose: it arrives after the
                // next screen of the same app has resumed and used to cut the session short.
                if (type != 1 && type != 2) continue
                val pkg = event.packageName ?: continue
                records.add(
                    ForegroundEventRecord(pkg, event.timeStamp, type == 1, type == 2, event.className ?: "")
                )
            }
        } catch (_: SecurityException) {
            return empty
        }
        return Snapshot(
            computeEventDurationsMillis(records, startOfDay, now),
            findForegroundPackage(records)
        )
    }

    private fun findForegroundPackage(records: List<ForegroundEventRecord>): String? {
        var last: ForegroundEventRecord? = null
        for (record in records) {
            if (record.isForegroundEnter) {
                last = record
            } else if (record.packageName.isEmpty() ||
                (record.packageName == last?.packageName && record.className == last.className)
            ) {
                last = null
            }
        }
        return last?.packageName
    }

    fun getTodayUsageMapMillis(context: Context): Map<String, Long> = takeSnapshot(context).usageMillis

    fun getTodayUsageMinutes(context: Context, packageName: String): Int =
        millisToWholeMinutes(takeSnapshot(context).usageMillis[packageName] ?: 0L)

    /**
     * Foreground time per package inside `[startOfDay, now]`. A package stays open while at
     * least one of its activities is resumed. An exit record with an empty package closes all.
     */
    fun computeEventDurationsMillis(
        records: List<ForegroundEventRecord>,
        startOfDay: Long,
        now: Long
    ): Map<String, Long> {
        val totals = HashMap<String, Long>()
        val startedAt = HashMap<String, Long>()
        val resumed = HashMap<String, HashSet<String>>()

        fun close(pkg: String, at: Long) {
            val start = startedAt.remove(pkg) ?: return
            val duration = at.coerceIn(startOfDay, now) - start.coerceIn(startOfDay, now)
            if (duration > 0L) totals[pkg] = (totals[pkg] ?: 0L) + duration
        }

        for (record in records.sortedBy { it.timestampMillis }) {
            val pkg = record.packageName
            if (record.isForegroundEnter) {
                resumed.getOrPut(pkg) { HashSet() }.add(record.className)
                if (!startedAt.containsKey(pkg)) startedAt[pkg] = record.timestampMillis
            } else if (pkg.isEmpty()) {
                startedAt.keys.toList().forEach { close(it, record.timestampMillis) }
                resumed.clear()
            } else {
                val set = resumed[pkg] ?: continue
                set.remove(record.className)
                if (set.isEmpty()) close(pkg, record.timestampMillis)
            }
        }

        startedAt.keys.toList().forEach { close(it, now) }
        return totals
    }

    fun millisToWholeMinutes(millis: Long): Int {
        if (millis <= 0L) return 0
        return (millis / 60_000L).toInt()
    }

    /**
     * Formats [totalMinutes] into a concise readable string such as "1h 25m", "15m", or "2h".
     */
    fun formatMinutes(context: Context, totalMinutes: Int): String {
        val safeMinutes = totalMinutes.coerceAtLeast(0)
        val hours = safeMinutes / 60
        val minutes = safeMinutes % 60
        return when {
            hours > 0 && minutes > 0 -> context.getString(R.string.time_hours_minutes, hours, minutes)
            hours > 0 -> context.getString(R.string.time_hours_only, hours)
            else -> context.getString(R.string.time_minutes_only, minutes)
        }
    }
}
