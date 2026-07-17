package com.example.domain

import com.example.database.DeviceEvent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

data class ExplanationResult(
    val mainExplanation: String,
    val confidence: Float,
    val relatedEventIds: List<Int>,
    val alternativeExplanations: List<String>,
    val technicalDetails: String
)

interface CorrelationRule {
    val id: String
    val name: String
    fun analyze(events: List<DeviceEvent>): ExplanationResult?
}

class CorrelationEngine {

    private val rules: List<CorrelationRule> = listOf(
        UnstableChargerRule(),
        ScreenWokenByNotificationRule(),
        BluetoothHeadsetDisconnectRule(),
        QuickNotificationDismissalRule(),
        NotificationPromptedUnlockRule(),
        UnstableWifiRule(),
        AppBatteryDrainRule(),
        SilentVibrationRule()
    )

    fun analyzePastEvents(events: List<DeviceEvent>): ExplanationResult {
        if (events.isEmpty()) {
            return ExplanationResult(
                mainExplanation = "No unusual phone activity was recorded in the last 10 minutes. Your device was calm and quiet.",
                confidence = 1.0f,
                relatedEventIds = emptyList(),
                alternativeExplanations = listOf(
                    "You didn't receive notifications or adjust any device controls during this time.",
                    "The monitoring service was recently started or did not capture any state transitions."
                ),
                technicalDetails = "No event logs present within the requested 10-minute timestamp window."
            )
        }

        // Try to find the first rule that matches from the events
        for (rule in rules) {
            val result = rule.analyze(events)
            if (result != null) {
                return result
            }
        }

        // Fallback: Explain the single most recent event
        val mostRecent = events.first()
        val sdf = SimpleDateFormat("h:mm a", Locale.getDefault())
        val timeStr = sdf.format(Date(mostRecent.timestamp))
        
        val desc = when (mostRecent.type) {
            "SCREEN_ON" -> "Your screen turned on at $timeStr. This could be due to a button press, lift-to-wake gesture, or a background process waking the screen."
            "SCREEN_OFF" -> "Your screen turned off at $timeStr, likely due to your display timeout setting or manually pressing the power button."
            "DEVICE_UNLOCKED" -> "Your device was unlocked at $timeStr."
            "DEVICE_LOCKED" -> "Your device was locked at $timeStr."
            "CHARGER_CONNECTED" -> "Your charger was connected at $timeStr and is now charging."
            "CHARGER_DISCONNECTED" -> "Your charger was disconnected at $timeStr, stopping the power input."
            "NOTIFICATION_RECEIVED" -> {
                val app = mostRecent.relatedAppName ?: "An application"
                "You received a notification from $app at $timeStr. This likely caused your phone's notification chime or vibration."
            }
            "NOTIFICATION_REMOVED" -> {
                val app = mostRecent.relatedAppName ?: "An application"
                "A notification from $app was removed or cleared at $timeStr."
            }
            "BATTERY_CHANGED" -> "Your battery status updated. Metadata details: ${mostRecent.metadata}."
            "WIFI_CHANGED" -> "Your Wi-Fi connection status changed to: ${mostRecent.description}."
            "BLUETOOTH_CHANGED" -> "Bluetooth status changed: ${mostRecent.description}."
            "HEADSET_CHANGED" -> "Headphones connection status altered: ${mostRecent.description}."
            "AIRPLANE_MODE_CHANGED" -> "Airplane mode was changed: ${mostRecent.description}."
            "RINGER_MODE_CHANGED" -> "Ringer volume or mode was adjusted: ${mostRecent.description}."
            "APP_USAGE" -> "The application ${mostRecent.relatedAppName} became active in the foreground."
            else -> "The system recorded an event: ${mostRecent.title} - ${mostRecent.description}."
        }

        return ExplanationResult(
            mainExplanation = desc,
            confidence = 0.50f,
            relatedEventIds = listOf(mostRecent.id),
            alternativeExplanations = listOf(
                "A system component or app update may have triggered this behavior in the background.",
                "You might have interacted with the device hardware directly."
            ),
            technicalDetails = "No correlation rules were satisfied. Fallback logic triggered on the most recent event of type '${mostRecent.type}'."
        )
    }
}

/**
 * Rule 1: Charger disconnected and reconnected within 5 seconds.
 */
class UnstableChargerRule : CorrelationRule {
    override val id = "unstable_charger"
    override val name = "Unstable Charger Connection"

    override fun analyze(events: List<DeviceEvent>): ExplanationResult? {
        val chargerEvents = events.filter { it.type == "CHARGER_CONNECTED" || it.type == "CHARGER_DISCONNECTED" }
        if (chargerEvents.size >= 2) {
            for (i in 0 until chargerEvents.size - 1) {
                val first = chargerEvents[i]
                val second = chargerEvents[i + 1]
                if (first.type != second.type && abs(first.timestamp - second.timestamp) < 5000) {
                    val sdf = SimpleDateFormat("h:mm a", Locale.getDefault())
                    val timeStr = sdf.format(Date(second.timestamp))
                    return ExplanationResult(
                        mainExplanation = "Your charger repeatedly disconnected and reconnected around $timeStr. This strongly suggests an unstable charging cable, dirty charging port, or loose power adapter.",
                        confidence = 0.95f,
                        relatedEventIds = listOf(first.id, second.id),
                        alternativeExplanations = listOf(
                            "You may have unplugged and plugged the charger back in manually.",
                            "The power outlet or extension cord might be losing and regaining power."
                        ),
                        technicalDetails = "Detected alternating charger events: '${first.type}' and '${second.type}' separated by ${abs(first.timestamp - second.timestamp)}ms (less than 5s threshold)."
                    )
                }
            }
        }
        return null
    }
}

/**
 * Rule 2: Screen turned on immediately after a notification.
 */
class ScreenWokenByNotificationRule : CorrelationRule {
    override val id = "screen_woken_by_notification"
    override val name = "Screen Woken by Notification"

    override fun analyze(events: List<DeviceEvent>): ExplanationResult? {
        val sorted = events.sortedBy { it.timestamp } // Ascending to trace sequence
        for (i in 0 until sorted.size - 1) {
            val event1 = sorted[i]
            val event2 = sorted[i + 1]
            if (event1.type == "NOTIFICATION_RECEIVED" && event2.type == "SCREEN_ON") {
                val delay = event2.timestamp - event1.timestamp
                if (delay in 0..4000) {
                    val app = event1.relatedAppName ?: "An application"
                    val sdf = SimpleDateFormat("h:mm a", Locale.getDefault())
                    val timeStr = sdf.format(Date(event1.timestamp))
                    return ExplanationResult(
                        mainExplanation = "Your screen turned on at $timeStr because a notification from $app was received. The notification woke the display.",
                        confidence = 0.90f,
                        relatedEventIds = listOf(event1.id, event2.id),
                        alternativeExplanations = listOf(
                            "You may have picked up or double-tapped the phone to wake it at the exact moment the notification arrived.",
                            "Another background app may have woken the screen independently."
                        ),
                        technicalDetails = "Event SEQUENCE: NOTIFICATION_RECEIVED (${event1.relatedAppPackage}) -> SCREEN_ON with a latency of ${delay}ms (less than 4s threshold)."
                    )
                }
            }
        }
        return null
    }
}

/**
 * Rule 3: Bluetooth disconnected followed by headphones stopping.
 */
class BluetoothHeadsetDisconnectRule : CorrelationRule {
    override val id = "bluetooth_headset_disconnect"
    override val name = "Bluetooth Headphones Disconnection"

    override fun analyze(events: List<DeviceEvent>): ExplanationResult? {
        val sorted = events.sortedBy { it.timestamp }
        for (i in 0 until sorted.size - 1) {
            val event1 = sorted[i]
            val event2 = sorted[i + 1]
            if (event1.type == "BLUETOOTH_CHANGED" && event2.type == "HEADSET_CHANGED") {
                val delay = event2.timestamp - event1.timestamp
                if (delay in 0..5000 && event1.description.contains("Disconnected", ignoreCase = true)) {
                    val sdf = SimpleDateFormat("h:mm a", Locale.getDefault())
                    val timeStr = sdf.format(Date(event1.timestamp))
                    return ExplanationResult(
                        mainExplanation = "Your headphones disconnected at $timeStr because Bluetooth was turned off or the connected device went out of range.",
                        confidence = 0.95f,
                        relatedEventIds = listOf(event1.id, event2.id),
                        alternativeExplanations = listOf(
                            "The headphone battery may have completely drained, forcing a Bluetooth disconnection.",
                            "You may have manually turned off the headphones directly, which triggered the Bluetooth link loss."
                        ),
                        technicalDetails = "Event SEQUENCE: BLUETOOTH_CHANGED (Disconnected) -> HEADSET_CHANGED (Disconnected) within ${delay}ms."
                    )
                }
            }
        }
        return null
    }
}

/**
 * Rule 4: Notification received and removed within 10 seconds.
 */
class QuickNotificationDismissalRule : CorrelationRule {
    override val id = "quick_notification_dismissal"
    override val name = "Quick Notification Removal"

    override fun analyze(events: List<DeviceEvent>): ExplanationResult? {
        val received = events.filter { it.type == "NOTIFICATION_RECEIVED" }
        val removed = events.filter { it.type == "NOTIFICATION_REMOVED" }
        for (rec in received) {
            val matchingRem = removed.find { 
                it.relatedAppPackage == rec.relatedAppPackage && 
                it.timestamp >= rec.timestamp && 
                (it.timestamp - rec.timestamp) < 10000 
            }
            if (matchingRem != null) {
                val app = rec.relatedAppName ?: "an app"
                val sdf = SimpleDateFormat("h:mm a", Locale.getDefault())
                val timeStr = sdf.format(Date(rec.timestamp))
                val durationSec = (matchingRem.timestamp - rec.timestamp) / 1000
                return ExplanationResult(
                    mainExplanation = "A notification from $app arrived at $timeStr and was removed $durationSec seconds later. This suggests it was either quickly swiped away by you, or automatically retracted by the app (e.g. an unsent message or a silent update).",
                    confidence = 0.85f,
                    relatedEventIds = listOf(rec.id, matchingRem.id),
                    alternativeExplanations = listOf(
                        "You might have been actively using the app and the notification cleared itself automatically once opened.",
                        "A notification cleaner or manager utility dismissed the alert automatically."
                    ),
                    technicalDetails = "NOTIFICATION_RECEIVED matched NOTIFICATION_REMOVED for package '${rec.relatedAppPackage}' within ${matchingRem.timestamp - rec.timestamp}ms (threshold 10s)."
                )
            }
        }
        return null
    }
}

/**
 * Rule 5: Device unlocked shortly after a notification.
 */
class NotificationPromptedUnlockRule : CorrelationRule {
    override val id = "notification_prompted_unlock"
    override val name = "Notification Prompted Unlock"

    override fun analyze(events: List<DeviceEvent>): ExplanationResult? {
        val sorted = events.sortedBy { it.timestamp }
        for (i in 0 until sorted.size - 1) {
            val event1 = sorted[i]
            val event2 = sorted[i + 1]
            if (event1.type == "NOTIFICATION_RECEIVED" && event2.type == "DEVICE_UNLOCKED") {
                val delay = event2.timestamp - event1.timestamp
                if (delay in 0..15000) {
                    val app = event1.relatedAppName ?: "An application"
                    val sdf = SimpleDateFormat("h:mm a", Locale.getDefault())
                    val timeStr = sdf.format(Date(event1.timestamp))
                    return ExplanationResult(
                        mainExplanation = "You unlocked your phone at $timeStr shortly after a notification from $app was received. This alert likely prompted you to unlock your device.",
                        confidence = 0.80f,
                        relatedEventIds = listOf(event1.id, event2.id),
                        alternativeExplanations = listOf(
                            "You already intended to unlock the device, and the arrival of the notification was coincidental.",
                            "Smart Lock (such as trusted face or on-body detection) might have unlocked the phone."
                        ),
                        technicalDetails = "NOTIFICATION_RECEIVED followed by DEVICE_UNLOCKED with a duration of ${delay}ms (less than 15s threshold)."
                    )
                }
            }
        }
        return null
    }
}

/**
 * Rule 6: Repeated Wi-Fi disconnections (unstable Wi-Fi).
 */
class UnstableWifiRule : CorrelationRule {
    override val id = "unstable_wifi"
    override val name = "Unstable Wi-Fi Connection"

    override fun analyze(events: List<DeviceEvent>): ExplanationResult? {
        val wifiEvents = events.filter { it.type == "WIFI_CHANGED" }
        if (wifiEvents.size >= 4) {
            // Check if there are multiple transitions (e.g., connected -> disconnected -> connected)
            val disconnections = wifiEvents.filter { it.description.contains("Disconnected", ignoreCase = true) }
            val connections = wifiEvents.filter { it.description.contains("Connected", ignoreCase = true) }
            if (disconnections.size >= 2 && connections.size >= 2) {
                val first = wifiEvents.last() // oldest in list (since sorted descending)
                val last = wifiEvents.first()  // newest in list
                val durationMin = (last.timestamp - first.timestamp) / 60000.0
                if (durationMin <= 10.0) {
                    val sdf = SimpleDateFormat("h:mm a", Locale.getDefault())
                    val timeStr = sdf.format(Date(last.timestamp))
                    return ExplanationResult(
                        mainExplanation = "Your Wi-Fi connected and disconnected repeatedly around $timeStr. This indicates that your Wi-Fi signal is weak, or the router is experiencing stability issues.",
                        confidence = 0.90f,
                        relatedEventIds = wifiEvents.map { it.id },
                        alternativeExplanations = listOf(
                            "Your device was moving in and out of the router's range.",
                            "The router was rebooting or switching frequency bands (2.4GHz vs 5GHz) frequently."
                        ),
                        technicalDetails = "Detected ${wifiEvents.size} Wi-Fi transitions over ${"%.1f".format(durationMin)} minutes, indicating connectivity oscillation."
                    )
                }
            }
        }
        return null
    }
}

/**
 * Rule 7: Battery drop during heavy application usage.
 */
class AppBatteryDrainRule : CorrelationRule {
    override val id = "app_battery_drain"
    override val name = "App Battery Drain"

    override fun analyze(events: List<DeviceEvent>): ExplanationResult? {
        val batteryDrop = events.find { it.type == "BATTERY_CHANGED" && it.description.contains("Dropped", ignoreCase = true) }
        val appUsage = events.find { it.type == "APP_USAGE" }
        if (batteryDrop != null && appUsage != null) {
            val delay = abs(batteryDrop.timestamp - appUsage.timestamp)
            if (delay < 300000) { // Within 5 minutes
                val app = appUsage.relatedAppName ?: "an active application"
                val sdf = SimpleDateFormat("h:mm a", Locale.getDefault())
                val timeStr = sdf.format(Date(batteryDrop.timestamp))
                return ExplanationResult(
                    mainExplanation = "Your battery percentage dropped at $timeStr during a period of high background or foreground usage of $app. This app may be consuming significant power.",
                    confidence = 0.75f,
                    relatedEventIds = listOf(batteryDrop.id, appUsage.id),
                    alternativeExplanations = listOf(
                        "High screen brightness, system updates, or location tracking may have contributed to the battery drop.",
                        "The battery level recalibrated itself after a heavy load period."
                    ),
                    technicalDetails = "BATTERY_CHANGED (Dropped) and APP_USAGE ($app) occurred within ${delay / 1000} seconds of each other."
                )
            }
        }
        return null
    }
}

/**
 * Rule 8: Notification received during Vibrate/Silent mode, causing silent vibration.
 */
class SilentVibrationRule : CorrelationRule {
    override val id = "silent_vibration"
    override val name = "Vibration from Silent Alert"

    override fun analyze(events: List<DeviceEvent>): ExplanationResult? {
        val ringerEvents = events.filter { it.type == "RINGER_MODE_CHANGED" }
        val notifications = events.filter { it.type == "NOTIFICATION_RECEIVED" }
        if (notifications.isNotEmpty()) {
            val recentNotification = notifications.first()
            val vibrateRinger = ringerEvents.find { it.description.contains("Vibrate", ignoreCase = true) || it.description.contains("Silent", ignoreCase = true) }
            val currentRinger = vibrateRinger ?: if (recentNotification.metadata.contains("ringer: vibrate", ignoreCase = true)) recentNotification else null
            
            if (currentRinger != null) {
                val app = recentNotification.relatedAppName ?: "An application"
                val sdf = SimpleDateFormat("h:mm a", Locale.getDefault())
                val timeStr = sdf.format(Date(recentNotification.timestamp))
                val isSilent = currentRinger.description.contains("Silent", ignoreCase = true)
                val modeWord = if (isSilent) "Silent" else "Vibrate"
                val resultWord = if (isSilent) "did not play sound or vibrate" else "vibrated silently without playing a chime"
                
                return ExplanationResult(
                    mainExplanation = "A notification from $app was received at $timeStr while your phone was in $modeWord mode. This explains why your device $resultWord.",
                    confidence = 0.85f,
                    relatedEventIds = listOf(recentNotification.id, currentRinger.id).distinct(),
                    alternativeExplanations = listOf(
                        "You may have configured custom app-specific notification profiles in Android settings that override global ringer modes.",
                        "A do-not-disturb schedule was active."
                    ),
                    technicalDetails = "NOTIFICATION_RECEIVED matched in-situ ringer state of '$modeWord' mode via event or metadata logs."
                )
            }
        }
        return null
    }
}
