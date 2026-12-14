package com.bettermyskoda.app.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.bettermyskoda.app.BetterMyskodaApplication
import com.bettermyskoda.app.widget.VehicleWidgetProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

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
            vinsToCheck.forEach { v ->
                val state = cache[v]?.state ?: return@forEach
                val label = accounts.find { v in it.vehicleVins }?.label?.takeIf { it.isNotBlank() }
                    ?: state.name
                    ?: v
                val history = repository.historyFor(v).first()
                SmartAlertManager.evaluate(applicationContext, state, label, history)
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
    }
}
