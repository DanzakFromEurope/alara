package com.bettermyskoda.app.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.bettermyskoda.app.BetterMyskodaApplication
import com.bettermyskoda.app.widget.VehicleWidgetProvider
import kotlinx.coroutines.CancellationException

/**
 * Periodic background refresh of all vehicles. The repository is quota-aware per API
 * key (one key per car; observed 50 req/h, but the limit may change without notice),
 * so accounts with an exhausted quota are skipped and served from cache.
 */
class VehicleSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repository = (applicationContext as BetterMyskodaApplication).container.vehicleRepository
        return try {
            repository.refreshAll()
            VehicleWidgetProvider.requestUpdate(applicationContext)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (runAttemptCount >= MAX_RETRIES) Result.failure() else Result.retry()
        }
    }

    private companion object {
        const val MAX_RETRIES = 3
    }
}
