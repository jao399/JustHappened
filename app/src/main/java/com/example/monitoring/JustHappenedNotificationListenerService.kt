package com.example.monitoring

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.JustHappenedApplication
import com.example.database.DeviceEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class JustHappenedNotificationListenerService : NotificationListenerService() {

    private val job = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.IO + job)
    
    private val repository by lazy { (application as JustHappenedApplication).repository }

    companion object {
        private const val TAG = "NotificationListener"
    }

    override fun onDestroy() {
        super.onDestroy()
        job.cancel()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn == null) return
        
        val packageName = sbn.packageName
        if (packageName == this.packageName) return // Do not record ourselves
        
        serviceScope.launch {
            try {
                val settings = repository.getSettingsDirectly()
                if (!settings.monitoringCategories.contains("NOTIFICATION")) return@launch
                
                // Check if application is excluded
                val excludedApps = repository.getExcludedApplicationsDirectly()
                if (excludedApps.any { it.packageName == packageName }) {
                    Log.d(TAG, "Notification skipped: Package $packageName is in excluded applications list.")
                    return@launch
                }

                val pm = packageManager
                val appLabel = try {
                    val appInfo = pm.getApplicationInfo(packageName, 0)
                    pm.getApplicationLabel(appInfo).toString()
                } catch (e: Exception) {
                    packageName
                }

                val extras = sbn.notification.extras
                val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
                val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
                
                val finalTitle = if (settings.hideNotificationContent) {
                    "Notification received"
                } else {
                    if (title.isNotEmpty()) "Notification: $title" else "New Notification"
                }
                
                val finalDesc = if (settings.hideNotificationContent) {
                    "Content hidden due to privacy settings."
                } else {
                    text.ifEmpty { "Received an alert with no text content." }
                }

                val event = DeviceEvent(
                    type = "NOTIFICATION_RECEIVED",
                    title = finalTitle,
                    description = finalDesc,
                    category = "NOTIFICATION",
                    relatedAppPackage = packageName,
                    relatedAppName = appLabel,
                    timestamp = System.currentTimeMillis(),
                    metadata = "packageName: $packageName|id: ${sbn.id}"
                )

                repository.insertEvent(event)
                Log.d(TAG, "Notification Logged: App $appLabel ($packageName)")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to log notification posted", e)
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        if (sbn == null) return
        
        val packageName = sbn.packageName
        if (packageName == this.packageName) return
        
        serviceScope.launch {
            try {
                val settings = repository.getSettingsDirectly()
                if (!settings.monitoringCategories.contains("NOTIFICATION")) return@launch
                
                val excludedApps = repository.getExcludedApplicationsDirectly()
                if (excludedApps.any { it.packageName == packageName }) return@launch

                val pm = packageManager
                val appLabel = try {
                    val appInfo = pm.getApplicationInfo(packageName, 0)
                    pm.getApplicationLabel(appInfo).toString()
                } catch (e: Exception) {
                    packageName
                }

                val event = DeviceEvent(
                    type = "NOTIFICATION_REMOVED",
                    title = "Notification Cleared",
                    description = "A notification from $appLabel was removed or dismissed.",
                    category = "NOTIFICATION",
                    relatedAppPackage = packageName,
                    relatedAppName = appLabel,
                    timestamp = System.currentTimeMillis(),
                    metadata = "packageName: $packageName|id: ${sbn.id}"
                )

                repository.insertEvent(event)
                Log.d(TAG, "Notification Removal Logged: App $appLabel ($packageName)")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to log notification removed", e)
            }
        }
    }
}
