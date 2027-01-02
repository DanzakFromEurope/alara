package com.alara.app.data

import android.content.Context
import com.alara.app.AppContainer
import com.alara.app.navigation.ServiceCategory
import com.alara.app.navigation.ServiceEntry
import com.alara.app.navigation.ServiceLogStore
import com.alara.core.model.Account
import com.alara.core.model.AcSection
import com.alara.core.model.CachedVehicle
import com.alara.core.model.ChargingSection
import com.alara.core.model.EngineRange
import com.alara.core.model.FuelSection
import com.alara.core.model.OdometerSection
import com.alara.core.model.ParkingSection
import com.alara.core.model.StatusSection
import com.alara.core.model.VehicleSnapshot
import com.alara.core.model.VehicleSpec
import com.alara.core.model.VehicleState
import kotlinx.coroutines.flow.first

/**
 * Offline demo garage for exploring Alara without a real car or API key.
 *
 * Demo cars use `demo_*` account ids and `TMBDEMO*` VINs, carry no API key (so they behave
 * like read-only cloud cars and never trigger network calls), and are strictly excluded from
 * Cloud Sync pushes, linked-share merges, and outgoing shares (see [SyncIsolation] usage in
 * CloudSyncManager). [exitDemoMode] removes every trace so demo data never mixes with real cars.
 */
object DemoModeManager {

    private const val PREFS_NAME = "demo_mode_v1"
    private const val KEY_ACTIVE = "demo_mode_active"
    private const val VIN_PREFIX = "TMBDEMO"
    private const val ACCOUNT_PREFIX = "demo_"

    const val DEMO_SELECTED_VIN = "TMBDEMO0000000002"

    val DEMO_VINS: List<String> = listOf(
        "TMBDEMO0000000001",
        "TMBDEMO0000000002",
        "TMBDEMO0000000003",
    )

    fun isDemoVin(vin: String): Boolean =
        vin.trim().uppercase().startsWith(VIN_PREFIX)

    fun isDemoAccountId(accountId: String): Boolean =
        accountId.startsWith(ACCOUNT_PREFIX)

    fun isActive(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ACTIVE, false)

    private fun setActive(context: Context, active: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ACTIVE, active).apply()
    }

    /**
     * Populates three offline mock cars (accounts, cached state, history snapshots, specs,
     * and service logbook entries) and selects the Octavia iV. Zero network calls, zero API
     * keys — demo accounts are keyless, so the repository treats them as read-only cars and
     * serves everything from the local cache.
     */
    suspend fun loadDemoGarage(context: Context, container: AppContainer) {
        val now = System.currentTimeMillis()
        // Clear any stale demo data first so re-loading never duplicates entries.
        removeDemoData(context, container)
        val cars = demoCars(now)
        cars.forEach { car ->
            container.accountStore.addAccount(
                Account(
                    id = car.accountId,
                    label = car.name,
                    vehicleVins = listOf(car.vin),
                    createdAtEpochMs = now,
                ),
            )
            container.cacheStore.put(CachedVehicle(car.state))
            container.historyStore.mergeSnapshots(car.vin, car.history)
            container.specStore.update(car.vin, car.spec)
        }
        val existingLogs = ServiceLogStore.loadAll(context)
        val demoLogs = cars.flatMap { it.serviceEntries }
        ServiceLogStore.saveAll(
            context,
            (existingLogs + demoLogs).sortedByDescending { it.dateEpochMs },
        )
        container.settingsStore.setLastVehicleVin(DEMO_SELECTED_VIN)
        setActive(context, true)
    }

    /**
     * Removes all demo accounts, cached states, history, specs, and service log entries,
     * clears the demo flag, and re-points the selected/widget car at a real car when one
     * exists (otherwise forgets the selection entirely).
     */
    suspend fun exitDemoMode(context: Context, container: AppContainer) {
        removeDemoData(context, container)
        setActive(context, false)
        val remainingVins = container.accountStore.accounts.first().flatMap { it.vehicleVins }
        val fallbackVin = remainingVins.firstOrNull()
        val lastVin = container.settingsStore.lastVehicleVin.first()
        if (lastVin != null && isDemoVin(lastVin)) {
            if (fallbackVin != null) container.settingsStore.setLastVehicleVin(fallbackVin)
            else container.settingsStore.clearLastVehicleVin()
        }
        val widgetVin = container.settingsStore.widgetVehicleVin.first()
        if (widgetVin != null && isDemoVin(widgetVin)) {
            if (fallbackVin != null) container.settingsStore.setWidgetVehicleVin(fallbackVin)
            else container.settingsStore.clearWidgetVehicleVin()
        }
    }

    /** Removes every demo account and every demo-VIN trace from local stores. */
    private suspend fun removeDemoData(context: Context, container: AppContainer) {
        container.accountStore.accounts.first()
            .filter { isDemoAccountId(it.id) || it.vehicleVins.any { vin -> isDemoVin(vin) } }
            .forEach { container.accountStore.removeAccount(it.id) }

        val cachedDemoVins = container.cacheStore.cache.first().keys.filter { isDemoVin(it) }
        val historyDemoVins = container.historyStore.history.value.keys.filter { isDemoVin(it) }
        val specDemoVins = container.specStore.specs.value.keys.filter { isDemoVin(it) }
        (DEMO_VINS + cachedDemoVins + historyDemoVins + specDemoVins).distinct().forEach { vin ->
            container.cacheStore.remove(vin)
            container.historyStore.removeVin(vin)
            // An empty spec removes the stored entry.
            container.specStore.update(vin, VehicleSpec())
        }

        val logs = ServiceLogStore.loadAll(context)
        val cleaned = logs.filterNot { isDemoVin(it.vin) }
        if (cleaned.size != logs.size) {
            ServiceLogStore.saveAll(context, cleaned)
        }
    }

    private data class DemoCar(
        val accountId: String,
        val vin: String,
        val name: String,
        val state: VehicleState,
        val history: List<VehicleSnapshot>,
        val spec: VehicleSpec,
        val serviceEntries: List<ServiceEntry>,
    )

    private const val DAY_MS = 86_400_000L
    private const val YEAR_MS = 365L * DAY_MS

    private fun demoCars(now: Long): List<DemoCar> = listOf(
        demoCitigo(now),
        demoOctaviaIv(now),
        demoOctavia(now),
    )

    private fun demoCitigo(now: Long): DemoCar {
        val vin = "TMBDEMO0000000001"
        val state = VehicleState(
            vin = vin,
            name = "Nimble Citigo iV",
            licensePlate = "1AB 2345",
            renderUrl = "android.resource://${com.alara.app.BuildConfig.APPLICATION_ID}/${com.alara.app.R.drawable.demo_car_citigo}",
            status = StatusSection(
                overall = mapOf("overall" to "OK"),
                detail = emptyMap(),
                capturedAtEpochMs = now,
            ),
            odometer = OdometerSection(mileageInKm = 24_320L, capturedAtEpochMs = now),
            fuelStatus = FuelSection(
                carType = "electric",
                adBlueRangeInKm = null,
                totalRangeInKm = 214.0,
                primaryEngine = EngineRange(
                    engineType = "electric",
                    stateOfChargeInPercent = 76.0,
                    fuelLevelInPercent = null,
                    remainingRangeInKm = 214.0,
                ),
                secondaryEngine = null,
                capturedAtEpochMs = now,
            ),
            parkingPosition = ParkingSection(
                state = "PARKED",
                latitude = 50.4211,
                longitude = 14.9013,
                formattedAddress = "Praha, Czechia",
            ),
            airConditioning = AcSection(
                state = "OFF",
                targetTemperatureCelsius = 21.0,
                reachEstimateEpochMs = null,
                withoutExternalPower = null,
                atUnlock = null,
                windowHeatingEnabled = null,
                windowHeatingFront = null,
                windowHeatingRear = null,
                capturedAtEpochMs = now,
            ),
            auxiliaryHeating = null,
            activeVentilation = null,
            charging = ChargingSection(
                isVehicleInSavedLocation = null,
                state = "NOT_CHARGING",
                chargePowerInKw = null,
                chargingRateInKmPerHour = null,
                remainingTimeToFullInMinutes = null,
                fullyChargedAtEpochMs = null,
                chargingErrorReason = null,
                chargeType = null,
                plugConnectionState = "DISCONNECTED",
                plugLockState = "UNLOCKED",
                batterySocInPercent = 76,
                batteryRangeInMeters = 214_000L,
                targetSocInPercent = 80,
                batteryCareTargetInPercent = null,
                preferredChargeMode = null,
                availableChargeModes = null,
                chargingCareMode = null,
                autoUnlockPlugWhenCharged = null,
                maxChargeCurrentAc = null,
                maxChargeCurrentAcAmpere = null,
                capturedAtEpochMs = now,
            ),
            chargingProfiles = null,
            operations = emptyList(),
            apiErrors = emptyList(),
            fetchedAtEpochMs = now,
        )
        val history = List(6) { i ->
            val daysAgo = 5 - i
            VehicleSnapshot(
                ts = now - daysAgo * DAY_MS,
                mileageKm = 24_120L + i * 40L,
                fuelPercent = null,
                socPercent = 82.0 - i * 1.5,
                rangeKm = 230.0 - i * 4.0,
                latitude = 50.4211,
                longitude = 14.9013,
                address = "Praha, Czechia",
            )
        }
        return DemoCar(
            accountId = "demo_citigo",
            vin = vin,
            name = "Nimble Citigo iV",
            state = state,
            history = history,
            spec = VehicleSpec(
                trim = "Style",
                engine = "e-TEC 61 kW",
                colour = "Velocity Blue",
            ),
            serviceEntries = listOf(
                ServiceEntry(
                    vin = vin,
                    category = ServiceCategory.TIRES,
                    title = "Winter tires",
                    notes = "185/60 R15 — due for replacement soon (age threshold)",
                    dateEpochMs = now - (6 * YEAR_MS - 30 * DAY_MS),
                    mileageKm = 18_000L,
                    maxAgeYears = 6,
                    maxDistanceKm = 40_000,
                ),
                ServiceEntry(
                    vin = vin,
                    category = ServiceCategory.MAINTENANCE,
                    title = "Cabin filter replacement",
                    dateEpochMs = now - 200 * DAY_MS,
                    mileageKm = 22_800L,
                    dueDateEpochMs = now + 60 * DAY_MS,
                ),
            ),
        )
    }

    private fun demoOctaviaIv(now: Long): DemoCar {
        val vin = "TMBDEMO0000000002"
        val state = VehicleState(
            vin = vin,
            name = "Silent Octavia iV",
            licensePlate = "2PC 4821",
            renderUrl = "android.resource://${com.alara.app.BuildConfig.APPLICATION_ID}/${com.alara.app.R.drawable.demo_car_octavia_iv}",
            status = StatusSection(
                overall = mapOf("overall" to "OK"),
                detail = emptyMap(),
                capturedAtEpochMs = now,
            ),
            odometer = OdometerSection(mileageInKm = 51_870L, capturedAtEpochMs = now),
            fuelStatus = FuelSection(
                carType = "plugInHybrid",
                adBlueRangeInKm = null,
                totalRangeInKm = 486.0,
                primaryEngine = EngineRange(
                    engineType = "electric",
                    stateOfChargeInPercent = 62.0,
                    fuelLevelInPercent = null,
                    remainingRangeInKm = 38.0,
                ),
                secondaryEngine = EngineRange(
                    engineType = "petrol",
                    stateOfChargeInPercent = null,
                    fuelLevelInPercent = 78.0,
                    remainingRangeInKm = 448.0,
                ),
                capturedAtEpochMs = now,
            ),
            parkingPosition = ParkingSection(
                state = "PARKED",
                latitude = 50.0755,
                longitude = 14.4378,
                formattedAddress = "Praha, Czechia",
            ),
            airConditioning = AcSection(
                state = "OFF",
                targetTemperatureCelsius = 20.5,
                reachEstimateEpochMs = null,
                withoutExternalPower = null,
                atUnlock = null,
                windowHeatingEnabled = null,
                windowHeatingFront = null,
                windowHeatingRear = null,
                capturedAtEpochMs = now,
            ),
            auxiliaryHeating = null,
            activeVentilation = null,
            charging = ChargingSection(
                isVehicleInSavedLocation = null,
                state = "NOT_CHARGING",
                chargePowerInKw = null,
                chargingRateInKmPerHour = null,
                remainingTimeToFullInMinutes = null,
                fullyChargedAtEpochMs = null,
                chargingErrorReason = null,
                chargeType = null,
                plugConnectionState = "DISCONNECTED",
                plugLockState = "UNLOCKED",
                batterySocInPercent = 62,
                batteryRangeInMeters = 38_000L,
                targetSocInPercent = 80,
                batteryCareTargetInPercent = null,
                preferredChargeMode = null,
                availableChargeModes = null,
                chargingCareMode = null,
                autoUnlockPlugWhenCharged = null,
                maxChargeCurrentAc = null,
                maxChargeCurrentAcAmpere = null,
                capturedAtEpochMs = now,
            ),
            chargingProfiles = null,
            operations = emptyList(),
            apiErrors = emptyList(),
            fetchedAtEpochMs = now,
        )
        val history = List(6) { i ->
            val daysAgo = 5 - i
            VehicleSnapshot(
                ts = now - daysAgo * DAY_MS,
                mileageKm = 51_650L + i * 44L,
                fuelPercent = 80.0 - i,
                socPercent = 70.0 - i * 2.0,
                rangeKm = 520.0 - i * 7.0,
                latitude = 50.0755,
                longitude = 14.4378,
                address = "Praha, Czechia",
            )
        }
        return DemoCar(
            accountId = "demo_octavia_iv",
            vin = vin,
            name = "Silent Octavia iV",
            state = state,
            history = history,
            spec = VehicleSpec(
                trim = "iV Style",
                engine = "1.4 TSI iV 150 kW",
                colour = "Crystal Black",
            ),
            serviceEntries = listOf(
                ServiceEntry(
                    vin = vin,
                    category = ServiceCategory.TIRES,
                    title = "All-season tires",
                    notes = "205/55 R16 — replaced at 40,000 km",
                    dateEpochMs = now - 2 * YEAR_MS,
                    mileageKm = 40_000L,
                    maxAgeYears = 6,
                    maxDistanceKm = 40_000,
                ),
                ServiceEntry(
                    vin = vin,
                    category = ServiceCategory.MAINTENANCE,
                    title = "Oil change",
                    dateEpochMs = now - 90 * DAY_MS,
                    mileageKm = 50_900L,
                    cost = 129.0,
                ),
                ServiceEntry(
                    vin = vin,
                    category = ServiceCategory.INSPECTION,
                    title = "STK technical inspection",
                    dateEpochMs = now - 320 * DAY_MS,
                    dueDateEpochMs = now + 45 * DAY_MS,
                ),
            ),
        )
    }

    private fun demoOctavia(now: Long): DemoCar {
        val vin = "TMBDEMO0000000003"
        val state = VehicleState(
            vin = vin,
            name = "Growling Octavia",
            licensePlate = "3BR 9077",
            renderUrl = "android.resource://${com.alara.app.BuildConfig.APPLICATION_ID}/${com.alara.app.R.drawable.demo_car_octavia}",
            status = StatusSection(
                overall = mapOf("overall" to "OK"),
                detail = emptyMap(),
                capturedAtEpochMs = now,
            ),
            odometer = OdometerSection(mileageInKm = 128_450L, capturedAtEpochMs = now),
            fuelStatus = FuelSection(
                carType = "combustion",
                adBlueRangeInKm = null,
                totalRangeInKm = 612.0,
                primaryEngine = EngineRange(
                    engineType = "petrol",
                    stateOfChargeInPercent = null,
                    fuelLevelInPercent = 54.0,
                    remainingRangeInKm = 612.0,
                ),
                secondaryEngine = null,
                capturedAtEpochMs = now,
            ),
            parkingPosition = ParkingSection(
                state = "PARKED",
                latitude = 49.1951,
                longitude = 16.6068,
                formattedAddress = "Brno, Czechia",
            ),
            airConditioning = AcSection(
                state = "OFF",
                targetTemperatureCelsius = 22.0,
                reachEstimateEpochMs = null,
                withoutExternalPower = null,
                atUnlock = null,
                windowHeatingEnabled = null,
                windowHeatingFront = null,
                windowHeatingRear = null,
                capturedAtEpochMs = now,
            ),
            auxiliaryHeating = null,
            activeVentilation = null,
            charging = null,
            chargingProfiles = null,
            operations = emptyList(),
            apiErrors = emptyList(),
            fetchedAtEpochMs = now,
        )
        val history = List(6) { i ->
            val daysAgo = 5 - i
            VehicleSnapshot(
                ts = now - daysAgo * DAY_MS,
                mileageKm = 128_190L + i * 52L,
                fuelPercent = 61.0 - i * 1.5,
                socPercent = null,
                rangeKm = 690.0 - i * 16.0,
                latitude = 49.1951,
                longitude = 16.6068,
                address = "Brno, Czechia",
            )
        }
        return DemoCar(
            accountId = "demo_octavia",
            vin = vin,
            name = "Growling Octavia",
            state = state,
            history = history,
            spec = VehicleSpec(
                trim = "Ambition",
                engine = "2.0 TDI 110 kW",
                colour = "Race Blue",
            ),
            serviceEntries = listOf(
                ServiceEntry(
                    vin = vin,
                    category = ServiceCategory.TIRES,
                    title = "Summer tires",
                    notes = "225/45 R17 — distance threshold only",
                    dateEpochMs = now - YEAR_MS,
                    mileageKm = 105_000L,
                    maxDistanceKm = 40_000,
                ),
                ServiceEntry(
                    vin = vin,
                    category = ServiceCategory.REPAIR,
                    title = "Front brake pads replaced",
                    dateEpochMs = now - 60 * DAY_MS,
                    mileageKm = 127_300L,
                    cost = 189.0,
                ),
            ),
        )
    }
}
