package com.example.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import java.util.concurrent.ConcurrentHashMap

/**
 * Tracks known/installed browser packages and caches the latest visited website domain
 * captured safely from browser address bars by [com.example.service.AppBlockerAccessibilityService].
 */
object BrowserSiteStore {

    private const val PREFS_NAME = "drive_game_browser_sites"
    private const val KEY_PREFIX_SITE = "site_"
    private const val KEY_PREFIX_TIME = "site_time_"

    val KNOWN_BROWSER_PACKAGES = setOf(
        "com.android.chrome",
        "com.chrome.beta",
        "com.chrome.dev",
        "com.chrome.canary",
        "com.brave.browser",
        "org.mozilla.firefox",
        "org.mozilla.firefox_beta",
        "org.mozilla.focus",
        "com.opera.browser",
        "com.opera.mini.native",
        "com.opera.gx",
        "com.microsoft.emmx",
        "com.sec.android.app.sbrowser",
        "com.duckduckgo.mobile.android",
        "com.vivaldi.browser",
        "com.kiwibrowser.browser",
        "com.UCMobile.intl"
    )

    private val PLACEHOLDER_PREFIXES = listOf(
        "search or type",
        "search google",
        "ask or search",
        "enter search",
        "type a url",
        "find in page"
    )

    private val DOMAIN_REGEX = Regex(
        pattern = "^(?:https?://)?(?:www\\.)?([a-zA-Z0-9-]+(?:\\.[a-zA-Z0-9-]+)+)(?:[:/?#].*)?$"
    )

    private val inMemorySites = ConcurrentHashMap<String, String>()

    @Volatile
    private var cachedInstalledBrowsers: Set<String>? = null

    fun getInstalledBrowserPackages(context: Context): Set<String> {
        cachedInstalledBrowsers?.let { return it }
        val discovered = HashSet<String>(KNOWN_BROWSER_PACKAGES)
        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
        val pm = context.packageManager
        val resolved = pm.queryIntentActivities(viewIntent, PackageManager.MATCH_DEFAULT_ONLY)
        resolved.mapNotNull { it.activityInfo?.packageName }.forEach { discovered.add(it) }
        cachedInstalledBrowsers = discovered
        return discovered
    }

    fun isKnownOrInstalledBrowser(context: Context, packageName: String): Boolean {
        if (KNOWN_BROWSER_PACKAGES.contains(packageName)) return true
        return getInstalledBrowserPackages(context).contains(packageName)
    }

    fun saveVisitedSite(context: Context, packageName: String, domain: String) {
        if (domain.isBlank()) return
        inMemorySites[packageName] = domain
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PREFIX_SITE + packageName, domain)
            .putLong(KEY_PREFIX_TIME + packageName, System.currentTimeMillis())
            .apply()
    }

    fun getVisitedSite(context: Context, packageName: String): String? {
        inMemorySites[packageName]?.let { return it }
        val stored = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PREFIX_SITE + packageName, null)
        if (!stored.isNullOrBlank()) {
            inMemorySites[packageName] = stored
        }
        return stored
    }

    /**
     * Extracts a clean domain/host from raw URL bar text (e.g. "https://m.youtube.com/watch?v=1" -> "m.youtube.com").
     * Returns null if the text is a search hint, blank, or not a valid domain/URL.
     */
    fun extractDomainFromText(rawText: String?): String? {
        val candidate = rawText?.trim()?.lowercase() ?: return null
        if (candidate.length < 4 || candidate.length > 256) return null
        if (candidate.contains(' ')) return null
        if (PLACEHOLDER_PREFIXES.any { candidate.startsWith(it) }) return null
        if (candidate.startsWith("about:") || candidate.startsWith("chrome://")) return null

        val match = DOMAIN_REGEX.matchEntire(candidate) ?: return null
        val host = match.groupValues.getOrNull(1)?.trim('.') ?: return null
        return host.takeIf { it.contains('.') && !it.endsWith(".") }
    }
}
