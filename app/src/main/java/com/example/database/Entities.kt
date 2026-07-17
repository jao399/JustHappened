package com.example.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "device_events")
data class DeviceEvent(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val type: String,               // SCREEN_ON, SCREEN_OFF, NOTIFICATION_RECEIVED, etc.
    val title: String,
    val description: String,
    val timestamp: Long,
    val category: String,           // NOTIFICATION, SCREEN, BATTERY, CONNECTIVITY, SYSTEM
    val relatedAppPackage: String? = null,
    val relatedAppName: String? = null,
    val metadata: String = ""       // Extra diagnostic metadata e.g. "85%", "SSID: MyHome"
)

@Entity(tableName = "generated_explanations")
data class GeneratedExplanation(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val timestamp: Long,
    val mainExplanation: String,
    val confidenceScore: Float,     // 0.0 to 1.0 (expressed as a percentage in UI, e.g., 90%)
    val relatedEventIds: String,    // Comma-separated list of event IDs, e.g. "1,2,3"
    val alternativeExplanations: String, // Pipe-separated list of alternative explanations, e.g. "Alt 1|Alt 2"
    val technicalDetails: String
)

@Entity(tableName = "correlated_event_groups")
data class CorrelatedEventGroup(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val timestamp: Long,
    val eventIds: String,           // Comma-separated list of event IDs, e.g. "1,2"
    val explanation: String
)

@Entity(tableName = "excluded_applications")
data class ExcludedApplication(
    @PrimaryKey val packageName: String,
    val appName: String,
    val timestamp: Long
)

@Entity(tableName = "user_settings")
data class UserSettings(
    @PrimaryKey val id: Int = 1,    // Single record (row ID = 1)
    val onboardingCompleted: Boolean = false,
    val persistentNotificationEnabled: Boolean = true,
    val eventRetentionDays: Int = 7, // 1, 7, 14, 30 days
    val hideNotificationContent: Boolean = false,
    val monitoringCategories: String = "NOTIFICATION,SCREEN,BATTERY,CONNECTIVITY,SYSTEM", // Comma-separated list of active categories
    val theme: String = "SYSTEM"    // SYSTEM, LIGHT, DARK
)
