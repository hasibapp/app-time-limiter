package com.example.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import com.example.service.AppBlockerAccessibilityService
import rikka.shizuku.Shizuku
import java.util.concurrent.Executors

/** Runs shell (ADB-level) commands through Shizuku. All commands run off the main thread. */
object ShizukuHelper {

    private const val TAG = "ShizukuHelper"
    private val executor = Executors.newSingleThreadExecutor()

    fun isRunning(): Boolean = try {
        Shizuku.pingBinder()
    } catch (_: Throwable) {
        false
    }

    fun isReady(): Boolean = try {
        isRunning() && !Shizuku.isPreV11() &&
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
    }

    fun requestPermission() {
        try {
            Shizuku.requestPermission(100)
        } catch (e: Throwable) {
            Log.w(TAG, "Permission request failed", e)
        }
    }

    private fun run(vararg command: String): Boolean = try {
        val method = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java
        )
        method.isAccessible = true
        val process = method.invoke(null, arrayOf(*command), null, null) as Process
        process.inputStream.bufferedReader().use { it.readText() }
        process.waitFor() == 0
    } catch (e: Throwable) {
        Log.w(TAG, "Command failed: ${command.joinToString(" ")}", e)
        false
    }

    fun forceStop(packageName: String) {
        executor.execute { run("am", "force-stop", packageName) }
    }

    fun disableWifi() {
        executor.execute { run("svc", "wifi", "disable") }
    }

    /** Removes background restrictions for this app and re-enables its accessibility service. */
    fun applyBackgroundFix(context: Context, onDone: (Boolean) -> Unit = {}) {
        val app = context.applicationContext
        executor.execute {
            val pkg = app.packageName
            var ok = run("cmd", "appops", "set", pkg, "GET_USAGE_STATS", "allow")
            ok = run("dumpsys", "deviceidle", "whitelist", "+$pkg") && ok
            // Not present on every Android version, so failures here are ignored.
            run("cmd", "appops", "set", pkg, "RUN_IN_BACKGROUND", "allow")
            run("cmd", "appops", "set", pkg, "RUN_ANY_IN_BACKGROUND", "allow")
            run("cmd", "appops", "set", pkg, "ACCESS_RESTRICTED_SETTINGS", "allow")
            run("am", "set-standby-bucket", pkg, "active")
            ok = enableAccessibility(app) && ok
            onDone(ok)
        }
    }

    private fun enableAccessibility(context: Context): Boolean {
        if (PermissionHelper.isAccessibilityServiceEnabled(context)) return true
        val own = ComponentName(context, AppBlockerAccessibilityService::class.java).flattenToString()
        val current = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        val merged = (current.split(':').filter { it.isNotBlank() } + own).distinct().joinToString(":")
        return run("settings", "put", "secure", "enabled_accessibility_services", merged) &&
            run("settings", "put", "secure", "accessibility_enabled", "1")
    }
}
