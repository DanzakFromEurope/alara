package com.alara.app

import android.app.Application
import org.osmdroid.config.Configuration
import java.io.File
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import android.content.Context
import com.alara.app.sync.SmartAlertManager
import com.alara.app.sync.SmartClimateScheduler
import com.alara.app.sync.VehicleSyncWorker
import java.util.concurrent.TimeUnit

class AlaraApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        configureOsmdroid()
        container = AppContainer(this)
        enqueuePeriodicSync()
        SmartClimateScheduler.rescheduleAll(this)
    }

    /**
     * osmdroid setup for the Map tab: identify the app in tile requests (OSM tile usage
     * policy) and keep the tile cache inside the app's own storage.
     */
    private fun configureOsmdroid() {
        Configuration.getInstance().load(this, getSharedPreferences("osmdroid", MODE_PRIVATE))
        Configuration.getInstance().userAgentValue = packageName
        Configuration.getInstance().osmdroidBasePath = File(cacheDir, "osmdroid")
        Configuration.getInstance().tileFileSystemCacheMaxBytes = 50L * 1024 * 1024
    }

    /**
     * Background refresh every 30 minutes while on network. The rate limit is per API
     * key (observed 50 req/h, value may change without notice — the `RateLimit-Limit`
     * header is authoritative), so this costs at most 2 requests/hour per key and the
     * repository skips keys whose quota is exhausted.
     */
    private fun enqueuePeriodicSync() {
        scheduleBackgroundSync(this)
    }

    companion object {
        /**
         * Background refresh every 15 minutes (4 req/h per key, well within the 50 req/h quota).
         * Active charging or unlocked parked cars automatically step up to 5-min per-VIN polling.
         */
        fun scheduleBackgroundSync(context: Context) {
            val request = PeriodicWorkRequestBuilder<VehicleSyncWorker>(15L, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                VehicleSyncWorker::class.java.simpleName,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }
    }
}
