package com.alara.app.data

import android.content.Context
import com.alara.app.AppContainer
import com.alara.app.navigation.SavedPlace
import com.alara.app.navigation.SavedPlacesStore
import com.alara.app.navigation.ServiceCategory
import com.alara.app.navigation.ServiceEntry
import com.alara.app.navigation.ServiceLogStore
import com.alara.core.model.Account
import com.alara.core.model.AcSection
import com.alara.core.model.AppCurrency
import com.alara.core.model.CachedVehicle
import com.alara.core.model.ChargingSection
import com.alara.core.model.EngineRange
import com.alara.core.model.FuelSection
import com.alara.core.model.OdometerSection
import com.alara.core.model.ParkingSection
import com.alara.core.model.StatusSection
import com.alara.core.model.VehicleOperation
import com.alara.core.model.VehicleSnapshot
import com.alara.core.model.VehicleSpec
import com.alara.core.model.VehicleState
import com.alara.core.model.compactConsecutiveDuplicates
import com.alara.core.model.refuelEvents
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * Offline demo garage for exploring Alara without a real car or API key.
 *
 * Demo cars use `demo_*` account ids and `TMBDEMO*` VINs and carry no API key. They are
 * strictly excluded from Cloud Sync pushes, linked-share merges, and outgoing shares (see
 * [SyncIsolation] usage in CloudSyncManager). Unlike read-only cloud shares, demo accounts
 * get full local control: [VehicleRepository] applies their remote commands to the cached
 * state locally instead of calling the network. [exitDemoMode] removes every trace —
 * accounts, cached state, history, specs, service logs, session costs, and saved places —
 * so demo data never mixes with real cars.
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

    /** Deterministic ids so [exitDemoMode] removes exactly the places demo mode added. */
    private val DEMO_PLACE_IDS = setOf("demo_place_home", "demo_place_office")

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
     * Populates three offline mock cars (accounts, cached state, a month of driving
     * history, specs, service logbook entries, sample session costs, and saved places)
     * and selects the Octavia iV. Zero network calls, zero API keys — demo commands are
     * applied to the local cache by the repository, so the cars are fully interactive.
     */
    suspend fun loadDemoGarage(context: Context, container: AppContainer) {
        val now = System.currentTimeMillis()
        // Clear any stale demo data first so re-loading never duplicates entries.
        removeDemoData(context, container)
        val homeCurrency = container.settingsStore.homeCurrency.first()
        val kwhPrice = demoKwhPrice(homeCurrency)
        val fuelPrice = demoFuelPrice(homeCurrency)
        val cars = listOf(
            demoCitigo(now, kwhPrice),
            demoOctaviaIv(now, kwhPrice),
            demoOctavia(now, fuelPrice),
        )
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
        // Sample per-session costs keyed to the exact charging/refuel events the generated
        // history produces, so Cost/100 km, EV Impact, and Fleet Overview show real numbers.
        saveDemoSessionCosts(context, cars[0], homeCurrency, kwhPrice, fuelPrice)
        saveDemoSessionCosts(context, cars[1], homeCurrency, kwhPrice, fuelPrice)
        // Sample saved places (removed again by [removeDemoData] on exit).
        val places = SavedPlacesStore.load(context)
        SavedPlacesStore.save(
            context,
            places.filterNot { it.id in DEMO_PLACE_IDS } + demoPlaces(),
        )
        container.settingsStore.setLastVehicleVin(DEMO_SELECTED_VIN)
        setActive(context, true)
    }

    /**
     * Removes all demo accounts, cached states, history, specs, service log entries,
     * session costs, and saved places, clears the demo flag, and re-points the
     * selected/widget car at a real car when one exists (otherwise forgets the
     * selection entirely).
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
            SessionCostStore.removeForVin(context, vin)
        }

        val logs = ServiceLogStore.loadAll(context)
        val cleaned = logs.filterNot { isDemoVin(it.vin) }
        if (cleaned.size != logs.size) {
            ServiceLogStore.saveAll(context, cleaned)
        }

        val places = SavedPlacesStore.load(context)
        val cleanedPlaces = places.filterNot { it.id in DEMO_PLACE_IDS }
        if (cleanedPlaces.size != places.size) {
            SavedPlacesStore.save(context, cleanedPlaces)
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

    /** Locked & closed everywhere — the keys [VehicleStatusDiagram] and the status pills read. */
    private fun demoStatus(now: Long): StatusSection = StatusSection(
        overall = mapOf(
            "doorsLocked" to "YES",
            "locked" to "YES",
            "reliableLockStatus" to "LOCKED",
            "doors" to "CLOSED",
            "windows" to "CLOSED",
            "lights" to "OFF",
        ),
        detail = mapOf(
            "sunroof" to "CLOSED",
            "trunk" to "CLOSED",
            "bonnet" to "CLOSED",
        ),
        capturedAtEpochMs = now,
    )

    /** Deterministic late-autumn temperature (°C) so consecutive snapshots never look identical. */
    private fun demoTempC(daysAgo: Int, hour: Int): Double =
        3.0 + ((daysAgo * 7 + hour) % 11).toDouble()

    private fun demoKwhPrice(currency: AppCurrency): Double = when (currency) {
        AppCurrency.EUR -> 0.39
        AppCurrency.CZK -> 9.90
        AppCurrency.USD -> 0.43
        AppCurrency.GBP -> 0.35
        AppCurrency.PLN -> 1.70
        else -> 0.40
    }

    private fun demoFuelPrice(currency: AppCurrency): Double = when (currency) {
        AppCurrency.EUR -> 1.55
        AppCurrency.CZK -> 38.50
        AppCurrency.USD -> 3.70
        AppCurrency.GBP -> 1.45
        AppCurrency.PLN -> 6.20
        else -> 1.60
    }

    private fun demoPlaces(): List<SavedPlace> = listOf(
        SavedPlace(
            id = "demo_place_home",
            name = "Home",
            latitude = 50.4211,
            longitude = 14.9013,
            address = "Praha, Czechia",
        ),
        SavedPlace(
            id = "demo_place_office",
            name = "Office",
            latitude = 50.0870,
            longitude = 14.4207,
            address = "Praha 1, Czechia",
        ),
    )

    /**
     * Attaches sample cost entries to the newest charging (and one refuel) events that the
     * car's generated history actually yields. Keys are computed from the same compacted
     * snapshot list the history store persists, so they match what Metrics looks up later.
     */
    private fun saveDemoSessionCosts(
        context: Context,
        car: DemoCar,
        homeCurrency: AppCurrency,
        kwhPrice: Double,
        fuelPrice: Double,
    ) {
        val events = car.history
            .sortedBy { it.ts }
            .compactConsecutiveDuplicates()
            .refuelEvents()
        val entries = buildList {
            events.filter { it.isElectric }.take(3).forEachIndexed { index, ev ->
                add(
                    SessionCostEntry(
                        sessionKey = ev.sessionKey,
                        pricePerUnit = if (index == 0) kwhPrice * 1.8 else kwhPrice,
                        currencyCode = homeCurrency.code,
                        homeCurrencyCode = homeCurrency.code,
                        rateToHome = 1.0,
                        note = if (index == 0) "Public AC charger" else "Home wallbox · night tariff",
                    ),
                )
            }
            events.filter { !it.isElectric }.take(1).forEach { ev ->
                add(
                    SessionCostEntry(
                        sessionKey = ev.sessionKey,
                        pricePerUnit = fuelPrice,
                        currencyCode = homeCurrency.code,
                        homeCurrencyCode = homeCurrency.code,
                        rateToHome = 1.0,
                        note = "Service station · full tank",
                    ),
                )
            }
        }
        entries.forEach { SessionCostStore.saveEntry(context, car.vin, it) }
    }

    /**
     * Accumulates a month of realistic daily snapshots for one demo car. Driving drops the
     * odometer-consistent level; charge/refuel sessions add same-odometer snapshots with a
     * rising level so [refuelEvents] detects them exactly like real recorded data.
     */
    private class DemoHistoryBuilder(
        private val now: Long,
        startOdoKm: Long,
        startSocPercent: Double?,
        startFuelPercent: Double?,
        private val socDropPerKm: Double,
        private val fuelDropPerKm: Double,
        private val electricFullRangeKm: Double,
        private val fuelFullRangeKm: Double,
        private val home: Place,
    ) {
        data class Place(val lat: Double, val lon: Double, val address: String)

        private val snapshots = mutableListOf<VehicleSnapshot>()
        private var odo = startOdoKm
        private var soc = startSocPercent
        private var fuel = startFuelPercent
        private var lastPlace = home

        /** Wall-clock ms for [daysAgo] at [hour]:[minute] local; never in the future. */
        private fun ts(daysAgo: Int, hour: Int, minute: Int = 0): Long {
            val zone = ZoneId.systemDefault()
            val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            val dayStart = today.minusDays(daysAgo.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
            return minOf(dayStart + hour * 3_600_000L + minute * 60_000L, now - 20 * 60_000L)
        }

        private fun rangeKm(): Double? {
            var total = 0.0
            var any = false
            soc?.let { total += it / 100.0 * electricFullRangeKm; any = true }
            fuel?.let { total += it / 100.0 * fuelFullRangeKm; any = true }
            return if (any) total else null
        }

        private fun snap(
            tsMillis: Long,
            tempC: Double,
            acActive: Boolean,
            chargePowerKw: Double?,
            chargeType: String?,
        ) {
            snapshots += VehicleSnapshot(
                ts = tsMillis,
                mileageKm = odo,
                fuelPercent = fuel,
                socPercent = soc,
                rangeKm = rangeKm(),
                latitude = lastPlace.lat,
                longitude = lastPlace.lon,
                address = lastPlace.address,
                acActive = acActive,
                chargeType = chargeType,
                chargePowerKw = chargePowerKw,
                outsideTempC = tempC,
            )
        }

        /** One day of driving; records the evening snapshot. A zero-km day stays put. */
        fun drive(
            daysAgo: Int,
            km: Long,
            place: Place = home,
            hour: Int = 19,
            tempC: Double = 8.0,
            acActive: Boolean = false,
            onElectric: Boolean = true,
        ) {
            if (km > 0) {
                odo += km
                if (onElectric && soc != null) {
                    soc = (soc!! - km * socDropPerKm).coerceAtLeast(0.0)
                }
                if (!onElectric && fuel != null) {
                    fuel = (fuel!! - km * fuelDropPerKm).coerceAtLeast(0.0)
                }
                lastPlace = place
            }
            snap(ts(daysAgo, hour), tempC, acActive, chargePowerKw = null, chargeType = null)
        }

        /** Evening charging session while parked: battery climbs to [toSocPercent]. */
        fun chargeTo(daysAgo: Int, toSocPercent: Double, powerKw: Double, tempC: Double = 7.0) {
            val from = soc ?: return
            if (toSocPercent <= from) return
            soc = from + (toSocPercent - from) * 0.55
            snap(ts(daysAgo, 19, 40), tempC, acActive = false, chargePowerKw = powerKw, chargeType = "AC")
            soc = toSocPercent
            snap(ts(daysAgo, 20, 20), tempC, acActive = false, chargePowerKw = powerKw, chargeType = "AC")
        }

        /** Evening refuel session while parked: tank climbs to [toFuelPercent]. */
        fun refuelTo(daysAgo: Int, toFuelPercent: Double, tempC: Double = 7.0) {
            val from = fuel ?: return
            if (toFuelPercent <= from) return
            fuel = from + (toFuelPercent - from) * 0.55
            snap(ts(daysAgo, 19, 40), tempC, acActive = false, chargePowerKw = null, chargeType = null)
            fuel = toFuelPercent
            snap(ts(daysAgo, 20, 20), tempC, acActive = false, chargePowerKw = null, chargeType = null)
        }

        /** The live "charging right now" snapshot, a few minutes before [now]. */
        fun chargingNow(powerKw: Double, tempC: Double = 7.0) {
            snap(now - 10 * 60_000L, tempC, acActive = false, chargePowerKw = powerKw, chargeType = "AC")
        }

        fun build(): List<VehicleSnapshot> = snapshots.sortedBy { it.ts }
    }

    private fun demoCitigo(now: Long, kwhPrice: Double): DemoCar {
        val vin = "TMBDEMO0000000001"
        val home = DemoHistoryBuilder.Place(50.4211, 14.9013, "Praha, Czechia")
        val office = DemoHistoryBuilder.Place(50.4402, 14.9355, "Praha 9, Czechia")
        val pool = DemoHistoryBuilder.Place(50.4089, 14.8761, "Praha 10, Czechia")

        fun kmOn(d: Int): Long = when {
            d == 0 -> 8L
            d % 7 == 5 || d % 7 == 6 -> (d * 3) % 7L
            else -> 9L + (d * 5) % 9L
        }
        val totalKm = (29 downTo 0).sumOf { kmOn(it) }
        val chargeDays = setOf(24, 17, 10, 3)

        val b = DemoHistoryBuilder(
            now = now,
            startOdoKm = 24_320L - totalKm,
            startSocPercent = 88.0,
            startFuelPercent = null,
            socDropPerKm = 0.385, // ~12.4 kWh/100 km on the 32.3 kWh pack
            fuelDropPerKm = 0.0,
            electricFullRangeKm = 260.0,
            fuelFullRangeKm = 0.0,
            home = home,
        )
        for (d in 29 downTo 1) {
            val place = when {
                d % 6 == 2 -> office
                d % 11 == 5 -> pool
                else -> home
            }
            b.drive(d, kmOn(d), place = place, tempC = demoTempC(d, 19), acActive = d % 6 == 1)
            if (d in chargeDays) b.chargeTo(d, 80.0, powerKw = 6.4, tempC = demoTempC(d, 20))
        }
        b.drive(0, kmOn(0), place = home, hour = 8, tempC = demoTempC(0, 8))
        b.chargingNow(powerKw = 6.4, tempC = demoTempC(0, 8))
        val history = b.build()

        val tail = history.last()
        val soc = tail.socPercent ?: 67.0
        val rangeKm = soc / 100.0 * 260.0
        val state = VehicleState(
            vin = vin,
            name = "Nimble Citigo iV",
            licensePlate = "1AB 2345",
            renderUrl = "android.resource://${com.alara.app.BuildConfig.APPLICATION_ID}/${com.alara.app.R.drawable.demo_car_citigo}",
            status = demoStatus(now),
            odometer = OdometerSection(mileageInKm = tail.mileageKm, capturedAtEpochMs = now),
            fuelStatus = FuelSection(
                carType = "electric",
                adBlueRangeInKm = null,
                totalRangeInKm = rangeKm,
                primaryEngine = EngineRange(
                    engineType = "ELECTRIC",
                    stateOfChargeInPercent = soc,
                    fuelLevelInPercent = null,
                    remainingRangeInKm = rangeKm,
                ),
                secondaryEngine = null,
                capturedAtEpochMs = now,
            ),
            parkingPosition = ParkingSection(
                state = "PARKED",
                latitude = home.lat,
                longitude = home.lon,
                formattedAddress = home.address,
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
                isVehicleInSavedLocation = true,
                state = "CHARGING",
                chargePowerInKw = 6.4,
                chargingRateInKmPerHour = 34.0,
                remainingTimeToFullInMinutes = 45,
                fullyChargedAtEpochMs = now + 45 * 60_000L,
                chargingErrorReason = null,
                chargeType = "AC",
                plugConnectionState = "CONNECTED",
                plugLockState = "LOCKED",
                batterySocInPercent = soc.roundToInt(),
                batteryRangeInMeters = (rangeKm * 1000).toLong(),
                targetSocInPercent = 80,
                batteryCareTargetInPercent = null,
                preferredChargeMode = null,
                availableChargeModes = null,
                chargingCareMode = null,
                autoUnlockPlugWhenCharged = null,
                maxChargeCurrentAc = null,
                maxChargeCurrentAcAmpere = 16,
                capturedAtEpochMs = now,
            ),
            chargingProfiles = null,
            operations = listOf(
                VehicleOperation("startAirConditioning"),
                VehicleOperation("stopAirConditioning"),
                VehicleOperation("startCharging"),
                VehicleOperation("stopCharging"),
                VehicleOperation("setChargingLimit"),
                VehicleOperation(
                    "setChargingCurrent",
                    dependentParameters = listOf("maxChargingCurrentAmpere"),
                ),
            ),
            apiErrors = emptyList(),
            fetchedAtEpochMs = now,
        )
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
                energyPricePerUnit = kwhPrice,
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

    private fun demoOctaviaIv(now: Long, kwhPrice: Double): DemoCar {
        val vin = "TMBDEMO0000000002"
        val home = DemoHistoryBuilder.Place(50.0755, 14.4378, "Praha, Czechia")
        val office = DemoHistoryBuilder.Place(50.1108, 14.4207, "Praha 6, Czechia")
        val brno = DemoHistoryBuilder.Place(49.1951, 16.6068, "Brno, Czechia")

        fun kmOn(d: Int): Long = when {
            d == 19 || d == 18 -> 150L // weekend trip to Brno and back, on petrol
            d % 7 == 5 || d % 7 == 6 -> (d * 7) % 5L
            else -> 5L + (d * 3) % 4L
        }
        val totalKm = (29 downTo 0).sumOf { kmOn(it) }
        val chargeDays = setOf(25, 20, 15, 10, 5, 2)
        val refuelDay = 12

        val b = DemoHistoryBuilder(
            now = now,
            startOdoKm = 51_870L - totalKm,
            startSocPercent = 90.0,
            startFuelPercent = 85.0,
            socDropPerKm = 1.9, // ~20 kWh/100 km on the 10.4 kWh pack
            fuelDropPerKm = 0.16, // ~6.4 l/100 km on the 40 l tank
            electricFullRangeKm = 60.0,
            fuelFullRangeKm = 580.0,
            home = home,
        )
        for (d in 29 downTo 1) {
            val petrolDay = d == 19 || d == 18
            val place = when {
                d == 19 -> brno
                d % 9 == 4 -> office
                else -> home
            }
            b.drive(
                d,
                kmOn(d),
                place = place,
                tempC = demoTempC(d, 19),
                acActive = d % 6 == 1,
                onElectric = !petrolDay,
            )
            if (d in chargeDays) b.chargeTo(d, 90.0, powerKw = 3.6, tempC = demoTempC(d, 20))
            if (d == refuelDay) b.refuelTo(d, 85.0, tempC = demoTempC(d, 20))
        }
        b.drive(0, kmOn(0), place = home, tempC = demoTempC(0, 19))
        val history = b.build()

        val tail = history.last()
        val soc = tail.socPercent ?: 65.0
        val fuel = tail.fuelPercent ?: 85.0
        val evRangeKm = soc / 100.0 * 60.0
        val petrolRangeKm = fuel / 100.0 * 580.0
        val state = VehicleState(
            vin = vin,
            name = "Silent Octavia iV",
            licensePlate = "2PC 4821",
            renderUrl = "android.resource://${com.alara.app.BuildConfig.APPLICATION_ID}/${com.alara.app.R.drawable.demo_car_octavia_iv}",
            status = demoStatus(now),
            odometer = OdometerSection(mileageInKm = tail.mileageKm, capturedAtEpochMs = now),
            fuelStatus = FuelSection(
                carType = "plugInHybrid",
                adBlueRangeInKm = null,
                totalRangeInKm = evRangeKm + petrolRangeKm,
                primaryEngine = EngineRange(
                    engineType = "ELECTRIC",
                    stateOfChargeInPercent = soc,
                    fuelLevelInPercent = null,
                    remainingRangeInKm = evRangeKm,
                ),
                secondaryEngine = EngineRange(
                    engineType = "PETROL",
                    stateOfChargeInPercent = null,
                    fuelLevelInPercent = fuel,
                    remainingRangeInKm = petrolRangeKm,
                ),
                capturedAtEpochMs = now,
            ),
            parkingPosition = ParkingSection(
                state = "PARKED",
                latitude = home.lat,
                longitude = home.lon,
                formattedAddress = home.address,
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
                isVehicleInSavedLocation = true,
                state = "NOT_CHARGING",
                chargePowerInKw = null,
                chargingRateInKmPerHour = null,
                remainingTimeToFullInMinutes = null,
                fullyChargedAtEpochMs = null,
                chargingErrorReason = null,
                chargeType = null,
                plugConnectionState = "DISCONNECTED",
                plugLockState = "UNLOCKED",
                batterySocInPercent = soc.roundToInt(),
                batteryRangeInMeters = (evRangeKm * 1000).toLong(),
                targetSocInPercent = 80,
                batteryCareTargetInPercent = null,
                preferredChargeMode = "IMMEDIATE_CHARGING",
                availableChargeModes = listOf("IMMEDIATE_CHARGING", "PREFERRED_CHARGING_TIMES"),
                chargingCareMode = null,
                autoUnlockPlugWhenCharged = null,
                maxChargeCurrentAc = null,
                maxChargeCurrentAcAmpere = 16,
                capturedAtEpochMs = now,
            ),
            chargingProfiles = null,
            operations = listOf(
                VehicleOperation("startAirConditioning"),
                VehicleOperation("stopAirConditioning"),
                VehicleOperation("startCharging"),
                VehicleOperation("stopCharging"),
                VehicleOperation("setChargingLimit"),
                VehicleOperation(
                    "setChargingCurrent",
                    dependentParameters = listOf("maxChargingCurrentAmpere"),
                ),
                VehicleOperation("setChargeMode"),
            ),
            apiErrors = emptyList(),
            fetchedAtEpochMs = now,
        )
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
                energyPricePerUnit = kwhPrice,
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

    private fun demoOctavia(now: Long, fuelPrice: Double): DemoCar {
        val vin = "TMBDEMO0000000003"
        val home = DemoHistoryBuilder.Place(49.1951, 16.6068, "Brno, Czechia")
        val prague = DemoHistoryBuilder.Place(50.0755, 14.4378, "Praha, Czechia")
        val jihlava = DemoHistoryBuilder.Place(49.3961, 15.5912, "Jihlava, Czechia")

        fun kmOn(d: Int): Long = when (d) {
            27, 26 -> 190L // highway round trip to Praha
            15, 14 -> 65L // weekend trip to Jihlava and back
            else -> 12L + (d * 5) % 9L
        }
        val totalKm = (29 downTo 0).sumOf { kmOn(it) }
        val refuelDays = setOf(25, 12)

        val b = DemoHistoryBuilder(
            now = now,
            startOdoKm = 128_450L - totalKm,
            startSocPercent = null,
            startFuelPercent = 72.0,
            socDropPerKm = 0.0,
            fuelDropPerKm = 0.122, // ~5.5 l/100 km on the 45 l tank
            electricFullRangeKm = 0.0,
            fuelFullRangeKm = 800.0,
            home = home,
        )
        for (d in 29 downTo 1) {
            val place = when (d) {
                27 -> prague
                15 -> jihlava
                else -> home
            }
            b.drive(d, kmOn(d), place = place, tempC = demoTempC(d, 19), acActive = d % 6 == 1, onElectric = false)
            if (d in refuelDays) b.refuelTo(d, 90.0, tempC = demoTempC(d, 20))
        }
        b.drive(0, kmOn(0), place = home, tempC = demoTempC(0, 19))
        val history = b.build()

        val tail = history.last()
        val fuel = tail.fuelPercent ?: 67.0
        val rangeKm = fuel / 100.0 * 800.0
        val state = VehicleState(
            vin = vin,
            name = "Growling Octavia",
            licensePlate = "3BR 9077",
            renderUrl = "android.resource://${com.alara.app.BuildConfig.APPLICATION_ID}/${com.alara.app.R.drawable.demo_car_octavia}",
            status = demoStatus(now),
            odometer = OdometerSection(mileageInKm = tail.mileageKm, capturedAtEpochMs = now),
            fuelStatus = FuelSection(
                carType = "combustion",
                adBlueRangeInKm = null,
                totalRangeInKm = rangeKm,
                primaryEngine = EngineRange(
                    engineType = "DIESEL",
                    stateOfChargeInPercent = null,
                    fuelLevelInPercent = fuel,
                    remainingRangeInKm = rangeKm,
                ),
                secondaryEngine = null,
                capturedAtEpochMs = now,
            ),
            parkingPosition = ParkingSection(
                state = "PARKED",
                latitude = home.lat,
                longitude = home.lon,
                formattedAddress = home.address,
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
            operations = listOf(
                VehicleOperation("startAirConditioning"),
                VehicleOperation("stopAirConditioning"),
                VehicleOperation(
                    "startAuxiliaryHeating",
                    dependentParameters = listOf("startMode"),
                ),
                VehicleOperation("stopAuxiliaryHeating"),
            ),
            apiErrors = emptyList(),
            fetchedAtEpochMs = now,
        )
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
                energyPricePerUnit = fuelPrice,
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
