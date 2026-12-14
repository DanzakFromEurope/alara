package com.bettermyskoda.app.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.bettermyskoda.app.BetterMyskodaApplication
import com.bettermyskoda.app.widget.VehicleWidgetProvider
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
        val repository = (applicationContext as BetterMyskodaApplication).container.vehicleRepository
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

                val isCharging = state.charging?.state?.equals("CHARGING", ignoreCase = true) == true
                val isUnlockedParked = alertSettings.unlockedEnabled &&
                    state.status?.overall?.get("locked")?.equals("NO", ignoreCase = true) == true &&
                    state.parkingPosition?.state != "IN_MOTION"
                if (isCharging || isUnlockedParked) {
                    val fastReq = OneTimeWorkRequestBuilder<VehicleSyncWorker>()
                        .setInputData(workDataOf(KEY_VIN to v))
                        .setInitialDelay(FAST_POLL_MINUTES, TimeUnit.MINUTES)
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
    }
}
