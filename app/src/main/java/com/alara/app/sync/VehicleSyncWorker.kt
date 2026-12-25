package com.alara.app.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.alara.app.AlaraApplication
import com.alara.app.widget.VehicleWidgetProvider
import com.alara.core.model.CommandOutcome
import com.alara.core.model.VehicleCommand
import com.alara.core.storage.SmartChargeScheduleStore
import com.alara.core.storage.VirtualChargeLimitStore
import com.alara.app.navigation.SavedPlacesStore
import com.alara.core.model.haversineMeters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Background refresh of the vehicles. The repository is quota-aware per API key (one
 * key per car; observed 50 req/h, but the limit may change without notice), so
 * accounts with an exhausted quota are skipped and served from cache.
 *
 * The widget passes the VIN it displays in [KEY_VIN]; that run refreshes only that car,
 * so a manually pulled widget update costs one request instead of one per vehicle.
 * Without input data (the periodic sync) every vehicle is refreshed.
 */
class VehicleSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repository = (applicationContext as AlaraApplication).container.vehicleRepository
        return try {
            val vin = inputData.getString(KEY_VIN)
            if (vin != null) repository.refreshByVin(vin) else repository.refreshAll()
            val accounts = repository.accounts.first()
            val cache = repository.vehicleCache.first()
            val vinsToCheck = if (vin != null) listOf(vin) else cache.keys.toList()
            val alertSettings = SmartAlertManager.loadSettings(applicationContext)
            vinsToCheck.forEach { v ->
                val state = cache[v]?.state ?: return@forEach
                val label = accounts.find { v in it.vehicleVins }?.label?.takeIf { it.isNotBlank() }
                    ?: state.name
                    ?: v
                val history = repository.historyFor(v).first()
                SmartAlertManager.evaluate(applicationContext, state, label, history)
                SmartAlertManager.evaluateServiceReminders(
                    applicationContext,
                    v,
                    label,
                    state.odometer?.mileageInKm,
                )

                val isCharging = state.charging?.state?.equals("CHARGING", ignoreCase = true) == true
                // Virtual charge limit: cars without a native setChargingLimit (e.g. the
                // CitigoE iV) are sent StopCharging once the target SoC is reached.
                // A target of 100% means "charge to full naturally" — no early stop.
                val vcl = if (isCharging) VirtualChargeLimitStore.load(applicationContext, v) else null
                if (vcl != null && vcl.enabled && vcl.targetPercent < 100) {
                    val soc = state.charging?.batterySocInPercent ?: -1
                    if (soc >= vcl.targetPercent &&
                        System.currentTimeMillis() - vcl.lastStoppedAtEpochMs > VCL_RETRIGGER_MS
                    ) {
                        val account = accounts.find { v in it.vehicleVins }
                        if (account != null) {
                            val outcome = repository.sendCommand(account, v, VehicleCommand.StopCharging)
                            if (outcome is CommandOutcome.Accepted) {
                                VirtualChargeLimitStore.markStopped(applicationContext, v)
                                SmartAlertManager.notifyVirtualChargeLimitReached(
                                    applicationContext,
                                    label,
                                    state.charging?.batterySocInPercent ?: vcl.targetPercent,
                                    vcl.targetPercent,
                                )
                            }
                        }
                    }
                }

                // Virtual off-peak / scheduled charging for EVs/PHEVs without native charge modes.
                val chargeSched = SmartChargeScheduleStore.load(applicationContext, v)
                val hasNativeChargeModes = state.charging?.availableChargeModes?.any {
                    it.equals("PREFERRED_CHARGING_TIMES", ignoreCase = true) ||
                        it.equals("HOME_STORAGE_CHARGING", ignoreCase = true)
                } == true
                val isPluggedIn = state.charging?.plugConnectionState?.equals("CONNECTED", ignoreCase = true) == true
                if (chargeSched.offPeakOnly && !hasNativeChargeModes && isPluggedIn &&
                    System.currentTimeMillis() - chargeSched.lastActionAtEpochMs > VCL_RETRIGGER_MS
                ) {
                    val allowedByLocation = if (!chargeSched.homeOnly) {
                        true
                    } else {
                        val places = SavedPlacesStore.load(applicationContext)
                        val lat = state.parkingPosition?.latitude
                        val lon = state.parkingPosition?.longitude
                        if (places.isEmpty() || lat == null || lon == null) {
                            true
                        } else {
                            places.any { haversineMeters(lat, lon, it.latitude, it.longitude) <= 250.0 }
                        }
                    }
                    if (allowedByLocation) {
                        val account = accounts.find { v in it.vehicleVins }
                        val inWindow = chargeSched.isInOffPeakWindow()
                        if (account != null) {
                            if (isCharging && !inWindow) {
                                val outcome = repository.sendCommand(account, v, VehicleCommand.StopCharging)
                                if (outcome is CommandOutcome.Accepted) {
                                    SmartChargeScheduleStore.markAction(applicationContext, v)
                                }
                            } else if (!isCharging && inWindow) {
                                val soc = state.charging?.batterySocInPercent ?: 0
                                val limitCfg = VirtualChargeLimitStore.load(applicationContext, v)
                                val target = if (limitCfg.enabled) limitCfg.targetPercent else 100
                                if (soc < target) {
                                    val outcome = repository.sendCommand(account, v, VehicleCommand.StartCharging)
                                    if (outcome is CommandOutcome.Accepted) {
                                        SmartChargeScheduleStore.markAction(applicationContext, v)
                                    }
                                }
                            }
                        }
                    }
                }

                val isUnlockedParked = alertSettings.unlockedEnabled &&
                    state.status?.overall?.get("locked")?.equals("NO", ignoreCase = true) == true &&
                    state.parkingPosition?.state != "IN_MOTION"
                if (isCharging || isUnlockedParked) {
                    // Within 5% of the virtual target, poll faster so the stop lands near it.
                    val nearVirtualTarget = isCharging && vcl != null && vcl.enabled &&
                        vcl.targetPercent < 100 &&
                        (state.charging?.batterySocInPercent ?: 0) >= vcl.targetPercent - 5
                    val fastReq = OneTimeWorkRequestBuilder<VehicleSyncWorker>()
                        .setInputData(workDataOf(KEY_VIN to v))
                        .setInitialDelay(
                            if (nearVirtualTarget) VCL_FAST_POLL_MINUTES else FAST_POLL_MINUTES,
                            TimeUnit.MINUTES,
                        )
                        .setConstraints(
                            Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
                        )
                        .build()
                    WorkManager.getInstance(applicationContext).enqueueUniqueWork(
                        "${FAST_POLL_WORK_NAME}_$v",
                        ExistingWorkPolicy.REPLACE,
                        fastReq,
                    )
                }
            }
            com.alara.app.widget.WidgetPrefs.clearStatus(applicationContext)
            VehicleWidgetProvider.requestUpdate(applicationContext)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (runAttemptCount >= MAX_RETRIES) Result.failure() else Result.retry()
        }
    }

    companion object {
        /** VIN to refresh; when absent every vehicle is refreshed. */
        const val KEY_VIN = "vin"

        private const val MAX_RETRIES = 3
        private const val FAST_POLL_MINUTES = 5L
        private const val FAST_POLL_WORK_NAME = "vehicle_fast_poll"
        /** Poll interval once a virtual charge limit is within 5% of its target SoC. */
        private const val VCL_FAST_POLL_MINUTES = 2L
        /** Minimum gap between two virtual-limit StopCharging commands for one VIN. */
        private const val VCL_RETRIGGER_MS = 15L * 60 * 1000L
    }
}
