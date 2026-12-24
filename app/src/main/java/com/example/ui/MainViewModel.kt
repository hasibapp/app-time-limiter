package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppPreferences
import com.example.data.AppRepository
import com.example.data.BackgroundMonitorRepository
import com.example.model.AppLimitItem
import com.example.model.BackgroundAppItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppFilter {
    ALL,
    LIMITED,
    USED_TODAY
}

data class MainUiState(
    val apps: List<AppLimitItem> = emptyList(),
    val totalInstalledCount: Int = 0,
    val limitedCount: Int = 0,
    val isLoading: Boolean = true,
    val selectedFilter: AppFilter = AppFilter.ALL,
    val backgroundApps: List<BackgroundAppItem> = emptyList(),
    val isBackgroundLoading: Boolean = true
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AppRepository(application.applicationContext)
    private val backgroundRepository = BackgroundMonitorRepository(application.applicationContext)

    private val allAppsFlow = MutableStateFlow<List<AppLimitItem>>(emptyList())
    private val searchQueryFlow = MutableStateFlow("")
    private val filterFlow = MutableStateFlow(AppFilter.ALL)
    private val loadingFlow = MutableStateFlow(true)
    private val backgroundAppsFlow = MutableStateFlow<List<BackgroundAppItem>>(emptyList())
    private val backgroundLoadingFlow = MutableStateFlow(true)

    val uiState: StateFlow<MainUiState> = combine(
        allAppsFlow,
        searchQueryFlow,
        filterFlow,
        loadingFlow,
        backgroundAppsFlow,
        backgroundLoadingFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val allApps = values[0] as List<AppLimitItem>
        val query = values[1] as String
        val filter = values[2] as AppFilter
        val isLoading = values[3] as Boolean
        @Suppress("UNCHECKED_CAST")
        val bgApps = values[4] as List<BackgroundAppItem>
        val isBgLoading = values[5] as Boolean

        val filtered = filterAndSortApps(allApps, query, filter)
        MainUiState(
            apps = filtered,
            totalInstalledCount = allApps.size,
            limitedCount = allApps.count { it.hasLimit },
            isLoading = isLoading,
            selectedFilter = filter,
            backgroundApps = bgApps,
            isBackgroundLoading = isBgLoading
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MainUiState()
    )

    fun refreshAll() {
        refreshApps()
        refreshBackgroundApps()
    }

    fun refreshApps() {
        viewModelScope.launch(Dispatchers.IO) {
            if (allAppsFlow.value.isEmpty()) {
                loadingFlow.value = true
            }
            val loaded = repository.loadLaunchableApps()
            allAppsFlow.value = loaded
            loadingFlow.value = false
        }
    }

    fun refreshBackgroundApps() {
        viewModelScope.launch(Dispatchers.IO) {
            backgroundLoadingFlow.value = true
            val loaded = backgroundRepository.loadBackgroundAppsAndWebsites()
            backgroundAppsFlow.value = loaded
            backgroundLoadingFlow.value = false
        }
    }

    fun updateSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun updateFilter(filter: AppFilter) {
        filterFlow.value = filter
    }

    fun saveLimit(packageName: String, totalMinutes: Int) {
        AppPreferences.setAppLimitMinutes(getApplication(), packageName, totalMinutes)
        allAppsFlow.value = allAppsFlow.value.map { item ->
            if (item.packageName == packageName) {
                item.copy(limitMinutes = totalMinutes.coerceAtLeast(0))
            } else {
                item
            }
        }
    }

    fun resetLimit(packageName: String) {
        AppPreferences.resetAppLimit(getApplication(), packageName)
        allAppsFlow.value = allAppsFlow.value.map { item ->
            if (item.packageName == packageName) {
                item.copy(limitMinutes = 0)
            } else {
                item
            }
        }
    }

    fun resetAllLimits() {
        AppPreferences.resetAllLimits(getApplication())
        allAppsFlow.value = allAppsFlow.value.map { item ->
            if (item.limitMinutes > 0) item.copy(limitMinutes = 0) else item
        }
    }

    companion object {
        fun filterAndSortApps(
            apps: List<AppLimitItem>,
            query: String,
            filter: AppFilter
        ): List<AppLimitItem> {
            val trimmedQuery = query.trim().lowercase()

            val filtered = apps.filter { item ->
                val matchesFilter = when (filter) {
                    AppFilter.ALL -> true
                    AppFilter.LIMITED -> item.hasLimit
                    AppFilter.USED_TODAY -> item.usageMinutesToday > 0
                }
                if (!matchesFilter) return@filter false

                if (trimmedQuery.isEmpty()) {
                    true
                } else {
                    item.appName.lowercase().contains(trimmedQuery) ||
                        item.packageName.lowercase().contains(trimmedQuery)
                }
            }

            return if (filter == AppFilter.USED_TODAY) {
                filtered.sortedWith(
                    compareByDescending<AppLimitItem> { it.usageMinutesToday }
                        .thenBy { it.appName.lowercase() }
                )
            } else {
                filtered
            }
        }
    }
}
