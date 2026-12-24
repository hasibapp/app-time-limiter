package com.example

import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.data.AppPreferences
import com.example.databinding.ActivityMainBinding
import com.example.databinding.BottomSheetBackgroundAppsBinding
import com.example.databinding.BottomSheetSettingsBinding
import com.example.databinding.DialogSetLimitBinding
import com.example.model.AppLimitItem
import com.example.ui.AppFilter
import com.example.ui.AppLimitAdapter
import com.example.ui.BackgroundAppAdapter
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.util.PermissionHelper
import com.example.util.ShizukuHelper
import rikka.shizuku.Shizuku
import com.example.util.UsageTracker
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

/**
 * Main screen of One Google built with ViewBinding and Material Design 3 XML layouts.
 * Displays the full-screen app list with search and filter chips, while Permissions and
 * Background Apps & Websites live cleanly inside the top-right Settings sheet.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels()
    private lateinit var appAdapter: AppLimitAdapter

    private var activeSettingsSheetBinding: BottomSheetSettingsBinding? = null
    private var activeBgSheetBinding: BottomSheetBackgroundAppsBinding? = null
    private var activeBgAdapter: BackgroundAppAdapter? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        AppPreferences.applySavedTheme(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applyWindowInsets()
        setupToolbar()
        setupSearchAndFilters()
        setupRecyclerView()
        observeUiState()
        Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
        Shizuku.addBinderReceivedListenerSticky(shizukuBinderListener)
    }

    private val shizukuPermissionListener =
        Shizuku.OnRequestPermissionResultListener { _, result ->
            if (result == PackageManager.PERMISSION_GRANTED) applyShizukuFix()
            refreshPermissionStatuses()
        }

    private val shizukuBinderListener = Shizuku.OnBinderReceivedListener {
        applyShizukuFix()
        refreshPermissionStatuses()
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
        Shizuku.removeBinderReceivedListener(shizukuBinderListener)
        super.onDestroy()
    }

    private fun applyShizukuFix() {
        if (!AppPreferences.isShizukuModeEnabled(this) || !ShizukuHelper.isReady()) return
        ShizukuHelper.applyBackgroundFix(this) { success ->
            runOnUiThread {
                if (!success) {
                    Toast.makeText(this, R.string.toast_shizuku_failed, Toast.LENGTH_LONG).show()
                }
                refreshPermissionStatuses()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applyShizukuFix()
        refreshPermissionStatuses()
        viewModel.refreshAll()
    }

    private fun applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootCoordinator) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.appBar.updatePadding(top = systemBars.top)
            binding.rvApps.updatePadding(
                bottom = systemBars.bottom + resources.getDimensionPixelSize(R.dimen.list_bottom_padding)
            )
            insets
        }
    }

    private fun setupToolbar() {
        updateThemeMenuIcon()
        binding.toolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_refresh -> {
                    refreshPermissionStatuses()
                    viewModel.refreshAll()
                    Toast.makeText(this, R.string.toast_refreshed, Toast.LENGTH_SHORT).show()
                    true
                }
                R.id.action_toggle_theme -> {
                    AppPreferences.toggleDarkLightTheme(this)
                    updateThemeMenuIcon()
                    true
                }
                R.id.action_settings -> {
                    showSettingsBottomSheet()
                    true
                }
                R.id.action_reset_all -> {
                    showResetAllConfirmationDialog()
                    true
                }
                else -> false
            }
        }
    }

    private fun updateThemeMenuIcon() {
        val themeItem = binding.toolbar.menu.findItem(R.id.action_toggle_theme) ?: return
        val isDark = AppPreferences.isDarkThemeActive(this)
        themeItem.setIcon(if (isDark) R.drawable.ic_light_mode else R.drawable.ic_dark_mode)
    }

    private fun showSettingsBottomSheet() {
        val sheetDialog = BottomSheetDialog(this)
        val sheetBinding = BottomSheetSettingsBinding.inflate(layoutInflater)
        sheetDialog.setContentView(sheetBinding.root)

        sheetBinding.btnUsageAccess.setOnClickListener {
            PermissionHelper.openUsageAccessSettings(this)
        }
        sheetBinding.btnAccessibility.setOnClickListener {
            PermissionHelper.openAccessibilitySettings(this)
        }
        sheetBinding.btnBatteryOptimization.setOnClickListener {
            PermissionHelper.openBatteryOptimizationSettings(this)
        }
        sheetBinding.btnRefreshBg.setOnClickListener {
            viewModel.refreshBackgroundApps()
            Toast.makeText(this, R.string.toast_refreshed, Toast.LENGTH_SHORT).show()
        }
        sheetBinding.btnOpenBgSheet.setOnClickListener {
            sheetDialog.dismiss()
            showBackgroundAppsBottomSheet()
        }
        sheetBinding.cardBackgroundActivity.setOnClickListener {
            sheetDialog.dismiss()
            showBackgroundAppsBottomSheet()
        }

        sheetBinding.switchShizuku.isChecked = AppPreferences.isShizukuModeEnabled(this)
        sheetBinding.switchShizuku.setOnCheckedChangeListener { _, checked ->
            AppPreferences.setShizukuModeEnabled(this, checked)
            if (checked) {
                when {
                    !ShizukuHelper.isRunning() ->
                        Toast.makeText(this, R.string.toast_shizuku_not_running, Toast.LENGTH_LONG).show()
                    !ShizukuHelper.isReady() -> ShizukuHelper.requestPermission()
                    else -> applyShizukuFix()
                }
            }
            refreshPermissionStatuses()
        }

        activeSettingsSheetBinding = sheetBinding
        sheetDialog.setOnDismissListener {
            activeSettingsSheetBinding = null
        }

        refreshPermissionStatuses()
        updateBackgroundSummary(viewModel.uiState.value)
        sheetDialog.show()
    }

    private fun refreshPermissionStatuses() {
        val settingsBinding = activeSettingsSheetBinding ?: return

        settingsBinding.tvShizukuStatus.setText(
            when {
                !ShizukuHelper.isRunning() -> R.string.shizuku_not_running
                !ShizukuHelper.isReady() -> R.string.shizuku_no_permission
                else -> R.string.shizuku_ready
            }
        )

        val hasUsageAccess = PermissionHelper.hasUsageAccessPermission(this)
        settingsBinding.tvUsageStatus.text = getString(
            if (hasUsageAccess) R.string.status_granted else R.string.status_not_granted
        )
        settingsBinding.tvUsageStatus.setTextColor(
            ContextCompat.getColor(
                this,
                if (hasUsageAccess) R.color.status_granted_fg else R.color.status_denied_fg
            )
        )
        settingsBinding.ivUsageStatus.setImageResource(
            if (hasUsageAccess) R.drawable.ic_check_circle else R.drawable.ic_warning_circle
        )

        val hasAccessibility = PermissionHelper.isAccessibilityServiceEnabled(this)
        settingsBinding.tvAccessibilityStatus.text = getString(
            if (hasAccessibility) R.string.status_granted else R.string.status_not_granted
        )
        settingsBinding.tvAccessibilityStatus.setTextColor(
            ContextCompat.getColor(
                this,
                if (hasAccessibility) R.color.status_granted_fg else R.color.status_denied_fg
            )
        )
        settingsBinding.ivAccessibilityStatus.setImageResource(
            if (hasAccessibility) R.drawable.ic_check_circle else R.drawable.ic_warning_circle
        )

        val ignoringBattery = PermissionHelper.isIgnoringBatteryOptimizations(this)
        settingsBinding.tvBatteryStatus.text = getString(
            if (ignoringBattery) R.string.status_unrestricted else R.string.status_optimized
        )
        settingsBinding.tvBatteryStatus.setTextColor(
            ContextCompat.getColor(
                this,
                if (ignoringBattery) R.color.status_granted_fg else R.color.status_warning_fg
            )
        )
        settingsBinding.ivBatteryStatus.setImageResource(
            if (ignoringBattery) R.drawable.ic_check_circle else R.drawable.ic_warning_circle
        )
    }

    private fun setupSearchAndFilters() {
        binding.etSearch.doAfterTextChanged { editable ->
            viewModel.updateSearchQuery(editable?.toString().orEmpty())
        }

        binding.chipGroupFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            val filter = when (checkedIds.firstOrNull()) {
                R.id.chip_limited -> AppFilter.LIMITED
                R.id.chip_used_today -> AppFilter.USED_TODAY
                else -> AppFilter.ALL
            }
            viewModel.updateFilter(filter)
        }
    }

    private fun setupRecyclerView() {
        appAdapter = AppLimitAdapter { appItem ->
            showSetLimitDialog(appItem)
        }
        binding.rvApps.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = appAdapter
            setHasFixedSize(false)
        }
    }

    private fun observeUiState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    binding.progressLoading.visibility =
                        if (state.isLoading) View.VISIBLE else View.GONE

                    appAdapter.submitList(state.apps)

                    binding.layoutEmptyState.visibility =
                        if (!state.isLoading && state.apps.isEmpty()) View.VISIBLE else View.GONE

                    binding.toolbar.subtitle = if (state.totalInstalledCount > 0) {
                        getString(
                            R.string.toolbar_subtitle_format,
                            state.limitedCount,
                            state.totalInstalledCount
                        )
                    } else {
                        null
                    }

                    updateBackgroundSummary(state)
                }
            }
        }
    }

    private fun updateBackgroundSummary(state: MainUiState) {
        val bgApps = state.backgroundApps
        val browserCount = bgApps.count { it.isBrowser }
        val nonBrowserRecentCount = bgApps.count { !it.isBrowser }
        val summaryText = if (bgApps.isNotEmpty()) {
            getString(R.string.bg_summary_format, nonBrowserRecentCount, browserCount)
        } else {
            getString(R.string.bg_summary_grant_hint)
        }

        activeSettingsSheetBinding?.tvBgSummary?.text = summaryText

        activeBgSheetBinding?.let { sheetBinding ->
            sheetBinding.tvSheetSummary.text = summaryText
            sheetBinding.progressBgLoading.visibility =
                if (state.isBackgroundLoading && bgApps.isEmpty()) View.VISIBLE else View.GONE
            sheetBinding.layoutBgEmpty.visibility =
                if (!state.isBackgroundLoading && bgApps.isEmpty()) View.VISIBLE else View.GONE
            activeBgAdapter?.submitList(bgApps)
        }
    }

    private fun showBackgroundAppsBottomSheet() {
        val sheetDialog = BottomSheetDialog(this)
        val sheetBinding = BottomSheetBackgroundAppsBinding.inflate(layoutInflater)
        sheetDialog.setContentView(sheetBinding.root)

        val bgAdapter = BackgroundAppAdapter { item ->
            PermissionHelper.openAppDetailsSettings(this, item.packageName)
        }

        sheetBinding.rvBackgroundApps.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = bgAdapter
        }

        sheetBinding.btnSheetRefresh.setOnClickListener {
            viewModel.refreshBackgroundApps()
            Toast.makeText(this, R.string.toast_refreshed, Toast.LENGTH_SHORT).show()
        }

        activeBgSheetBinding = sheetBinding
        activeBgAdapter = bgAdapter

        sheetDialog.setOnDismissListener {
            activeBgSheetBinding = null
            activeBgAdapter = null
        }

        updateBackgroundSummary(viewModel.uiState.value)
        viewModel.refreshBackgroundApps()
        sheetDialog.show()
    }

    private fun showSetLimitDialog(item: AppLimitItem) {
        val dialogBinding = DialogSetLimitBinding.inflate(layoutInflater)

        dialogBinding.ivDialogAppIcon.setImageDrawable(item.icon)
        dialogBinding.ivDialogAppIcon.contentDescription =
            getString(R.string.app_icon_desc, item.appName)
        dialogBinding.tvDialogAppName.text = item.appName
        val formattedUsage = UsageTracker.formatMinutes(this, item.usageMinutesToday)
        dialogBinding.tvDialogUsageToday.text =
            getString(R.string.usage_today_format, formattedUsage)

        dialogBinding.npHours.apply {
            minValue = 0
            maxValue = 23
            wrapSelectorWheel = true
        }
        dialogBinding.npMinutes.apply {
            minValue = 0
            maxValue = 59
            wrapSelectorWheel = true
        }

        // Each icon keeps its own time: [0] = app limit, [1] = Wi-Fi off.
        val savedWifi = AppPreferences.getWifiOffMinutes(this, item.packageName)
        val times = intArrayOf(if (item.hasLimit) item.limitMinutes else 30, savedWifi)
        val edited = booleanArrayOf(false, false)
        var mode = 0

        fun showMode(newMode: Int) {
            mode = newMode
            dialogBinding.npHours.value = times[mode] / 60
            dialogBinding.npMinutes.value = times[mode] % 60
            dialogBinding.tvDialogSectionTitle.setText(
                if (mode == 0) R.string.dialog_set_limit_title else R.string.dialog_wifi_title
            )
            dialogBinding.tvDialogHelper.setText(
                if (mode == 0) R.string.dialog_limit_helper else R.string.dialog_wifi_helper
            )
        }

        val onPicked = android.widget.NumberPicker.OnValueChangeListener { _, _, _ ->
            times[mode] = dialogBinding.npHours.value * 60 + dialogBinding.npMinutes.value
            edited[mode] = true
        }
        dialogBinding.npHours.setOnValueChangedListener(onPicked)
        dialogBinding.npMinutes.setOnValueChangedListener(onPicked)
        dialogBinding.toggleMode.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) showMode(if (checkedId == R.id.btn_mode_wifi) 1 else 0)
        }
        showMode(0)

        val dialog = MaterialAlertDialogBuilder(this)
            .setView(dialogBinding.root)
            .create()

        dialogBinding.btnSaveLimit.setOnClickListener {
            // Save the selected setting, plus the other one if it was also changed.
            if (mode == 0 || edited[0]) {
                viewModel.saveLimit(item.packageName, times[0])
                val toastMsg = if (times[0] <= 0) {
                    getString(R.string.toast_limit_removed, item.appName)
                } else {
                    getString(R.string.toast_limit_saved, item.appName)
                }
                Toast.makeText(this, toastMsg, Toast.LENGTH_SHORT).show()
            }
            val savesWifi = mode == 1 || edited[1]
            if (savesWifi) {
                AppPreferences.setWifiOffMinutes(this, item.packageName, times[1])
                Toast.makeText(this, R.string.toast_wifi_saved, Toast.LENGTH_SHORT).show()
            }
            if (!PermissionHelper.hasUsageAccessPermission(this) ||
                !PermissionHelper.isAccessibilityServiceEnabled(this)
            ) {
                Toast.makeText(this, R.string.toast_permissions_missing, Toast.LENGTH_LONG).show()
            } else if (savesWifi && times[1] > 0 &&
                !(AppPreferences.isShizukuModeEnabled(this) && ShizukuHelper.isReady())
            ) {
                Toast.makeText(this, R.string.toast_wifi_needs_shizuku, Toast.LENGTH_LONG).show()
            }
            dialog.dismiss()
        }

        dialogBinding.btnResetLimit.setOnClickListener {
            if (mode == 0) {
                viewModel.resetLimit(item.packageName)
                Toast.makeText(
                    this,
                    getString(R.string.toast_limit_removed, item.appName),
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                AppPreferences.setWifiOffMinutes(this, item.packageName, 0)
                Toast.makeText(this, R.string.toast_wifi_saved, Toast.LENGTH_SHORT).show()
            }
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun showResetAllConfirmationDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_reset_all_title)
            .setMessage(R.string.dialog_reset_all_message)
            .setNegativeButton(R.string.btn_cancel, null)
            .setPositiveButton(R.string.btn_reset_all_confirm) { _, _ ->
                viewModel.resetAllLimits()
                Toast.makeText(this, R.string.toast_all_limits_reset, Toast.LENGTH_SHORT).show()
            }
            .show()
    }
}
