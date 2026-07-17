package com.example.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DeviceEventDao {
    @Query("SELECT * FROM device_events ORDER BY timestamp DESC")
    fun getAllEventsFlow(): Flow<List<DeviceEvent>>

    @Query("SELECT * FROM device_events ORDER BY timestamp DESC LIMIT :limit")
    fun getRecentEventsFlow(limit: Int): Flow<List<DeviceEvent>>

    @Query("SELECT * FROM device_events WHERE timestamp >= :startTime AND timestamp <= :endTime ORDER BY timestamp DESC")
    suspend fun getEventsInTimeRange(startTime: Long, endTime: Long): List<DeviceEvent>

    @Query("SELECT * FROM device_events WHERE id IN (:ids)")
    suspend fun getEventsByIds(ids: List<Int>): List<DeviceEvent>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: DeviceEvent): Long

    @Query("DELETE FROM device_events WHERE id = :id")
    suspend fun deleteEventById(id: Int)

    @Query("DELETE FROM device_events WHERE timestamp < :timestamp")
    suspend fun deleteEventsOlderThan(timestamp: Long): Int

    @Query("DELETE FROM device_events")
    suspend fun deleteAllEvents()
}

@Dao
interface UserSettingsDao {
    @Query("SELECT * FROM user_settings WHERE id = 1")
    suspend fun getUserSettings(): UserSettings?

    @Query("SELECT * FROM user_settings WHERE id = 1")
    fun getUserSettingsFlow(): Flow<UserSettings?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUserSettings(settings: UserSettings)

    @Update
    suspend fun updateUserSettings(settings: UserSettings)
}

@Dao
interface ExcludedApplicationDao {
    @Query("SELECT * FROM excluded_applications ORDER BY appName ASC")
    fun getAllExcludedAppsFlow(): Flow<List<ExcludedApplication>>

    @Query("SELECT * FROM excluded_applications ORDER BY appName ASC")
    suspend fun getAllExcludedApps(): List<ExcludedApplication>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExcludedApp(app: ExcludedApplication)

    @Query("DELETE FROM excluded_applications WHERE packageName = :packageName")
    suspend fun deleteExcludedApp(packageName: String)
}

@Dao
interface GeneratedExplanationDao {
    @Query("SELECT * FROM generated_explanations ORDER BY timestamp DESC")
    fun getAllExplanationsFlow(): Flow<List<GeneratedExplanation>>

    @Query("SELECT * FROM generated_explanations ORDER BY timestamp DESC LIMIT 1")
    fun getLatestExplanationFlow(): Flow<GeneratedExplanation?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExplanation(explanation: GeneratedExplanation): Long

    @Query("DELETE FROM generated_explanations")
    suspend fun deleteAllExplanations()
}

@Dao
interface CorrelatedEventGroupDao {
    @Query("SELECT * FROM correlated_event_groups ORDER BY timestamp DESC")
    fun getAllCorrelatedGroupsFlow(): Flow<List<CorrelatedEventGroup>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCorrelatedGroup(group: CorrelatedEventGroup): Long

    @Query("DELETE FROM correlated_event_groups")
    suspend fun deleteAllCorrelatedGroups()
}
