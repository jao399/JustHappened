package com.example.utilities

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import android.util.Log
import com.example.JustHappenedApplication
import com.example.database.DeviceEvent

object UsageStatsHelper {

    private const val TAG = "UsageStatsHelper"

    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    suspend fun recordRecentAppUsage(context: Context) {
        if (!hasUsageStatsPermission(context)) {
            Log.d(TAG, "Skipping recent app usage recording: permission denied.")
            return
        }

        try {
            val repository = (context.applicationContext as JustHappenedApplication).repository
            val settings = repository.getSettingsDirectly()
            
            // App usage events fall under SYSTEM or custom categories
            if (!settings.monitoringCategories.contains("SYSTEM")) return

            val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val endTime = System.currentTimeMillis()
            val startTime = endTime - 10 * 60 * 1000 // Last 10 minutes

            val stats = usageStatsManager.queryUsageStats(UsageStatsManager.INTERVAL_BEST, startTime, endTime)
            if (stats.isNullOrEmpty()) {
                Log.d(TAG, "No usage stats retrieved in the last 10 minutes.")
                return
            }

            val pm = context.packageManager
            val excludedApps = repository.getExcludedApplicationsDirectly()

            val activeApps = stats.filter {
                it.lastTimeUsed in (startTime + 1)..endTime && it.packageName != context.packageName
            }.sortedByDescending { it.lastTimeUsed }

            Log.d(TAG, "Querying usage stats: found ${activeApps.size} active apps in range.")

            for (app in activeApps) {
                if (excludedApps.any { it.packageName == app.packageName }) continue

                val appLabel = try {
                    val appInfo = pm.getApplicationInfo(app.packageName, 0)
                    pm.getApplicationLabel(appInfo).toString()
                } catch (e: Exception) {
                    app.packageName
                }

                val event = DeviceEvent(
                    type = "APP_USAGE",
                    title = "App Active",
                    description = "$appLabel was active in the foreground.",
                    category = "SYSTEM",
                    relatedAppPackage = app.packageName,
                    relatedAppName = appLabel,
                    timestamp = app.lastTimeUsed,
                    metadata = "packageName: ${app.packageName}|totalForegroundTimeMs: ${app.totalTimeInForeground}"
                )
                repository.insertEvent(event)
                Log.d(TAG, "Recorded recent app usage event: $appLabel")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to capture usage stats", e)
        }
    }
}
