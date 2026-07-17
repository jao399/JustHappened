package com.example.data

import com.example.database.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class JustHappenedRepository(
    private val deviceEventDao: DeviceEventDao,
    private val userSettingsDao: UserSettingsDao,
    private val excludedApplicationDao: ExcludedApplicationDao,
    private val generatedExplanationDao: GeneratedExplanationDao,
    private val correlatedEventGroupDao: CorrelatedEventGroupDao,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) {
    val allEventsFlow: Flow<List<DeviceEvent>> = deviceEventDao.getAllEventsFlow()

    fun getRecentEventsFlow(limit: Int): Flow<List<DeviceEvent>> = deviceEventDao.getRecentEventsFlow(limit)

    val allExplanationsFlow: Flow<List<GeneratedExplanation>> = generatedExplanationDao.getAllExplanationsFlow()
    val latestExplanationFlow: Flow<GeneratedExplanation?> = generatedExplanationDao.getLatestExplanationFlow()

    val allExcludedAppsFlow: Flow<List<ExcludedApplication>> = excludedApplicationDao.getAllExcludedAppsFlow()

    val userSettingsFlow: Flow<UserSettings> = userSettingsDao.getUserSettingsFlow()
        .map { settings ->
            if (settings == null) {
                val defaultSettings = UserSettings()
                scope.launch {
                    userSettingsDao.insertUserSettings(defaultSettings)
                }
                defaultSettings
            } else {
                settings
            }
        }
        .flowOn(Dispatchers.IO)

    suspend fun getSettingsDirectly(): UserSettings = withContext(Dispatchers.IO) {
        val s = userSettingsDao.getUserSettings()
        if (s == null) {
            val defaultSettings = UserSettings()
            userSettingsDao.insertUserSettings(defaultSettings)
            defaultSettings
        } else {
            s
        }
    }

    suspend fun updateSettings(settings: UserSettings) = withContext(Dispatchers.IO) {
        userSettingsDao.updateUserSettings(settings)
    }

    suspend fun insertEvent(event: DeviceEvent): Long = withContext(Dispatchers.IO) {
        deviceEventDao.insertEvent(event)
    }

    suspend fun deleteEventById(id: Int) = withContext(Dispatchers.IO) {
        deviceEventDao.deleteEventById(id)
    }

    suspend fun clearAllData() = withContext(Dispatchers.IO) {
        deviceEventDao.deleteAllEvents()
        generatedExplanationDao.deleteAllExplanations()
        correlatedEventGroupDao.deleteAllCorrelatedGroups()
    }

    suspend fun deleteOldData(days: Int): Int = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - (days * 24L * 60L * 60L * 1000L)
        deviceEventDao.deleteEventsOlderThan(cutoff)
    }

    suspend fun excludeApplication(packageName: String, appName: String) = withContext(Dispatchers.IO) {
        excludedApplicationDao.insertExcludedApp(
            ExcludedApplication(packageName, appName, System.currentTimeMillis())
        )
    }

    suspend fun includeApplication(packageName: String) = withContext(Dispatchers.IO) {
        excludedApplicationDao.deleteExcludedApp(packageName)
    }

    suspend fun getExcludedApplicationsDirectly(): List<ExcludedApplication> = withContext(Dispatchers.IO) {
        excludedApplicationDao.getAllExcludedApps()
    }

    suspend fun insertExplanation(explanation: GeneratedExplanation): Long = withContext(Dispatchers.IO) {
        generatedExplanationDao.insertExplanation(explanation)
    }

    suspend fun getEventsInTimeRange(startTime: Long, endTime: Long): List<DeviceEvent> = withContext(Dispatchers.IO) {
        deviceEventDao.getEventsInTimeRange(startTime, endTime)
    }

    suspend fun getEventsByIds(ids: List<Int>): List<DeviceEvent> = withContext(Dispatchers.IO) {
        deviceEventDao.getEventsByIds(ids)
    }
}
