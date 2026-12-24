package com.alara.app.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.alara.app.MainActivity
import com.alara.app.R
import com.alara.app.data.SessionCostStore
import com.alara.app.navigation.ServiceLogStore
import com.alara.core.model.VehicleSnapshot
import com.alara.core.model.VehicleState
import com.alara.core.model.refuelEvents
import kotlin.math.roundToInt

data class SmartAlertSettings(
    val unlockedEnabled: Boolean = false,
    val unlockedDelayMinutes: Int = 10,
    val energyEnabled: Boolean = false,
    val lowEnergyThresholdPercent: Int = 15,
)

/**
 * Evaluates cached vehicle snapshots during background sync and posts local notifications
 * for unlocked cars (after a configurable delay), finished charging sessions, and low
 * battery/fuel (< 15%). Zero extra API calls.
 */
object SmartAlertManager {
    private const val PREFS_SETTINGS = "smart_alerts_settings"
    private const val PREFS_STATE = "smart_alerts_state"
    private const val CHANNEL_ID = "alara_smart_alerts"

    fun loadSettings(context: Context): SmartAlertSettings {
        val prefs = context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
        return SmartAlertSettings(
            unlockedEnabled = prefs.getBoolean("unlocked_enabled", false),
            unlockedDelayMinutes = prefs.getInt("unlocked_delay_min", 10),
            energyEnabled = prefs.getBoolean("energy_enabled", false),
            lowEnergyThresholdPercent = prefs.getInt("low_energy_pct", 15),
        )
    }

    fun saveSettings(context: Context, settings: SmartAlertSettings) {
        context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE).edit()
            .putBoolean("unlocked_enabled", settings.unlockedEnabled)
            .putInt("unlocked_delay_min", settings.unlockedDelayMinutes)
            .putBoolean("energy_enabled", settings.energyEnabled)
            .putInt("low_energy_pct", settings.lowEnergyThresholdPercent)
            .apply()
        com.alara.app.AlaraApplication.scheduleBackgroundSync(context)
    }

    fun evaluate(
        context: Context,
        vehicle: VehicleState,
        label: String,
        history: List<VehicleSnapshot> = emptyList(),
    ) {
        val settings = loadSettings(context)
        if (!settings.unlockedEnabled && !settings.energyEnabled) return
        if (!hasNotificationPermission(context)) return

        ensureChannel(context)
        val statePrefs = context.getSharedPreferences(PREFS_STATE, Context.MODE_PRIVATE)
        val editor = statePrefs.edit()
        val now = System.currentTimeMillis()
        val vin = vehicle.vin

        // 1. Unlocked car alert (with configurable delay after parking; suppressed if driving)
        if (settings.unlockedEnabled) {
            val isUnlocked = vehicle.status?.overall?.get("locked")?.equals("NO", ignoreCase = true) == true
            val isInMotion = vehicle.parkingPosition?.state?.equals("IN_MOTION", ignoreCase = true) == true
            val isConfirmedParked = vehicle.parkingPosition != null && !isInMotion && vehicle.parkingPosition?.latitude != null
            val currentOdo = vehicle.odometer?.mileageInKm
            val firstKey = "unlocked_since_$vin"
            val odoKey = "unlocked_odo_$vin"
            val notifiedKey = "unlocked_notified_$vin"

            val startOdo = statePrefs.getLong(odoKey, -1L)
            val hasMoved = currentOdo != null && startOdo >= 0L && currentOdo > startOdo

            if (isUnlocked && isConfirmedParked && !hasMoved) {
                val firstSeen = statePrefs.getLong(firstKey, 0L).let { if (it == 0L) now else it }
                if (statePrefs.getLong(firstKey, 0L) == 0L) {
                    editor.putLong(firstKey, firstSeen)
                    if (currentOdo != null) editor.putLong(odoKey, currentOdo)
                }
                val elapsedMs = now - firstSeen
                val delayMs = settings.unlockedDelayMinutes * 60_000L
                val alreadyNotified = statePrefs.getBoolean(notifiedKey, false)
                if (elapsedMs >= delayMs && !alreadyNotified) {
                    postNotification(
                        context = context,
                        id = (vin.hashCode() and 0x0FFF) + 1000,
                        title = "$label is unlocked",
                        body = "Left unlocked for at least ${settings.unlockedDelayMinutes} min.",
                    )
                    editor.putBoolean(notifiedKey, true)
                }
            } else {
                editor.remove(firstKey)
                editor.remove(odoKey)
                editor.putBoolean(notifiedKey, false)
            }
        }

        // 2. Charging finished & low battery/fuel (< 15%) alerts
        if (settings.energyEnabled) {
            val chargingState = vehicle.charging?.state?.uppercase()
            val lastChargingKey = "last_charging_$vin"
            val prevCharging = statePrefs.getString(lastChargingKey, null)
            val wasCharging = prevCharging == "CHARGING"
            val isFinished = chargingState in setOf("READY_FOR_CHARGING", "CONSERVATION", "CHARGE_PURPOSE_REACHED_CONSERVATION", "NOT_CHARGING")
            val soc = vehicle.charging?.batterySocInPercent
            val target = vehicle.charging?.targetSocInPercent
            if (wasCharging && isFinished && (target == null || (soc != null && soc >= target - 1))) {
                val socText = soc?.let { " ($it%)" } ?: ""
                postNotification(
                    context = context,
                    id = (vin.hashCode() and 0x0FFF) + 2000,
                    title = "$label finished charging",
                    body = "Battery is ready$socText.",
                )
            }
            if (chargingState != null) editor.putString(lastChargingKey, chargingState)

            // Unreviewed recent charging / refuel session reminder (only after charging has finished)
            val isCurrentlyCharging = chargingState == "CHARGING"
            val latestSession = history.refuelEvents(maxEvents = 3).firstOrNull()
            if (latestSession != null && !(latestSession.isElectric && isCurrentlyCharging) && (now - latestSession.ts) <= 24L * 60 * 60 * 1000) {
                val reviewed = SessionCostStore.loadForVin(context, vin).containsKey(latestSession.sessionKey)
                val notifiedKey = "session_review_notified_$vin"
                val alreadyNotifiedKey = statePrefs.getString(notifiedKey, null)
                if (!reviewed && alreadyNotifiedKey != latestSession.sessionKey) {
                    val kind = if (latestSession.isElectric) "Charging" else "Refuel"
                    postNotification(
                        context = context,
                        id = (vin.hashCode() and 0x0FFF) + 4000,
                        title = "$label · $kind detected (+${latestSession.deltaPercent.roundToInt()}%)",
                        body = "${latestSession.fromPercent.roundToInt()}% → ${latestSession.toPercent.roundToInt()}% — tap to review cost & currency in Metrics.",
                    )
                    editor.putString(notifiedKey, latestSession.sessionKey)
                }
            }

            // Low energy (< 15%)
            val engine = vehicle.fuelStatus?.primaryEngine ?: vehicle.fuelStatus?.secondaryEngine
            val isElectric = engine?.engineType == "ELECTRIC" || vehicle.charging?.batterySocInPercent != null
            val pct = if (isElectric) {
                engine?.stateOfChargeInPercent ?: vehicle.charging?.batterySocInPercent?.toDouble()
            } else {
                engine?.fuelLevelInPercent
            }
            val lowKey = "low_notified_$vin"
            val threshold = settings.lowEnergyThresholdPercent.toDouble()
            if (pct != null && pct < threshold) {
                if (!statePrefs.getBoolean(lowKey, false)) {
                    val kind = if (isElectric) "Battery" else "Fuel"
                    postNotification(
                        context = context,
                        id = (vin.hashCode() and 0x0FFF) + 3000,
                        title = "$label: low ${kind.lowercase()}",
                        body = "$kind is at ${pct.roundToInt()}% (below ${settings.lowEnergyThresholdPercent}%).",
                    )
                    editor.putBoolean(lowKey, true)
                }
            } else if (pct != null && pct >= threshold + 5.0) {
                editor.putBoolean(lowKey, false)
            }
        }

        editor.apply()
    }

    /**
     * Evaluates service logbook reminders for one vehicle and posts a local notification
     * when an entry's due date is within 14 days or its due mileage is within 500 km.
     * Debounced per entry via PREFS_STATE — notifies once, clears when no longer due.
     */
    suspend fun evaluateServiceReminders(
        context: Context,
        vin: String,
        vehicleLabel: String,
        currentMileageKm: Long?,
    ) {
        if (!hasNotificationPermission(context)) return
        val entries = ServiceLogStore.loadAll(context).filter { it.vin == vin }
        val reminders = entries.filter { it.dueDateEpochMs != null || it.dueMileageKm != null }
        if (reminders.isEmpty()) return

        ensureChannel(context)
        val statePrefs = context.getSharedPreferences(PREFS_STATE, Context.MODE_PRIVATE)
        val editor = statePrefs.edit()
        val now = System.currentTimeMillis()
        val soonMs = 14L * 86_400_000L

        reminders.forEach { entry ->
            val key = "service_rem_${entry.id}"
            val daysLeft = entry.dueDateEpochMs?.let { (it - now) / 86_400_000L }
            val kmLeft = if (entry.dueMileageKm != null && currentMileageKm != null) {
                entry.dueMileageKm - currentMileageKm
            } else {
                null
            }

            val dateDueSoon = entry.dueDateEpochMs != null &&
                (entry.dueDateEpochMs - now) <= soonMs
            val mileageDueSoon = kmLeft != null && kmLeft <= 500L
            val isDue = dateDueSoon || mileageDueSoon

            if (isDue) {
                if (!statePrefs.getBoolean(key, false)) {
                    val message = buildString {
                        append(entry.title)
                        append(" — ")
                        val parts = buildList {
                            daysLeft?.let { d ->
                                add(
                                    when {
                                        d < 0L -> "overdue by ${-d} days"
                                        d == 0L -> "due today"
                                        else -> "due in $d days"
                                    },
                                )
                            }
                            kmLeft?.let { k ->
                                add(
                                    when {
                                        k < 0L -> "overdue by ${-k} km"
                                        else -> "$k km left"
                                    },
                                )
                            }
                        }
                        append(parts.joinToString(" · "))
                    }
                    postNotification(
                        context = context,
                        id = (entry.id.hashCode() and 0x0FFF) + 7000,
                        title = "$vehicleLabel · Service due",
                        body = message,
                    )
                    editor.putBoolean(key, true)
                }
            } else {
                editor.remove(key)
            }
        }
        editor.apply()
    }

    /**
     * Posts a notification after the sync worker stopped charging at the virtual charge
     * limit target. Same channel and permission gate as the other smart alerts.
     */
    fun notifyVirtualChargeLimitReached(
        context: Context,
        vehicleLabel: String,
        socPercent: Int,
        targetPercent: Int,
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)
        postNotification(
            context = context,
            id = (vehicleLabel.hashCode() and 0x0FFF) + 5000,
            title = "$vehicleLabel: charge limit reached",
            body = "Battery at $socPercent% (target $targetPercent%) — Alara sent Stop charge.",
        )
    }

    /**
     * Posts a notification after a smart climate schedule fired and the car accepted the
     * command. Same channel and permission gate as the other smart alerts.
     */
    fun notifySmartClimateTriggered(
        context: Context,
        vehicleLabel: String,
        scheduleName: String,
        actionLabel: String,
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)
        postNotification(
            context = context,
            id = (vehicleLabel.hashCode() and 0x0FFF) + 6000,
            title = "$vehicleLabel: $scheduleName",
            body = "$actionLabel started — smart schedule.",
        )
    }

    private fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Smart vehicle alerts",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Unlocked car reminders, finished charging, and low battery/fuel alerts."
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun postNotification(context: Context, id: Int, title: String, body: String) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }
}
