package com.alara.app

import android.content.Context
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.alara.core.common.AppDispatchers
import com.alara.core.data.GridCarbonClient
import com.alara.core.data.VehicleRepository
import com.alara.core.data.WeatherClient
import com.alara.core.model.ThemeMode
import com.alara.core.network.SkodaApiFactory
import com.alara.core.storage.AccountStore
import com.alara.core.storage.SecureKeyStore
import com.alara.core.storage.SettingsStore
import com.alara.core.storage.VehicleCacheStore
import com.alara.core.storage.VehicleHistoryStore
import com.alara.core.storage.VehicleSpecStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Manual dependency injection container. One instance per process, created in
 * [AlaraApplication].
 */
class AppContainer(context: Context) {

    /** Debug builds get the developer section in Settings (API base URL override). */
    val isDebug: Boolean = BuildConfig.DEBUG

    val dispatchers = AppDispatchers()
    val accountStore = AccountStore(context, dispatchers)
    val keyStore = SecureKeyStore(context)
    val cacheStore = VehicleCacheStore(context, dispatchers)
    val settingsStore = SettingsStore(context, dispatchers)
    val apiFactory = SkodaApiFactory(isDebug = isDebug)
    val historyStore = VehicleHistoryStore(context, dispatchers)
    val specStore = VehicleSpecStore(context, dispatchers)
    val weatherClient = WeatherClient()
    val gridCarbonClient = GridCarbonClient(dispatchers)
    val vehicleRepository = VehicleRepository(
        accountStore, keyStore, cacheStore, settingsStore, apiFactory, historyStore, specStore,
        weatherClient, dispatchers,
    )
    val cloudSyncManager = com.alara.app.sync.CloudSyncManager(context, vehicleRepository, settingsStore).also {
        vehicleRepository.cloudSyncHook = it
    }

    /**
     * Read lazily on first UI access so background WorkManager process starts never pay
     * synchronous DataStore I/O, while the UI still gets the saved theme on its first frame.
     */
    val initialThemeMode: ThemeMode by lazy {
        runBlocking {
            runCatching { settingsStore.themeMode.first() }.getOrDefault(ThemeMode.System)
        }
    }

    val imageLoader = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory()) }
        .build()
}
