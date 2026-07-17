package com.example.monitoring

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.JustHappenedApplication
import com.example.MainActivity
import com.example.database.DeviceEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MonitoringService : Service() {

    private val job = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.IO + job)
    
    private val repository by lazy { (application as JustHappenedApplication).repository }
    private var lastBatteryLevel = -1

    companion object {
        const val NOTIFICATION_ID = 8881
        const val CHANNEL_ID = "monitoring_channel"
        private const val TAG = "MonitoringService"
        
        var isRunning = false
            private set

        fun start(context: Context) {
            val intent = Intent(context, MonitoringService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, MonitoringService::class.java)
            context.stopService(intent)
        }
    }

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            intent?.action?.let { action ->
                serviceScope.launch {
                    handleSystemAction(action, intent)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        registerReceivers()
        
        // Run an initial database retention cleanup on startup
        serviceScope.launch {
            try {
                val settings = repository.getSettingsDirectly()
                val deleted = repository.deleteOldData(settings.eventRetentionDays)
                Log.d(TAG, "Cleanup old records: deleted $deleted events older than ${settings.eventRetentionDays} days.")
            } catch (e: Exception) {
                Log.e(TAG, "Error cleaning up old records", e)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        unregisterReceiver(systemReceiver)
        job.cancel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun registerReceivers() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_HEADSET_PLUG)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            // WiFi status broadcasts
            addAction("android.net.wifi.STATE_CHANGE")
            addAction("android.net.wifi.WIFI_STATE_CHANGED")
            // Bluetooth broadcasts
            addAction("android.bluetooth.adapter.action.STATE_CHANGED")
            addAction("android.bluetooth.device.action.ACL_CONNECTED")
            addAction("android.bluetooth.device.action.ACL_DISCONNECTED")
        }
        registerReceiver(systemReceiver, filter)
    }

    private suspend fun handleSystemAction(action: String, intent: Intent) {
        val timestamp = System.currentTimeMillis()
        val settings = repository.getSettingsDirectly()
        
        val event: DeviceEvent? = when (action) {
            Intent.ACTION_SCREEN_ON -> {
                if (settings.monitoringCategories.contains("SCREEN")) {
                    DeviceEvent(
                        type = "SCREEN_ON",
                        title = "Screen Turned On",
                        description = "The device screen was turned on.",
                        category = "SCREEN",
                        timestamp = timestamp
                    )
                } else null
            }
            Intent.ACTION_SCREEN_OFF -> {
                if (settings.monitoringCategories.contains("SCREEN")) {
                    DeviceEvent(
                        type = "SCREEN_OFF",
                        title = "Screen Turned Off",
                        description = "The device screen was turned off.",
                        category = "SCREEN",
                        timestamp = timestamp
                    )
                } else null
            }
            Intent.ACTION_USER_PRESENT -> {
                if (settings.monitoringCategories.contains("SCREEN")) {
                    DeviceEvent(
                        type = "DEVICE_UNLOCKED",
                        title = "Device Unlocked",
                        description = "The phone was unlocked by the user.",
                        category = "SCREEN",
                        timestamp = timestamp
                    )
                } else null
            }
            Intent.ACTION_POWER_CONNECTED -> {
                if (settings.monitoringCategories.contains("BATTERY")) {
                    DeviceEvent(
                        type = "CHARGER_CONNECTED",
                        title = "Charger Connected",
                        description = "External power charger was connected.",
                        category = "BATTERY",
                        timestamp = timestamp
                    )
                } else null
            }
            Intent.ACTION_POWER_DISCONNECTED -> {
                if (settings.monitoringCategories.contains("BATTERY")) {
                    DeviceEvent(
                        type = "CHARGER_DISCONNECTED",
                        title = "Charger Disconnected",
                        description = "External power charger was disconnected.",
                        category = "BATTERY",
                        timestamp = timestamp
                    )
                } else null
            }
            Intent.ACTION_BATTERY_CHANGED -> {
                if (settings.monitoringCategories.contains("BATTERY")) {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    val batteryPct = if (level != -1 && scale != -1) (level * 100f / scale).toInt() else -1
                    
                    if (batteryPct != -1 && batteryPct != lastBatteryLevel) {
                        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
                        val desc = if (lastBatteryLevel != -1 && batteryPct < lastBatteryLevel) {
                            "Battery percentage dropped to $batteryPct% (Charging: $isCharging)."
                        } else {
                            "Battery level is at $batteryPct% (Charging: $isCharging)."
                        }
                        
                        val isDrop = lastBatteryLevel != -1 && batteryPct < lastBatteryLevel
                        lastBatteryLevel = batteryPct
                        
                        DeviceEvent(
                            type = "BATTERY_CHANGED",
                            title = "Battery Updated",
                            description = desc,
                            category = "BATTERY",
                            timestamp = timestamp,
                            metadata = "level: $batteryPct|charging: $isCharging|drop: $isDrop"
                        )
                    } else null
                } else null
            }
            Intent.ACTION_HEADSET_PLUG -> {
                if (settings.monitoringCategories.contains("CONNECTIVITY")) {
                    val state = intent.getIntExtra("state", -1)
                    val name = intent.getStringExtra("name") ?: "wired headset"
                    val desc = if (state == 1) "Connected to $name." else "Headphones unplugged."
                    DeviceEvent(
                        type = "HEADSET_CHANGED",
                        title = if (state == 1) "Headset Connected" else "Headset Unplugged",
                        description = desc,
                        category = "CONNECTIVITY",
                        timestamp = timestamp
                    )
                } else null
            }
            Intent.ACTION_AIRPLANE_MODE_CHANGED -> {
                if (settings.monitoringCategories.contains("CONNECTIVITY")) {
                    val state = intent.getBooleanExtra("state", false)
                    val desc = if (state) "Airplane mode enabled." else "Airplane mode disabled."
                    DeviceEvent(
                        type = "AIRPLANE_MODE_CHANGED",
                        title = "Airplane Mode Changed",
                        description = desc,
                        category = "CONNECTIVITY",
                        timestamp = timestamp
                    )
                } else null
            }
            AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                if (settings.monitoringCategories.contains("SYSTEM")) {
                    val ringerMode = intent.getIntExtra(AudioManager.EXTRA_RINGER_MODE, -1)
                    val modeName = when (ringerMode) {
                        AudioManager.RINGER_MODE_SILENT -> "Silent"
                        AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
                        AudioManager.RINGER_MODE_NORMAL -> "Normal"
                        else -> "Unknown"
                    }
                    DeviceEvent(
                        type = "RINGER_MODE_CHANGED",
                        title = "Ringer Mode Changed",
                        description = "Ringer mode changed to $modeName.",
                        category = "SYSTEM",
                        timestamp = timestamp,
                        metadata = "mode: $modeName"
                    )
                } else null
            }
            "android.net.wifi.STATE_CHANGE" -> {
                if (settings.monitoringCategories.contains("CONNECTIVITY")) {
                    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                        val capabilities = cm.getNetworkCapabilities(cm.activeNetwork)
                        if (capabilities != null && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) "Connected to network" else "Disconnected from Wi-Fi"
                    } else "Wi-Fi state changed"
                    
                    DeviceEvent(
                        type = "WIFI_CHANGED",
                        title = "Wi-Fi Status Updated",
                        description = info,
                        category = "CONNECTIVITY",
                        timestamp = timestamp
                    )
                } else null
            }
            "android.bluetooth.adapter.action.STATE_CHANGED" -> {
                if (settings.monitoringCategories.contains("CONNECTIVITY")) {
                    val state = intent.getIntExtra("android.bluetooth.adapter.extra.STATE", -1)
                    val desc = when (state) {
                        10 -> "Bluetooth turned Off"
                        12 -> "Bluetooth turned On"
                        else -> "Bluetooth state changed"
                    }
                    DeviceEvent(
                        type = "BLUETOOTH_CHANGED",
                        title = "Bluetooth Updated",
                        description = desc,
                        category = "CONNECTIVITY",
                        timestamp = timestamp
                    )
                } else null
            }
            "android.bluetooth.device.action.ACL_CONNECTED" -> {
                if (settings.monitoringCategories.contains("CONNECTIVITY")) {
                    DeviceEvent(
                        type = "BLUETOOTH_CHANGED",
                        title = "Bluetooth Device Connected",
                        description = "Connected to a Bluetooth accessory.",
                        category = "CONNECTIVITY",
                        timestamp = timestamp
                    )
                } else null
            }
            "android.bluetooth.device.action.ACL_DISCONNECTED" -> {
                if (settings.monitoringCategories.contains("CONNECTIVITY")) {
                    DeviceEvent(
                        type = "BLUETOOTH_CHANGED",
                        title = "Bluetooth Device Disconnected",
                        description = "Disconnected from Bluetooth device.",
                        category = "CONNECTIVITY",
                        timestamp = timestamp
                    )
                } else null
            }
            else -> null
        }

        event?.let {
            repository.insertEvent(it)
            Log.d(TAG, "Recorded event: ${it.type} - ${it.description}")
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Device Monitoring Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows dynamic capture state for JustHappened"
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val notificationIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("LAUNCH_ACTION", "QUICK_CAPTURE")
        }
        
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            notificationIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("JustHappened is active")
            .setContentText("Something strange happened? Tap to investigate.")
            .setSmallIcon(android.R.drawable.ic_menu_search)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
}
