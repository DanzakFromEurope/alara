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
import com.alara.core.common.formatEpochMs
import com.alara.core.data.VehicleRepository
import com.alara.core.model.CommandOutcome
import com.alara.core.model.VehicleCommand
import com.alara.core.model.VehicleState
import com.alara.core.model.toUserMessage
import com.alara.core.storage.ClimateActionType
import com.alara.core.storage.SmartClimateSchedule
import com.alara.core.storage.SmartClimateScheduleStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Keeps exactly one [SmartClimateWorker] enqueued for the earliest upcoming enabled
 * schedule across all cars. The worker re-arms the scheduler when it finishes, so the
 * unique work always holds the next trigger — and is cancelled when nothing is pending.
 */
object SmartClimateScheduler {
    private const val UNIQUE_WORK_NAME = "smart_climate_next"

    fun rescheduleAll(context: Context) {
        val nowMs = System.currentTimeMillis()
        val next = SmartClimateScheduleStore.loadAll(context)
            .flatMap { (vin, schedules) ->
                schedules.filter { it.enabled }.mapNotNull { schedule ->
                    SmartClimateScheduleStore.nextTriggerEpochMs(schedule, nowMs)
                        ?.let { triggerMs -> UpcomingTrigger(vin, schedule.id, triggerMs) }
                }
            }
            .minByOrNull { it.triggerMs }
        val workManager = WorkManager.getInstance(context)
        if (next == null) {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }
        val request = OneTimeWorkRequestBuilder<SmartClimateWorker>()
            .setInitialDelay((next.triggerMs - nowMs).coerceAtLeast(0L), TimeUnit.MILLISECONDS)
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
            )
            .setInputData(
                workDataOf(
                    SmartClimateWorker.KEY_VIN to next.vin,
                    SmartClimateWorker.KEY_SCHEDULE_ID to next.scheduleId,
                ),
            )
            .build()
        workManager.enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    private data class UpcomingTrigger(val vin: String, val scheduleId: String, val triggerMs: Long)
}

/**
 * Fires one smart climate schedule: refreshes the car, verifies the schedule's conditions
 * (not driving, parked at the required place, outside temperature, battery level, plugged
 * in) and sends the climate command. Every outcome — started, failed or skipped — is
 * recorded on the schedule so the UI can show it, and the scheduler is always re-armed
 * afterwards.
 */
class SmartClimateWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val vin = inputData.getString(KEY_VIN)
            val scheduleId = inputData.getString(KEY_SCHEDULE_ID)
            if (vin == null || scheduleId == null) return Result.success()
            val schedule = SmartClimateScheduleStore.load(applicationContext, vin)
                .find { it.id == scheduleId }
            if (schedule == null || !schedule.enabled) return Result.success()

            val nowMs = System.currentTimeMillis()
            if (nowMs - schedule.lastTriggeredEpochMs < DEBOUNCE_MS) return Result.success()

            val repository = (applicationContext as AlaraApplication).container.vehicleRepository
            repository.refreshByVin(vin)
            val accounts = repository.accounts.first()
            val state = repository.vehicleCache.first()[vin]?.state
            if (state == null) {
                recordOutcome(vin, schedule.id, nowMs, "Skipped: vehicle state unavailable")
                return Result.success()
            }
            val account = accounts.find { vin in it.vehicleVins }
            if (account == null) {
                recordOutcome(vin, schedule.id, nowMs, "Skipped: no account for this car")
                return Result.success()
            }

            val skipReason = evaluateConditions(schedule, state, repository)
            if (skipReason != null) {
                recordOutcome(vin, schedule.id, nowMs, skipReason)
                return Result.success()
            }

            val command = when (schedule.actionType) {
                ClimateActionType.AIR_CONDITIONING ->
                    VehicleCommand.StartAirConditioning(
                        targetTemperatureCelsius = schedule.targetTempCelsius,
                    )
                ClimateActionType.AUXILIARY_HEATING ->
                    VehicleCommand.StartAuxiliaryHeating(
                        targetTemperatureCelsius = schedule.targetTempCelsius,
                        durationInSeconds = schedule.durationMinutes * 60,
                        startMode = "HEATING",
                    )
                ClimateActionType.VENTILATION ->
                    VehicleCommand.StartAuxiliaryHeating(
                        durationInSeconds = schedule.durationMinutes * 60,
                        startMode = "VENTILATION",
                    )
            }
            when (val outcome = repository.sendCommand(account, vin, command)) {
                is CommandOutcome.Accepted -> {
                    SmartClimateScheduleStore.updateOutcome(
                        context = applicationContext,
                        vin = vin,
                        scheduleId = schedule.id,
                        nowMs = nowMs,
                        summary = "Started at ${formatEpochMs(nowMs, "HH:mm")}",
                        disableAfterRun = schedule.daysOfWeek.isEmpty(),
                    )
                    val label = account.label.takeIf { it.isNotBlank() } ?: state.name ?: vin
                    SmartAlertManager.notifySmartClimateTriggered(
                        context = applicationContext,
                        vehicleLabel = label,
                        scheduleName = schedule.name,
                        actionLabel = actionLabel(schedule.actionType),
                    )
                }
                is CommandOutcome.Rejected -> {
                    SmartClimateScheduleStore.updateOutcome(
                        context = applicationContext,
                        vin = vin,
                        scheduleId = schedule.id,
                        nowMs = nowMs,
                        summary = "Failed: ${outcome.error.toUserMessage()}",
                    )
                }
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (runAttemptCount >= MAX_RETRIES) Result.failure() else Result.retry()
        } finally {
            SmartClimateScheduler.rescheduleAll(applicationContext)
        }
    }

    /** Returns the skip summary when a condition fails, null when the schedule may fire. */
    private suspend fun evaluateConditions(
        schedule: SmartClimateSchedule,
        state: VehicleState,
        repository: VehicleRepository,
    ): String? {
        if (state.parkingPosition?.state?.equals("IN_MOTION", ignoreCase = true) == true) {
            return "Skipped: car is driving"
        }
        if (schedule.requiredPlaceId != null) {
            val place = withContext(Dispatchers.IO) {
                SmartClimateScheduleStore.loadSavedPlaceOptions(applicationContext)
            }.find { it.id == schedule.requiredPlaceId }
            val lat = state.parkingPosition?.latitude
            val lon = state.parkingPosition?.longitude
            val distanceM = if (place != null && lat != null && lon != null) {
                haversineMeters(lat, lon, place.latitude, place.longitude)
            } else {
                null
            }
            if (distanceM == null || distanceM > PLACE_RADIUS_M) {
                return "Skipped: not at ${schedule.requiredPlaceName ?: "saved place"}"
            }
        }
        if (schedule.maxOutsideTempC != null || schedule.minOutsideTempC != null) {
            val lat = state.parkingPosition?.latitude
            val lon = state.parkingPosition?.longitude
            val temp = if (lat != null && lon != null) {
                runCatching { repository.outsideTemperatureCelsius(lat, lon) }.getOrNull()
            } else {
                null
            }
            if (temp == null) return "Skipped: weather unavailable"
            val maxC = schedule.maxOutsideTempC
            if (maxC != null && temp > maxC) {
                return "Skipped: ${temp.roundToInt()}°C > ${maxC.roundToInt()}°C"
            }
            val minC = schedule.minOutsideTempC
            if (minC != null && temp < minC) {
                return "Skipped: ${temp.roundToInt()}°C < ${minC.roundToInt()}°C"
            }
        }
        val minBattery = schedule.minBatteryPercent
        if (minBattery != null) {
            val soc = state.charging?.batterySocInPercent
            if (soc == null || soc < minBattery) {
                return "Skipped: battery ${soc ?: "?"}% < $minBattery%"
            }
        }
        if (schedule.requirePluggedIn) {
            val pluggedIn =
                state.charging?.plugConnectionState?.equals("CONNECTED", ignoreCase = true) == true ||
                    state.charging?.state?.equals("CHARGING", ignoreCase = true) == true
            if (!pluggedIn) return "Skipped: not plugged in"
        }
        return null
    }

    private fun recordOutcome(vin: String, scheduleId: String, nowMs: Long, summary: String) {
        SmartClimateScheduleStore.updateOutcome(applicationContext, vin, scheduleId, nowMs, summary)
    }

    companion object {
        const val KEY_VIN = "vin"
        const val KEY_SCHEDULE_ID = "schedule_id"

        private const val MAX_RETRIES = 3
        /** Minimum gap between two runs of the same schedule. */
        private const val DEBOUNCE_MS = 10 * 60_000L
        /** "Parked at" condition radius around the saved place. */
        private const val PLACE_RADIUS_M = 200.0
    }
}

private fun actionLabel(type: ClimateActionType): String = when (type) {
    ClimateActionType.AIR_CONDITIONING -> "Climate control"
    ClimateActionType.AUXILIARY_HEATING -> "Auxiliary heating"
    ClimateActionType.VENTILATION -> "Ventilation"
}

/** Great-circle distance between two coordinates, in meters. */
private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val earthRadiusM = 6_371_000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
    return 2 * earthRadiusM * asin(sqrt(a))
}
