package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.JustHappenedRepository
import com.example.database.DeviceEvent
import com.example.database.GeneratedExplanation
import com.example.database.UserSettings
import com.example.domain.CorrelationEngine
import com.example.monitoring.MonitoringService
import com.example.utilities.UsageStatsHelper
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class JustHappenedViewModel(
    private val repository: JustHappenedRepository,
    private val context: Context
) : ViewModel() {

    private val correlationEngine = CorrelationEngine()

    // Search and filters
    val searchQuery = MutableStateFlow("")
    val selectedCategory = MutableStateFlow("ALL") // ALL, NOTIFICATION, SCREEN, BATTERY, CONNECTIVITY, SYSTEM
    val selectedApp = MutableStateFlow<String?>(null)

    // Monitoring active state
    private val _monitoringActive = MutableStateFlow(MonitoringService.isRunning)
    val monitoringActive: StateFlow<Boolean> = _monitoringActive.asStateFlow()

    // Analysis state
    private val _isAnalyzing = MutableStateFlow(false)
    val isAnalyzing: StateFlow<Boolean> = _isAnalyzing.asStateFlow()

    private val _activeExplanation = MutableStateFlow<GeneratedExplanation?>(null)
    val activeExplanation: StateFlow<GeneratedExplanation?> = _activeExplanation.asStateFlow()

    // Settings flow
    val userSettings = repository.userSettingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UserSettings()
    )

    // Excluded applications flow
    val excludedApps = repository.allExcludedAppsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    // Filtered events
    val filteredEvents: StateFlow<List<DeviceEvent>> = combine(
        repository.allEventsFlow,
        searchQuery,
        selectedCategory,
        selectedApp
    ) { events, query, category, app ->
        events.filter { event ->
            val matchesQuery = query.isEmpty() ||
                    event.title.contains(query, ignoreCase = true) ||
                    event.description.contains(query, ignoreCase = true) ||
                    (event.relatedAppName?.contains(query, ignoreCase = true) ?: false)

            val matchesCategory = category == "ALL" || event.category.equals(category, ignoreCase = true)

            val matchesApp = app == null || event.relatedAppPackage == app

            matchesQuery && matchesCategory && matchesApp
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    // Latest explanation from DB
    val latestExplanation = repository.latestExplanationFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    // Available app packages in history (for filters)
    val availableAppFilters: StateFlow<List<Pair<String, String>>> = repository.allEventsFlow.map { events ->
        events.filter { it.relatedAppPackage != null && it.relatedAppName != null }
            .map { it.relatedAppPackage!! to it.relatedAppName!! }
            .distinctBy { it.first }
            .sortedBy { it.second }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    init {
        // Retrieve latest explanation upon start
        viewModelScope.launch {
            repository.latestExplanationFlow.collect {
                _activeExplanation.value = it
            }
        }
    }

    fun updateMonitoringState(active: Boolean) {
        viewModelScope.launch {
            val currentSettings = repository.getSettingsDirectly()
            repository.updateSettings(currentSettings.copy(persistentNotificationEnabled = active))
            if (active) {
                MonitoringService.start(context)
            } else {
                MonitoringService.stop(context)
            }
            _monitoringActive.value = active
        }
    }

    fun setOnboardingCompleted() {
        viewModelScope.launch {
            val currentSettings = repository.getSettingsDirectly()
            repository.updateSettings(currentSettings.copy(onboardingCompleted = true))
        }
    }

    fun setHideNotificationContent(hide: Boolean) {
        viewModelScope.launch {
            val currentSettings = repository.getSettingsDirectly()
            repository.updateSettings(currentSettings.copy(hideNotificationContent = hide))
        }
    }

    fun setEventRetention(days: Int) {
        viewModelScope.launch {
            val currentSettings = repository.getSettingsDirectly()
            repository.updateSettings(currentSettings.copy(eventRetentionDays = days))
        }
    }

    fun toggleMonitoringCategory(category: String, enabled: Boolean) {
        viewModelScope.launch {
            val currentSettings = repository.getSettingsDirectly()
            val categories = currentSettings.monitoringCategories.split(",").filter { it.isNotEmpty() }.toMutableList()
            if (enabled) {
                if (!categories.contains(category)) categories.add(category)
            } else {
                categories.remove(category)
            }
            repository.updateSettings(currentSettings.copy(monitoringCategories = categories.joinToString(",")))
        }
    }

    fun excludeApp(packageName: String, appName: String) {
        viewModelScope.launch {
            repository.excludeApplication(packageName, appName)
        }
    }

    fun includeApp(packageName: String) {
        viewModelScope.launch {
            repository.includeApplication(packageName)
        }
    }

    fun deleteEvent(id: Int) {
        viewModelScope.launch {
            repository.deleteEventById(id)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearAllData()
            _activeExplanation.value = null
        }
    }

    fun refreshMonitoringStatus() {
        _monitoringActive.value = MonitoringService.isRunning
    }

    fun analyzeWhatJustHappened(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            _isAnalyzing.value = true
            
            // 1. Capture foreground app usage if permission is granted
            UsageStatsHelper.recordRecentAppUsage(context)

            // 2. Fetch events from the last 10 minutes
            val endTime = System.currentTimeMillis()
            val startTime = endTime - 10 * 60 * 1000
            val events = repository.getEventsInTimeRange(startTime, endTime)

            // 3. Run analysis
            val analysis = correlationEngine.analyzePastEvents(events)

            // 4. Save to Database
            val explanationId = repository.insertExplanation(
                GeneratedExplanation(
                    timestamp = endTime,
                    mainExplanation = analysis.mainExplanation,
                    confidenceScore = analysis.confidence,
                    relatedEventIds = analysis.relatedEventIds.joinToString(","),
                    alternativeExplanations = analysis.alternativeExplanations.joinToString("|"),
                    technicalDetails = analysis.technicalDetails
                )
            )

            // Update local state
            _activeExplanation.value = GeneratedExplanation(
                id = explanationId.toInt(),
                timestamp = endTime,
                mainExplanation = analysis.mainExplanation,
                confidenceScore = analysis.confidence,
                relatedEventIds = analysis.relatedEventIds.joinToString(","),
                alternativeExplanations = analysis.alternativeExplanations.joinToString("|"),
                technicalDetails = analysis.technicalDetails
            )

            _isAnalyzing.value = false
            onComplete()
        }
    }

    fun triggerDemoScenario(scenarioId: Int, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            _isAnalyzing.value = true
            val now = System.currentTimeMillis()

            when (scenarioId) {
                1 -> { // WhatsApp notification caused vibration
                    val ringerId = repository.insertEvent(DeviceEvent(
                        type = "RINGER_MODE_CHANGED",
                        title = "Ringer Mode set to Vibrate",
                        description = "Ringer mode changed to Vibrate.",
                        category = "SYSTEM",
                        timestamp = now - 5000,
                        metadata = "mode: Vibrate"
                    ))
                    val notifId = repository.insertEvent(DeviceEvent(
                        type = "NOTIFICATION_RECEIVED",
                        title = "Notification: Alice",
                        description = "Are you joining the call tonight?",
                        category = "NOTIFICATION",
                        relatedAppPackage = "com.whatsapp",
                        relatedAppName = "WhatsApp",
                        timestamp = now - 2000,
                        metadata = "packageName: com.whatsapp"
                    ))
                }
                2 -> { // Charger repeatedly disconnected
                    val id1 = repository.insertEvent(DeviceEvent(
                        type = "CHARGER_DISCONNECTED",
                        title = "Charger Disconnected",
                        description = "External power charger was disconnected.",
                        category = "BATTERY",
                        timestamp = now - 8000
                    ))
                    val id2 = repository.insertEvent(DeviceEvent(
                        type = "CHARGER_CONNECTED",
                        title = "Charger Connected",
                        description = "External power charger was connected.",
                        category = "BATTERY",
                        timestamp = now - 6000
                    ))
                    val id3 = repository.insertEvent(DeviceEvent(
                        type = "CHARGER_DISCONNECTED",
                        title = "Charger Disconnected",
                        description = "External power charger was disconnected.",
                        category = "BATTERY",
                        timestamp = now - 4000
                    ))
                    val id4 = repository.insertEvent(DeviceEvent(
                        type = "CHARGER_CONNECTED",
                        title = "Charger Connected",
                        description = "External power charger was connected.",
                        category = "BATTERY",
                        timestamp = now - 2000
                    ))
                }
                3 -> { // Bluetooth headphones disconnected
                    val btId = repository.insertEvent(DeviceEvent(
                        type = "BLUETOOTH_CHANGED",
                        title = "Bluetooth Device Disconnected",
                        description = "Bluetooth connection lost: Sony WH-1000XM4 Disconnected.",
                        category = "CONNECTIVITY",
                        timestamp = now - 4000
                    ))
                    val hsId = repository.insertEvent(DeviceEvent(
                        type = "HEADSET_CHANGED",
                        title = "Headset Unplugged",
                        description = "Headphones unplugged.",
                        category = "CONNECTIVITY",
                        timestamp = now - 2000
                    ))
                }
                4 -> { // Screen activated after notification
                    val notifId = repository.insertEvent(DeviceEvent(
                        type = "NOTIFICATION_RECEIVED",
                        title = "Notification: Telegram",
                        description = "Alice sent a photo",
                        category = "NOTIFICATION",
                        relatedAppPackage = "org.telegram.messenger",
                        relatedAppName = "Telegram",
                        timestamp = now - 3000,
                        metadata = "packageName: org.telegram.messenger"
                    ))
                    val screenId = repository.insertEvent(DeviceEvent(
                        type = "SCREEN_ON",
                        title = "Screen Turned On",
                        description = "The device screen was turned on.",
                        category = "SCREEN",
                        timestamp = now - 1000
                    ))
                }
                5 -> { // Background app battery drain
                    val appId = repository.insertEvent(DeviceEvent(
                        type = "APP_USAGE",
                        title = "App Active",
                        description = "Instagram was active in the foreground.",
                        category = "SYSTEM",
                        relatedAppPackage = "com.instagram.android",
                        relatedAppName = "Instagram",
                        timestamp = now - 120 * 1000,
                        metadata = "packageName: com.instagram.android|totalForegroundTimeMs: 180000"
                    ))
                    val batId = repository.insertEvent(DeviceEvent(
                        type = "BATTERY_CHANGED",
                        title = "Battery Updated",
                        description = "Battery percentage dropped to 48% (Charging: false).",
                        category = "BATTERY",
                        timestamp = now - 30 * 1000,
                        metadata = "level: 48|charging: false|drop: true"
                    ))
                }
                6 -> { // Wi-Fi disconnected repeatedly
                    val id1 = repository.insertEvent(DeviceEvent(type = "WIFI_CHANGED", title = "Wi-Fi Status Updated", description = "Disconnected from Wi-Fi", category = "CONNECTIVITY", timestamp = now - 8 * 60 * 1000))
                    val id2 = repository.insertEvent(DeviceEvent(type = "WIFI_CHANGED", title = "Wi-Fi Status Updated", description = "Connected to network 'Home_5G'", category = "CONNECTIVITY", timestamp = now - 7 * 60 * 1000))
                    val id3 = repository.insertEvent(DeviceEvent(type = "WIFI_CHANGED", title = "Wi-Fi Status Updated", description = "Disconnected from Wi-Fi", category = "CONNECTIVITY", timestamp = now - 5 * 60 * 1000))
                    val id4 = repository.insertEvent(DeviceEvent(type = "WIFI_CHANGED", title = "Wi-Fi Status Updated", description = "Connected to network 'Home_5G'", category = "CONNECTIVITY", timestamp = now - 4 * 60 * 1000))
                    val id5 = repository.insertEvent(DeviceEvent(type = "WIFI_CHANGED", title = "Wi-Fi Status Updated", description = "Disconnected from Wi-Fi", category = "CONNECTIVITY", timestamp = now - 2 * 60 * 1000))
                    val id6 = repository.insertEvent(DeviceEvent(type = "WIFI_CHANGED", title = "Wi-Fi Status Updated", description = "Connected to network 'Home_5G'", category = "CONNECTIVITY", timestamp = now - 1 * 60 * 1000))
                }
            }

            // Immediately run "What Just Happened?" analysis to generate the correlated explanation
            analyzeWhatJustHappened(onComplete)
        }
    }
}

class JustHappenedViewModelFactory(
    private val repository: JustHappenedRepository,
    private val context: Context
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(JustHappenedViewModel::class.java)) {
            return JustHappenedViewModel(repository, context) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
