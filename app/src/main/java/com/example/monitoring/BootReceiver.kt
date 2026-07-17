package com.example.monitoring

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.JustHappenedApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val repository = (context.applicationContext as JustHappenedApplication).repository
            CoroutineScope(Dispatchers.IO).launch {
                val settings = repository.getSettingsDirectly()
                if (settings.persistentNotificationEnabled) {
                    MonitoringService.start(context)
                }
            }
        }
    }
}
