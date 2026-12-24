package com.example

import android.content.Context
import android.graphics.drawable.ColorDrawable
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppPreferences
import com.example.data.BrowserSiteStore
import com.example.model.AppLimitItem
import com.example.ui.AppFilter
import com.example.ui.MainViewModel
import com.example.util.ProtectedAppsHelper
import com.example.util.UsageTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AppPreferences.resetAllLimits(context)
    }

    @Test
    fun `app name matches One Google`() {
        val appName = context.getString(R.string.app_name)
        assertEquals("One Google", appName)
    }

    @Test
    fun `protected packages always include own app, settings, and system ui`() {
        assertTrue(ProtectedAppsHelper.isProtectedPackage(context, context.packageName))
        assertTrue(ProtectedAppsHelper.isProtectedPackage(context, "com.android.settings"))
        assertTrue(ProtectedAppsHelper.isProtectedPackage(context, "com.android.systemui"))
        assertTrue(ProtectedAppsHelper.isProtectedPackage(context, null))
        assertFalse(ProtectedAppsHelper.isProtectedPackage(context, "com.example.somegame"))
    }

    @Test
    fun `limits persist and zero removes limit`() {
        val pkg = "com.example.video"
        AppPreferences.setAppLimitMinutes(context, pkg, 90)
        assertEquals(90, AppPreferences.getAppLimitMinutes(context, pkg))

        AppPreferences.setAppLimitMinutes(context, pkg, 0)
        assertEquals(0, AppPreferences.getAppLimitMinutes(context, pkg))

        AppPreferences.setAppLimitMinutes(context, pkg, 45)
        AppPreferences.resetAllLimits(context)
        assertEquals(0, AppPreferences.getAppLimitMinutes(context, pkg))
    }

    @Test
    fun `usage time formats cleanly`() {
        assertEquals("0m", UsageTracker.formatMinutes(context, 0))
        assertEquals("15m", UsageTracker.formatMinutes(context, 15))
        assertEquals("2h", UsageTracker.formatMinutes(context, 120))
        assertEquals("1h 25m", UsageTracker.formatMinutes(context, 85))
    }

    @Test
    fun `search and filter chips combine accurately`() {
        val dummyIcon = ColorDrawable(0)
        val apps = listOf(
            AppLimitItem("com.a.tube", "TubePlay", dummyIcon, usageMinutesToday = 40, limitMinutes = 60),
            AppLimitItem("com.b.chat", "QuickChat", dummyIcon, usageMinutesToday = 0, limitMinutes = 30),
            AppLimitItem("com.c.notes", "QuickNotes", dummyIcon, usageMinutesToday = 20, limitMinutes = 0)
        )

        val limitedQuick = MainViewModel.filterAndSortApps(apps, "quick", AppFilter.LIMITED)
        assertEquals(listOf("com.b.chat"), limitedQuick.map { it.packageName })

        val usedToday = MainViewModel.filterAndSortApps(apps, "", AppFilter.USED_TODAY)
        assertEquals(listOf("com.a.tube", "com.c.notes"), usedToday.map { it.packageName })
    }

    @Test
    fun `browser domain extractor parses valid urls and ignores hints`() {
        assertEquals("youtube.com", BrowserSiteStore.extractDomainFromText("https://www.youtube.com/watch?v=123"))
        assertEquals("m.facebook.com", BrowserSiteStore.extractDomainFromText("m.facebook.com/home"))
        assertNull(BrowserSiteStore.extractDomainFromText("Search or type URL"))
        assertNull(BrowserSiteStore.extractDomainFromText("chrome://settings"))
        assertNull(BrowserSiteStore.extractDomainFromText("hello world"))
    }

    @Test
    fun `usage event calculation includes active unpaused foreground session`() {
        val startOfDay = 1_000_000L
        val now = startOfDay + 10 * 60_000L // 10 minutes into the day
        val records = listOf(
            // Closed 3-minute session
            UsageTracker.ForegroundEventRecord("com.game.drive", startOfDay + 60_000L, isForegroundEnter = true, isForegroundExit = false),
            UsageTracker.ForegroundEventRecord("com.game.drive", startOfDay + 4 * 60_000L, isForegroundEnter = false, isForegroundExit = true),
            // Ongoing 2-minute active session up to 'now'
            UsageTracker.ForegroundEventRecord("com.game.drive", startOfDay + 8 * 60_000L, isForegroundEnter = true, isForegroundExit = false)
        )

        val durations = UsageTracker.computeEventDurationsMillis(records, startOfDay, now)
        assertEquals(5 * 60_000L, durations["com.game.drive"])
        assertEquals(5, UsageTracker.millisToWholeMinutes(durations["com.game.drive"] ?: 0L))
    }

    @Test
    fun `transient system ui helper identifies systemui and android`() {
        assertTrue(ProtectedAppsHelper.isTransientSystemUiPackage("com.android.systemui"))
        assertTrue(ProtectedAppsHelper.isTransientSystemUiPackage("android"))
        assertFalse(ProtectedAppsHelper.isTransientSystemUiPackage("com.example.game"))
    }
}
