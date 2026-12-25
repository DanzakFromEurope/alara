package com.alara.app.navigation

import com.alara.core.ui.theme.AppIcons

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Route
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import com.alara.core.ui.components.AppOutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.ImageLoader
import com.alara.core.common.formatEpochMs
import com.alara.core.data.VehicleRepository
import com.alara.core.model.Account
import com.alara.core.model.CachedVehicle
import com.alara.core.model.BatteryCalibration
import com.alara.core.model.CalibrationSession
import com.alara.core.model.CapacityUnit
import com.alara.core.model.computeBatteryCalibration
import com.alara.core.model.LocalTrip
import com.alara.core.model.RefuelEvent
import com.alara.core.model.VehicleSnapshot
import com.alara.core.model.VehicleSpec
import com.alara.core.model.VehicleState
import com.alara.core.model.burnsFuel
import com.alara.core.model.chargeCurve
import com.alara.core.model.dailyDistances
import com.alara.core.model.detectTrips
import com.alara.core.model.distanceSince
import com.alara.core.model.estimatedConsumptionPer100Km
import com.alara.core.model.refuelEvents
import com.alara.core.model.resolveCapacity
import com.alara.core.model.tripJournal
import com.alara.core.ui.components.CardNote
import com.alara.core.ui.components.ChargeCurveChart
import com.alara.core.ui.components.Footnote
import com.alara.core.ui.components.Hairline
import com.alara.core.ui.components.HeroPanel
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.alara.app.data.ElectricityTariffStore
import com.alara.app.data.EvImpactPrefs
import com.alara.app.data.EvImpactSettings
import com.alara.app.data.ExchangeRateService
import com.alara.app.data.SessionCostEntry
import com.alara.app.data.SessionCostStore
import com.alara.core.model.AppCurrency
import com.alara.core.model.ComparisonFuel
import com.alara.core.model.DistanceUnit
import com.alara.core.model.EvImpactCalculator
import com.alara.core.model.VehicleCapacity
import com.alara.core.ui.components.MicroLabel
import com.alara.core.ui.theme.LocalAppCurrency
import com.alara.core.ui.theme.LocalDistanceUnit
import com.alara.core.ui.components.ScreenTitle
import com.alara.core.ui.components.ScrollToTopButton
import com.alara.core.ui.components.Stat
import com.alara.core.ui.components.StatStrip
import com.alara.core.ui.components.StatusTone
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Numbers for the selected car. "Driving data" is rebuilt from the local odometer
 * snapshots (the public API has no trip/statistics endpoints) — history starts when the
 * car was first seen by Alara, so it is not a full 30-day/1-year picture yet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetricsScreen(
    repository: VehicleRepository,
    imageLoader: ImageLoader,
) {
    val accounts by repository.accounts.collectAsState(initial = emptyList())
    val selectedVin by repository.lastVehicleVin.collectAsState(initial = null)
    val allCache by repository.vehicleCache.collectAsState(initial = emptyMap())
    val allHistory by repository.allHistory.collectAsState(initial = emptyMap())
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var showFleet by remember { mutableStateOf(false) }
    // Shared by the car and fleet lists so one button serves whichever is on screen.
    val listState = rememberLazyListState()

    val allVins = remember(accounts) { accounts.flatMap { it.vehicleVins }.distinct() }
    val vin = selectedVin
    val account = accounts.find { vin != null && vin in it.vehicleVins }
    val cached by remember(vin) {
        if (vin != null) repository.cachedVehicle(vin) else kotlinx.coroutines.flow.flowOf(null)
    }.collectAsState(initial = null)
    val history by remember(vin) {
        if (vin != null) repository.historyFor(vin) else kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    val spec by remember(vin) {
        if (vin != null) repository.specFor(vin) else kotlinx.coroutines.flow.flowOf(VehicleSpec())
    }.collectAsState(initial = VehicleSpec())
    val allSpecs by remember(allVins) {
        if (allVins.isEmpty()) {
            kotlinx.coroutines.flow.flowOf(emptyMap<String, VehicleSpec>())
        } else {
            kotlinx.coroutines.flow.combine(allVins.map { v -> repository.specFor(v) }) { specs ->
                allVins.mapIndexed { i, v -> v to specs[i] }.toMap()
            }
        }
    }.collectAsState(initial = emptyMap())
    val onSelectVin: (String) -> Unit = { targetVin ->
        showFleet = false
        scope.launch { repository.setLastVehicleVin(targetVin) }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            ScreenTitle(
                title = "Metrics",
                caption = if (showFleet) "Fleet overview (${allVins.size} cars)" else "Local odometer history",
                trailing = if (allVins.size > 1) {
                    {
                        FilterChip(
                            selected = showFleet,
                            onClick = { showFleet = !showFleet },
                            label = { Text(if (showFleet) "Single car" else "Fleet") },
                            leadingIcon = {
                                Icon(AppIcons.DirectionsCar, contentDescription = null, Modifier.size(16.dp))
                            },
                        )
                    }
                } else null,
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                if (refreshing) return@PullToRefreshBox
                refreshing = true
                scope.launch {
                    try {
                        if (showFleet) {
                            repository.refreshAll()
                        } else if (vin != null && account != null) {
                            repository.refreshVehicle(account, vin)
                        }
                    } finally {
                        refreshing = false
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // Raised above the list so the button stays legible over a card scrolled under it.
            ScrollToTopButton(
                listState = listState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(1f),
            )
            if (showFleet && allVins.size > 1) {
                FleetMetricsList(
                    accounts = accounts,
                    allCache = allCache,
                    allHistory = allHistory,
                    allSpecs = allSpecs,
                    onSelectVin = onSelectVin,
                    state = listState,
                )
                return@PullToRefreshBox
            }
            if (vin == null || account == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "No car selected.\nPick a car in the Garage tab first.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                return@PullToRefreshBox
            }
            val distUnit = LocalDistanceUnit.current
            val context = LocalContext.current
            var savedPlaces by remember { mutableStateOf<List<SavedPlace>>(emptyList()) }
            LaunchedEffect(Unit) { savedPlaces = SavedPlacesStore.load(context) }

            // Trip detection & efficiency analytics from odometer snapshots.
            val vehicleState = cached?.state
            val modelName = vehicleState?.name
            val tripModelHint = remember(modelName, account?.label) {
                listOfNotNull(modelName, account?.label?.takeIf { it.isNotBlank() }).joinToString(" ")
            }
            val burnsFuel = vehicleState?.burnsFuel ?: false
            val tripCapacity = remember(tripModelHint, burnsFuel, spec.tankCapacityLitres, spec.trim, spec.engine) {
                resolveCapacity(tripModelHint, spec.tankCapacityLitres, burnsFuel, trim = spec.trim, engine = spec.engine)
            }
            val isElectricHint = !burnsFuel
            val detectedTrips = remember(history, tripCapacity, isElectricHint) {
                history.detectTrips(
                    capacityUnits = tripCapacity?.value,
                    isElectricHint = isElectricHint,
                )
            }
            val overallConsumption = remember(history, tripCapacity) {
                tripCapacity?.let { history.estimatedConsumptionPer100Km(it) }
            }
            // Fuel burned, fuel type and actual spend for the ICE emissions card.
            val iceFuelStats = remember(history, tripCapacity, spec, vehicleState, vin) {
                val defaultPricePerLitre = spec.energyPricePerUnit
                val sessionCosts = SessionCostStore.loadForVin(context, vin)
                val tankLitres = tripCapacity?.takeIf { it.unit == CapacityUnit.Litres }?.value
                var liters = 0.0
                var spendTotal = 0.0
                var anyPriced = false
                for (ev in history.refuelEvents(maxEvents = 50).filter { !it.isElectric }) {
                    val entry = SessionCostStore.findForEvent(
                        sessionCosts, ev.sessionKey, ev.startTs, ev.ts, isElectric = false,
                    )
                    val units = entry?.actualUnits
                        ?: tankLitres?.let { it * (ev.deltaPercent / 100.0) }
                        ?: continue
                    liters += units
                    val cost = when {
                        entry != null -> units * entry.pricePerUnit * entry.rateToHome
                        defaultPricePerLitre != null -> units * defaultPricePerLitre
                        else -> null
                    }
                    if (cost != null) {
                        spendTotal += cost
                        anyPriced = true
                    }
                }
                // Škoda diesels are badged TDI in the owner-entered engine/trim text.
                val isDiesel = listOfNotNull(spec.engine, spec.trim, vehicleState?.name)
                    .joinToString(" ")
                    .lowercase()
                    .contains("tdi")
                IceFuelStats(
                    fuelLiters = liters,
                    isDiesel = isDiesel,
                    fuelSpendHome = if (anyPriced) spendTotal else null,
                )
            }

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(top = 6.dp, bottom = 164.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "car-$vin") {
                    MetricsHero(
                        cached = cached,
                        accountLabel = account.label,
                        vin = vin,
                        imageLoader = imageLoader,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                val stats = metricsStats(cached?.state, distUnit)
                if (stats.isNotEmpty()) {
                    item(key = "stats-$vin") {
                        StatStrip(stats, Modifier.padding(horizontal = 16.dp))
                    }
                }
                item(key = "driving-$vin") {
                    DrivingDataCard(
                        history = history,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                item(key = "heatmap-$vin") {
                    DrivingHeatmapCard(
                        history = history,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                item(key = "refuels-$vin") {
                    RefuelCostCard(
                        vin = vin,
                        history = history,
                        spec = spec,
                        vehicle = cached?.state,
                        accountLabel = account?.label.orEmpty(),
                        onSavePrice = { price ->
                            scope.launch {
                                repository.updateSpec(vin, spec.copy(energyPricePerUnit = price))
                            }
                        },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                if (detectedTrips.any { it.consumptionPer100Km != null }) {
                    item(key = "efficiency-$vin") {
                        EfficiencyTrendsCard(
                            trips = detectedTrips,
                            isElectric = isElectricHint,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
                if (detectedTrips.isNotEmpty()) {
                    item(key = "recent-trips-$vin") {
                        RecentTripsCard(
                            trips = detectedTrips,
                            savedPlaces = savedPlaces,
                            unitPrice = spec.energyPricePerUnit,
                            overallAvgConsumption = overallConsumption,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
                val isEvOrPhev = cached?.state?.let { v ->
                    v.charging != null ||
                        v.fuelStatus?.primaryEngine?.engineType == "ELECTRIC" ||
                        v.fuelStatus?.secondaryEngine?.engineType == "ELECTRIC" ||
                        v.fuelStatus?.carType?.contains("ELECTRIC", ignoreCase = true) == true ||
                        v.fuelStatus?.carType?.contains("HYBRID", ignoreCase = true) == true
                } == true
                item(key = "gamification-$vin") {
                    val serviceCount by androidx.compose.runtime.produceState(0, vin) {
                        value = ServiceLogStore.loadAll(context).count { it.vin == vin }
                    }
                    val fleetCarCount = remember(accounts) {
                        accounts.flatMap { it.vehicleVins }.distinct().size.coerceAtLeast(1)
                    }
                    val gamificationSummary = remember(
                        detectedTrips,
                        history,
                        isEvOrPhev,
                        overallConsumption,
                        fleetCarCount,
                        serviceCount,
                    ) {
                        val firstTs = history.firstOrNull()?.ts ?: System.currentTimeMillis()
                        val trackedKm = history.distanceSince(firstTs)
                        val events = history.refuelEvents()
                        val electricEvents = events.filter { it.isElectric }
                        val tariff = com.alara.app.data.ElectricityTariffStore.load(context)
                        val offPeakCount = if (tariff.enabled) {
                            electricEvents.count { tariff.isOffPeak(it.startTs) }
                        } else {
                            0
                        }
                        val usableKwh = tripCapacity?.takeIf { it.unit == CapacityUnit.KWh }?.value ?: 32.3
                        val co2Saved = if (isEvOrPhev && electricEvents.isNotEmpty()) {
                            val totalKwh = electricEvents.sumOf {
                                it.integratedKwh ?: (it.deltaPercent / 100.0) * usableKwh
                            }
                            (totalKwh * 0.45).coerceAtLeast(0.0)
                        } else {
                            0.0
                        }
                        com.alara.core.model.GamificationCalculator.compute(
                            trips = detectedTrips,
                            isElectric = isEvOrPhev,
                            overallAvgConsumption = overallConsumption,
                            totalTrackedKm = trackedKm,
                            co2SavedKg = co2Saved,
                            offPeakSessionCount = offPeakCount,
                            totalElectricSessionCount = electricEvents.size,
                            serviceLogCount = serviceCount,
                            fleetCarCount = fleetCarCount,
                        )
                    }
                    GamificationCard(
                        summary = gamificationSummary,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                if (isEvOrPhev) {
                    item(key = "ev-impact-$vin") {
                        EvImpactCard(
                            vin = vin,
                            history = history,
                            spec = spec,
                            vehicle = cached?.state,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
                if (!isEvOrPhev && iceFuelStats.fuelLiters > 0.0) {
                    item(key = "ice-impact-$vin") {
                        IceImpactCard(
                            fuelLiters = iceFuelStats.fuelLiters,
                            isDiesel = iceFuelStats.isDiesel,
                            fuelSpendHome = iceFuelStats.fuelSpendHome,
                            vehicle = cached?.state,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
                item {
                    Footnote(
                        "Snapshot taken ${cached?.state?.fetchedAtEpochMs?.let { formatEpochMs(it, "d MMM HH:mm") } ?: "—"}",
                        divider = false,
                        modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 26.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricsHero(
    cached: com.alara.core.model.CachedVehicle?,
    accountLabel: String,
    vin: String,
    imageLoader: ImageLoader,
    modifier: Modifier = Modifier,
) {
    val vehicle = cached?.state
    val charging = vehicle?.charging
    val pills = buildList {
        charging?.state?.let {
            add(sentenceCase(it) to if (it.equals("CHARGING", true)) StatusTone.Active else StatusTone.Idle)
        }
        vehicle?.fuelStatus?.carType?.let { add(pretty(it) to StatusTone.Neutral) }
    }
    HeroPanel(
        eyebrow = "Selected car",
        title = accountLabel.ifBlank { vehicle?.name ?: vin },
        subtitle = vehicle?.name?.takeIf { it != accountLabel },
        meta = listOfNotNull(vehicle?.licensePlate, vin),
        pills = pills,
        renderUrl = vehicle?.renderUrl,
        imageLoader = imageLoader,
        modifier = modifier,
    )
}

/** Range / mileage / charge-or-fuel — the three numbers that fit one strip. */
private fun metricsStats(
    vehicle: com.alara.core.model.VehicleState?,
    distUnit: DistanceUnit,
): List<Stat> {
    val out = mutableListOf<Stat>()
    val fuel = vehicle?.fuelStatus
    val engine = fuel?.primaryEngine ?: fuel?.secondaryEngine
    val electric = engine?.engineType == "ELECTRIC"
    fuel?.totalRangeInKm?.let { out += Stat("Range", "${distUnit.convert(it).roundToInt()}", distUnit.shortUnit) }
    vehicle?.odometer?.mileageInKm?.let { out += Stat("Mileage", "${distUnit.convert(it.toDouble()).roundToInt()}", distUnit.shortUnit) }
    val pct = engine?.let { if (electric) it.stateOfChargeInPercent else it.fuelLevelInPercent }
    pct?.let { out += Stat(if (electric) "Battery" else "Fuel", "${it.roundToInt()}", "%") }
    return out
}

@Composable
private fun MetricSection(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, Modifier.height(16.dp), tint = scheme.primary)
                Spacer(Modifier.width(8.dp))
                MicroLabel(title)
            }
            Spacer(Modifier.height(12.dp))
            Hairline()
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
private fun ChargingFigure(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    alignment: Alignment.Horizontal = Alignment.Start,
) {
    Column(modifier, horizontalAlignment = alignment) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        MicroLabel(label)
    }
}

/** Local "driving data": km per day (last 7 days) plus weekly/monthly totals. */
@Composable
private fun DrivingDataCard(
    history: List<VehicleSnapshot>,
    modifier: Modifier = Modifier,
) {
    val (last7, last7Total, last30Total, activeDays, activeDays30) = remember(history) {
        val now = System.currentTimeMillis()
        val today = LocalDate.now()
        val daily = history.dailyDistances()
        val week = (0..6).map { offset ->
            val day = today.minusDays((6 - offset).toLong())
            day to (daily.lastOrNull { it.day == day }?.km ?: 0.0)
        }
        val cutoff30 = today.minusDays(30)
        val active30 = daily.count { it.km > 0 && !it.day.isBefore(cutoff30) }
        DrivingMetricsSummary(
            last7 = week,
            last7Total = week.sumOf { it.second },
            last30Total = history.distanceSince(now - 30L * 24 * 60 * 60 * 1000),
            activeDays = daily.count { it.km > 0 },
            activeDays30 = active30,
        )
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Route, null, Modifier.height(16.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                MicroLabel("Driving data")
            }
            Spacer(Modifier.height(12.dp))
            Hairline()
            Spacer(Modifier.height(8.dp))

            if (history.isEmpty()) {
                CardNote(
                    "No local history yet. Snapshots are recorded on every refresh — the API has " +
                        "no trip endpoints, so stats start from the first time Alara saw this car.",
                    Modifier.padding(top = 8.dp),
                )
                return@Column
            }

            val distUnit = LocalDistanceUnit.current
            StatStrip(
                stats = listOf(
                    Stat("7 days", "${distUnit.convert(last7Total).roundToInt()}", distUnit.shortUnit),
                    Stat("30 days", "${distUnit.convert(last30Total).roundToInt()}", distUnit.shortUnit),
                    Stat("Active days", "$activeDays", null),
                ),
                modifier = Modifier.padding(top = 10.dp),
                bordered = false,
            )

            if (last7Total <= 0.0) {
                CardNote("No distance recorded in the last 7 days.", Modifier.padding(top = 14.dp))
            } else {
                WeekBars(last7, Modifier.padding(top = 14.dp))
            }

            Spacer(Modifier.height(18.dp))
            CardNote(
                if (activeDays30 > 0) {
                    "Average ${distUnit.formatDistance(last30Total / activeDays30)} per active day (30d)"
                } else {
                    "Average ${distUnit.formatDistance(0)} per day"
                },
            )
            Spacer(Modifier.height(6.dp))
            CardNote(
                "Tracked since ${formatEpochMs(history.first().ts, "d MMM yyyy")} · " +
                    "${history.size} ${if (history.size == 1) "snapshot" else "snapshots"} · " +
                    "rebuilt locally from odometer readings",
            )
        }
    }
}

private data class DrivingMetricsSummary(
    val last7: List<Pair<LocalDate, Double>>,
    val last7Total: Double,
    val last30Total: Double,
    val activeDays: Int,
    val activeDays30: Int,
)

/** Seven bars, tallest = busiest day, a faded track behind each one. */
@Composable
private fun WeekBars(days: List<Pair<LocalDate, Double>>, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val maxKm = (days.maxOfOrNull { it.second } ?: 0.0).coerceAtLeast(1.0)
    Row(
        modifier = modifier.fillMaxWidth().height(108.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        days.forEach { (day, km) ->
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    if (km > 0) km.roundToInt().toString() else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .width(24.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(scheme.surfaceContainerHighest),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    if (km > 0.0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight((km / maxKm).toFloat().coerceIn(0.06f, 1f))
                                .clip(RoundedCornerShape(9.dp))
                                .background(scheme.primary),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                MicroLabel(day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(2))
            }
        }
    }
}

/** 5-week (35-day) calendar heatmap of daily km driven, GitHub-style in Skoda mint/emerald. */
@Composable
private fun DrivingHeatmapCard(
    history: List<VehicleSnapshot>,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val (days, maxKm) = remember(history) {
        val today = LocalDate.now()
        val byDay = history.dailyDistances().associate { it.day to it.km }
        val list = (34 downTo 0).map { offset ->
            val d = today.minusDays(offset.toLong())
            d to (byDay[d] ?: 0.0)
        }
        list to (list.maxOfOrNull { it.second } ?: 0.0).coerceAtLeast(1.0)
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.CalendarMonth, null, Modifier.size(16.dp), tint = scheme.primary)
                Spacer(Modifier.width(8.dp))
                MicroLabel("35-day activity heatmap")
            }
            Spacer(Modifier.height(12.dp))
            Hairline()
            Spacer(Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                days.chunked(7).forEach { week ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        week.forEach { (_, km) ->
                            val intensity = if (km <= 0.0) 0f else (km / maxKm).toFloat().coerceIn(0.22f, 1f)
                            val cellColor = if (intensity == 0f) {
                                scheme.surfaceContainerHighest
                            } else {
                                scheme.primary.copy(alpha = intensity)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1.35f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(cellColor),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MicroLabel("5 weeks ago")
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MicroLabel("Less")
                    listOf(0f, 0.30f, 0.62f, 1f).forEach { alpha ->
                        Box(
                            Modifier
                                .size(10.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    if (alpha == 0f) scheme.surfaceContainerHighest else scheme.primary.copy(alpha = alpha),
                                ),
                        )
                    }
                    MicroLabel("More")
                }
                MicroLabel("Today")
            }
            val last30 = remember(days) { days.takeLast(30) }
            val cumulative = remember(last30) {
                var sum = 0.0
                last30.map { (_, km) ->
                    sum += km
                    sum
                }
            }
            val total30Km = cumulative.lastOrNull() ?: 0.0
            if (total30Km > 0.0) {
                Spacer(Modifier.height(14.dp))
                Hairline()
                Spacer(Modifier.height(12.dp))
                val distUnit = LocalDistanceUnit.current
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MicroLabel("30-day cumulative trend")
                    Text(
                        distUnit.formatDistance(total30Km),
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.primary,
                    )
                }
                Spacer(Modifier.height(8.dp))
                val lineColor = scheme.primary
                val fillTop = scheme.primary.copy(alpha = 0.28f)
                val fillBottom = scheme.primary.copy(alpha = 0.0f)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    val maxVal = total30Km.coerceAtLeast(1.0)
                    val stepX = if (cumulative.size > 1) size.width / (cumulative.size - 1) else size.width
                    val topPad = 4.dp.toPx()
                    val usableH = (size.height - topPad * 2).coerceAtLeast(1f)
                    val linePath = Path()
                    val fillPath = Path()
                    cumulative.forEachIndexed { i, v ->
                        val x = i * stepX
                        val y = size.height - topPad - ((v / maxVal).toFloat() * usableH)
                        if (i == 0) {
                            linePath.moveTo(x, y)
                            fillPath.moveTo(x, size.height)
                            fillPath.lineTo(x, y)
                        } else {
                            linePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(size.width, size.height)
                    fillPath.close()
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(listOf(fillTop, fillBottom)),
                    )
                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
        }
    }
}

/** Automatic refuel / recharge session log & local cost/100 km estimate. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RefuelCostCard(
    vin: String,
    history: List<VehicleSnapshot>,
    spec: VehicleSpec,
    vehicle: VehicleState?,
    accountLabel: String,
    onSavePrice: (Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val distUnit = LocalDistanceUnit.current
    val homeCurrency = LocalAppCurrency.current
    var showPriceDialog by remember { mutableStateOf(false) }
    var selectedEvent by remember { mutableStateOf<RefuelEvent?>(null) }
    var showAllSessions by remember { mutableStateOf(false) }
    var sessionCosts by remember(vin) { mutableStateOf(SessionCostStore.loadForVin(context, vin)) }
    var tariffConfig by remember { mutableStateOf(ElectricityTariffStore.load(context)) }

    val model = vehicle?.name
    val modelHint = remember(model, accountLabel) {
        listOfNotNull(model, accountLabel.takeIf { it.isNotBlank() }).joinToString(" ")
    }
    val displayModel = accountLabel.takeIf { it.isNotBlank() } ?: model ?: "this model"
    val burnsFuel = vehicle?.burnsFuel ?: false
    val capacity = remember(modelHint, burnsFuel, spec.tankCapacityLitres, spec.trim, spec.engine) {
        resolveCapacity(modelHint, spec.tankCapacityLitres, burnsFuel, trim = spec.trim, engine = spec.engine)
    }
    val events = remember(history) { history.refuelEvents(maxEvents = 50) }
    // Dual-tariff pricing only applies to cars that can charge: a known battery capacity (EV)
    // or at least one recorded electric session (PHEV).
    val tariffApplicable = capacity?.unit == CapacityUnit.KWh || events.any { it.isElectric }
    // Electric sessions without a manual cost entry are priced with the tariff rate for their
    // time window, falling back to the flat default price.
    val regionalFuelPrice = remember(homeCurrency, vehicle, spec) {
        val modelHint = listOfNotNull(spec.engine, spec.trim, vehicle?.name).joinToString(" ")
        val fuel = if (modelHint.contains("tdi", ignoreCase = true)) {
            com.alara.core.model.ComparisonFuel.Diesel
        } else {
            com.alara.core.model.ComparisonFuel.Petrol
        }
        com.alara.core.model.EvImpactCalculator.defaultFuelPricePerLiter(homeCurrency, fuel)
    }
    fun defaultPriceFor(ev: RefuelEvent): Double? {
        if (ev.isElectric && sessionCosts[ev.sessionKey] == null) {
            return tariffConfig.effectivePriceForSession(ev.startTs, ev.ts) ?: spec.energyPricePerUnit
        }
        return spec.energyPricePerUnit ?: if (!ev.isElectric) regionalFuelPrice else null
    }
    fun isOffPeakSession(ev: RefuelEvent): Boolean =
        tariffConfig.enabled && ev.isElectric && tariffConfig.isOffPeak((ev.startTs + ev.ts) / 2)
    val calibration = remember(events, sessionCosts, capacity) {
        val calSessions = events.mapNotNull { ev ->
            if (!ev.isElectric) return@mapNotNull null
            val entry = SessionCostStore.findForEvent(sessionCosts, ev.sessionKey, ev.startTs, ev.ts, ev.isElectric)
            val manual = entry?.actualUnits
            val units = manual ?: ev.integratedKwh ?: return@mapNotNull null
            CalibrationSession(
                deltaPercent = ev.deltaPercent,
                toPercent = ev.toPercent,
                actualUnits = units,
                acWasActive = entry?.acWasActiveOverride ?: ev.acWasActive,
                chargeType = ev.chargeType,
                isManual = manual != null,
                outsideTempC = ev.avgOutsideTempC,
                ts = ev.ts,
            )
        }
        val calResetMs = context.getSharedPreferences("session_costs_v1", android.content.Context.MODE_PRIVATE)
            .getLong("cal_reset_$vin", 0L)
        computeBatteryCalibration(
            sessions = calSessions,
            factoryUsableKwh = capacity?.takeIf { it.unit == CapacityUnit.KWh }?.value,
            resetAfterEpochMs = calResetMs,
        )
    }
    val consumption = remember(history, capacity) {
        capacity?.let { history.estimatedConsumptionPer100Km(it) }
    }
    val nominalHint = if (spec.tankCapacityLitres == null) {
        capacity?.let { "the nominal ${it.label} for $displayModel" }
    } else null
    val missingSetupNote = when {
        capacity == null ->
            "Add the tank or battery capacity under Car → Info (i) to unlock automatic cost estimates."
        spec.energyPricePerUnit == null && nominalHint != null ->
            "Estimating with $nominalHint — tap Set price to unlock cost / ${distUnit.perHundredLabel}."
        spec.energyPricePerUnit == null ->
            "Tap Set price to unlock automatic cost / ${distUnit.perHundredLabel} estimates."
        nominalHint != null ->
            "Estimating with $nominalHint — change it under Car → Info (i)."
        else -> null
    }
    val cutoff30d = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
    val last30Km = remember(history) { history.distanceSince(cutoff30d) }
    val recent30Events = remember(events) { events.filter { it.ts >= cutoff30d } }
    // Sum actual 30d spend from per-session overrides (converted with frozen rates), falling back to calibrated/default estimate.
    val (sessionSpend30d, sessionUnits30d) = remember(recent30Events, sessionCosts, capacity, calibration, spec.energyPricePerUnit, tariffConfig) {
        var totalCost = 0.0
        var totalUnits = 0.0
        var anyPriced = false
        for (ev in recent30Events) {
            val entry = SessionCostStore.findForEvent(sessionCosts, ev.sessionKey, ev.startTs, ev.ts, ev.isElectric)
            val per100 = if (ev.isElectric) {
                calibration.wallKwhPer100For(ev.chargeType) ?: capacity?.value
            } else {
                capacity?.value
            }
            val units = entry?.actualUnits ?: per100?.let { it * (ev.deltaPercent / 100.0) } ?: continue
            val homeCost = when {
                entry != null -> units * entry.pricePerUnit * entry.rateToHome
                else -> {
                    val price = if (ev.isElectric) {
                        tariffConfig.effectivePriceForSession(ev.startTs, ev.ts) ?: spec.energyPricePerUnit
                    } else {
                        spec.energyPricePerUnit ?: regionalFuelPrice
                    }
                    if (price != null) units * price else null
                }
            } ?: continue
            totalCost += homeCost
            totalUnits += units
            anyPriced = true
        }
        (if (anyPriced) totalCost else null) to totalUnits
    }
    val effectiveUnitPrice = when {
        sessionSpend30d != null && sessionUnits30d > 0.0 -> sessionSpend30d / sessionUnits30d
        else -> spec.energyPricePerUnit
    }
    val costPer100 = if (consumption != null && effectiveUnitPrice != null) {
        consumption * effectiveUnitPrice
    } else null
    val monthlySpend = sessionSpend30d ?: if (costPer100 != null && last30Km > 0) {
        costPer100 * (last30Km / 100.0)
    } else null
    // Total saved by charging on the off-peak rate instead of the peak rate, across recorded
    // electric sessions. Sessions with a manual cost entry are skipped — their price overrides
    // the tariff, so no tariff saving is attributed to them.
    val (offPeakSavingsTotal, offPeakSessionCount) = remember(events, sessionCosts, capacity, calibration, tariffConfig) {
        var total = 0.0
        var count = 0
        if (tariffConfig.enabled) {
            for (ev in events) {
                if (!ev.isElectric) continue
                if (SessionCostStore.findForEvent(sessionCosts, ev.sessionKey, ev.startTs, ev.ts, ev.isElectric) != null) continue
                val per100 = calibration.wallKwhPer100For(ev.chargeType) ?: capacity?.value
                val units = per100?.let { it * (ev.deltaPercent / 100.0) } ?: continue
                val saved = tariffConfig.offPeakSavings(units, ev.startTs, ev.ts)
                if (saved > 0.0) {
                    total += saved
                    count += 1
                }
            }
        }
        total to count
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.LocalGasStation, null, Modifier.size(16.dp), tint = scheme.primary)
                Spacer(Modifier.width(8.dp))
                MicroLabel("Refuels, charges & cost", modifier = Modifier.weight(1f))
                TextButton(
                    onClick = { showPriceDialog = true },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text(
                        if (spec.energyPricePerUnit == null) {
                            "Set price"
                        } else {
                            "${homeCurrency.format(spec.energyPricePerUnit!!, decimals = 2)}/${if (burnsFuel) "l" else "kWh"}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Hairline()
            Spacer(Modifier.height(10.dp))

            if (consumption != null || monthlySpend != null) {
                val unitShort = if (capacity?.unit == CapacityUnit.KWh) "kWh" else "l"
                val per100Compact = "100${distUnit.shortUnit}"
                val stats = buildList {
                    consumption?.let {
                        add(Stat("$unitShort/$per100Compact", String.format(Locale.ROOT, "%.1f", distUnit.convertPer100(it)), null))
                    }
                    costPer100?.let {
                        add(Stat("Cost/$per100Compact", homeCurrency.format(distUnit.convertPer100(it), 0), null))
                    }
                    monthlySpend?.let {
                        add(Stat("30d spend", homeCurrency.format(it, 0), null))
                    }
                }
                StatStrip(stats, bordered = false)
                Spacer(Modifier.height(10.dp))
                Hairline()
                Spacer(Modifier.height(8.dp))
            } else if (missingSetupNote != null) {
                CardNote(missingSetupNote)
                Spacer(Modifier.height(10.dp))
            }

            if (events.isEmpty()) {
                CardNote("No refuel or charge sessions detected yet. Upward jumps of ≥ 8% are logged automatically.")
            } else {
                val visibleEvents = events.take(4)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    visibleEvents.forEach { ev ->
                        RefuelEventRow(
                            ev = ev,
                            capacity = capacity,
                            costEntry = sessionCosts[ev.sessionKey],
                            defaultPrice = defaultPriceFor(ev),
                            offPeak = isOffPeakSession(ev),
                            homeCurrency = homeCurrency,
                            distUnit = distUnit,
                            onClick = { selectedEvent = ev },
                        )
                    }
                }
                if (events.size > 4) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = { showAllSessions = true },
                        modifier = Modifier.align(Alignment.End),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) {
                        Text("View all (${events.size})")
                        Icon(AppIcons.ChevronRight, null, Modifier.size(16.dp))
                    }
                }
            }
            if (offPeakSavingsTotal > 0.0) {
                Spacer(Modifier.height(12.dp))
                Hairline()
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Off-peak tariff saved ${homeCurrency.format(offPeakSavingsTotal, 0)} " +
                        "across $offPeakSessionCount night/weekend ${if (offPeakSessionCount == 1) "charge" else "charges"}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = scheme.primary,
                )
            }
        }
    }

    // Full-screen list when user taps "View all"
    if (showAllSessions) {
        Dialog(
            onDismissRequest = { showAllSessions = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Scaffold(
                topBar = {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("All charges & refuels", style = MaterialTheme.typography.titleLarge)
                            MicroLabel("${events.size} sessions · tap any to inspect or edit cost")
                        }
                        IconButton(onClick = { showAllSessions = false }) {
                            Icon(AppIcons.Close, contentDescription = "Close")
                        }
                    }
                },
            ) { innerPad ->
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPad),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(events.size) { idx ->
                        val ev = events[idx]
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
                            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.6f)),
                        ) {
                            Box(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                                RefuelEventRow(
                                    ev = ev,
                                    capacity = capacity,
                                    costEntry = sessionCosts[ev.sessionKey],
                                    defaultPrice = defaultPriceFor(ev),
                                    offPeak = isOffPeakSession(ev),
                                    homeCurrency = homeCurrency,
                                    distUnit = distUnit,
                                    onClick = { selectedEvent = ev },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Clickable session detail & travel currency cost sheet
    selectedEvent?.let { ev ->
        val existing = SessionCostStore.findForEvent(sessionCosts, ev.sessionKey, ev.startTs, ev.ts, ev.isElectric)
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var pickedCurrency by remember(ev.sessionKey) {
            mutableStateOf(existing?.currency ?: homeCurrency)
        }
        var priceText by remember(ev.sessionKey) {
            val initial = existing?.pricePerUnit ?: spec.energyPricePerUnit
            mutableStateOf(initial?.let { String.format(Locale.ROOT, "%.2f", it) } ?: "")
        }
        var currencyMenuExpanded by remember { mutableStateOf(false) }
        var liveRate by remember(ev.sessionKey, pickedCurrency, homeCurrency) {
            mutableStateOf(
                if (existing != null && existing.currency == pickedCurrency && existing.homeCurrency == homeCurrency) {
                    existing.rateToHome
                } else {
                    ExchangeRateService.getCachedRate(context, pickedCurrency, homeCurrency)
                },
            )
        }
        LaunchedEffect(pickedCurrency, homeCurrency) {
            if (pickedCurrency != homeCurrency && (existing == null || existing.currency != pickedCurrency)) {
                liveRate = ExchangeRateService.getRate(context, pickedCurrency, homeCurrency)
            } else if (pickedCurrency == homeCurrency) {
                liveRate = 1.0
            }
        }

        val unitLabel = if (ev.isElectric) "kWh" else "l"
        val estimatedPer100 = if (ev.isElectric) {
            calibration.wallKwhPer100For(ev.chargeType) ?: capacity?.value
        } else {
            capacity?.value
        }
        val estimatedUnits = estimatedPer100?.let { it * (ev.deltaPercent / 100.0) }
        var acWasActive by remember(ev.sessionKey) {
            mutableStateOf(existing?.acWasActiveOverride ?: ev.acWasActive)
        }
        var unitsText by remember(ev.sessionKey) {
            val initial = existing?.actualUnits ?: estimatedUnits
            mutableStateOf(initial?.let { String.format(Locale.ROOT, "%.2f", it) } ?: "")
        }
        val effectiveUnits = unitsText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 } ?: estimatedUnits
        val parsedPrice = priceText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
        val totalLocal = if (effectiveUnits != null && parsedPrice != null) effectiveUnits * parsedPrice else null
        val totalHome = totalLocal?.let { it * liveRate }

        ModalBottomSheet(
            onDismissRequest = { selectedEvent = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(androidx.compose.foundation.rememberScrollState())
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    if (ev.isElectric) "Charging session" else "Refuel session",
                    style = MaterialTheme.typography.titleLarge,
                )
                val timeRange = if (ev.startTs != ev.ts) {
                    "${formatEpochMs(ev.startTs, "d MMM, HH:mm")} – ${formatEpochMs(ev.ts, "HH:mm")}"
                } else {
                    formatEpochMs(ev.ts, "d MMM yyyy, HH:mm")
                }
                MicroLabel(timeRange)
                Hairline()

                val summaryStats = buildList {
                    add(Stat("Added", "+${ev.deltaPercent.roundToInt()}", "%"))
                    add(Stat("Level", "${ev.fromPercent.roundToInt()}→${ev.toPercent.roundToInt()}", "%"))
                    estimatedUnits?.let {
                        add(Stat("Est. $unitLabel", String.format(Locale.ROOT, "%.1f", it), unitLabel))
                    }
                }
                StatStrip(summaryStats, bordered = false)

                ev.mileageKm?.let { odo ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Odometer", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                        Text(distUnit.formatDistance(odo), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    }
                }
                ev.kmSincePrevious?.let { since ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Since previous", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                        Text(distUnit.formatDistance(since), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    }
                }

                if (ev.isElectric) {
                    val curve = remember(ev.sessionKey, history, capacity) {
                        history.chargeCurve(
                            fromTs = ev.startTs,
                            toTs = ev.ts,
                            capacityKwh = capacity?.takeIf { it.unit == CapacityUnit.KWh }?.value,
                        )
                    }
                    if (curve.size >= 2) {
                        Hairline()
                        MicroLabel("Charging curve")
                        ChargeCurveChart(points = curve)
                        if (curve.any { it.powerEstimated }) {
                            CardNote(
                                "Power estimated as an average from the battery level change between our own " +
                                    "snapshots — this car doesn't report charging power.",
                            )
                        }
                    }
                }

                Hairline()
                MicroLabel("Session cost (saves exchange rate at charge time)")

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppOutlinedTextField(
                        value = unitsText,
                        onValueChange = { unitsText = it },
                        label = { Text("Actual $unitLabel") },
                        singleLine = true,
                        modifier = Modifier.weight(0.9f),
                    )
                    AppOutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text("Price / 1 $unitLabel") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Box {
                        OutlinedButton(onClick = { currencyMenuExpanded = true }) {
                            Text(pickedCurrency.code)
                            Icon(AppIcons.ArrowDropDown, contentDescription = null)
                        }
                        DropdownMenu(
                            expanded = currencyMenuExpanded,
                            onDismissRequest = { currencyMenuExpanded = false },
                        ) {
                            AppCurrency.entries.forEach { c ->
                                DropdownMenuItem(
                                    text = { Text("${c.code} · ${c.symbol}") },
                                    onClick = {
                                        currencyMenuExpanded = false
                                        pickedCurrency = c
                                    },
                                )
                            }
                        }
                    }
                }

                if (ev.isElectric) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                "AC / preconditioning was on",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                "Excluded from battery capacity calibration",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        androidx.compose.material3.Switch(
                            checked = acWasActive,
                            onCheckedChange = { acWasActive = it },
                        )
                    }
                }

                if (totalLocal != null) {
                    val costLine = if (pickedCurrency == homeCurrency) {
                        "Estimated total: ${homeCurrency.format(totalLocal, 2)}"
                    } else {
                        "Estimated total: ${pickedCurrency.format(totalLocal, 2)} ≈ ${homeCurrency.format(totalHome ?: totalLocal, 2)} (1 ${pickedCurrency.code} = ${String.format(Locale.ROOT, "%.2f", liveRate)} ${homeCurrency.code})"
                    }
                    Text(costLine, style = MaterialTheme.typography.bodySmall, color = scheme.primary)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = { selectedEvent = null }) { Text("Close") }
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        enabled = parsedPrice != null,
                        onClick = {
                            parsedPrice?.let { price ->
                                scope.launch {
                                    val rate = if (pickedCurrency == homeCurrency) 1.0 else ExchangeRateService.getRate(context, pickedCurrency, homeCurrency)
                                    sessionCosts = SessionCostStore.saveEntry(
                                        context = context,
                                        vin = vin,
                                        entry = SessionCostEntry(
                                            sessionKey = ev.sessionKey,
                                            pricePerUnit = price,
                                            currencyCode = pickedCurrency.code,
                                            homeCurrencyCode = homeCurrency.code,
                                            rateToHome = rate,
                                            actualUnits = unitsText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 },
                                            acWasActiveOverride = if (ev.isElectric) acWasActive else null,
                                        ),
                                    )
                                    selectedEvent = null
                                }
                            }
                        },
                    ) { Text("Save cost") }
                }
            }
        }
    }

    if (showPriceDialog) {
        val unit = if (burnsFuel) "L" else "kWh"
        var text by remember(spec.energyPricePerUnit) {
            mutableStateOf(spec.energyPricePerUnit?.let { String.format(Locale.ROOT, "%.2f", it) } ?: "")
        }
        val parsed = text.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
        // Dual-tariff state, re-initialized from the persisted config each time the sheet opens.
        var tariffEnabled by remember(tariffConfig) { mutableStateOf(tariffConfig.enabled) }
        var peakText by remember(tariffConfig) {
            mutableStateOf(tariffConfig.peakPricePerKwh?.let { String.format(Locale.ROOT, "%.2f", it) } ?: "")
        }
        var offPeakText by remember(tariffConfig) {
            mutableStateOf(tariffConfig.offPeakPricePerKwh?.let { String.format(Locale.ROOT, "%.2f", it) } ?: "")
        }
        var offPeakStart by remember(tariffConfig) { mutableStateOf(tariffConfig.offPeakStartHour) }
        var offPeakEnd by remember(tariffConfig) { mutableStateOf(tariffConfig.offPeakEndHour) }
        var weekendOffPeak by remember(tariffConfig) { mutableStateOf(tariffConfig.weekendAllDayOffPeak) }
        val peakParsed = peakText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
        val offPeakParsed = offPeakText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
        ModalBottomSheet(
            onDismissRequest = { showPriceDialog = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                    ) { focusManager.clearFocus() }
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        AppIcons.LocalGasStation,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        "Default price per 1 $unit",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                }
                Hairline()

                AppOutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Price per 1 $unit") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (tariffApplicable) {
                    Hairline()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                "Dual-tariff (Off-peak)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                "Cheaper rate for night & weekend charging",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = tariffEnabled,
                            onCheckedChange = {
                                focusManager.clearFocus()
                                tariffEnabled = it
                            },
                        )
                    }
                    if (tariffEnabled) {
                        AppOutlinedTextField(
                            value = peakText,
                            onValueChange = { peakText = it },
                            label = { Text("Peak rate (${homeCurrency.symbol}/kWh)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        AppOutlinedTextField(
                            value = offPeakText,
                            onValueChange = { offPeakText = it },
                            label = { Text("Off-peak rate (${homeCurrency.symbol}/kWh)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        MicroLabel("Off-peak window")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            HourStepper(
                                label = "Start",
                                hour = offPeakStart,
                                onHourChange = { offPeakStart = it },
                                modifier = Modifier.weight(1f),
                            )
                            HourStepper(
                                label = "End",
                                hour = offPeakEnd,
                                onHourChange = { offPeakEnd = it },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "All-day off-peak on weekends",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f).padding(end = 12.dp),
                            )
                            Switch(
                                checked = weekendOffPeak,
                                onCheckedChange = { weekendOffPeak = it },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { showPriceDialog = false },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            parsed?.let(onSavePrice)
                            if (tariffApplicable) {
                                val updated = tariffConfig.copy(
                                    enabled = tariffEnabled,
                                    peakPricePerKwh = peakParsed,
                                    offPeakPricePerKwh = offPeakParsed,
                                    offPeakStartHour = offPeakStart,
                                    offPeakEndHour = offPeakEnd,
                                    weekendAllDayOffPeak = weekendOffPeak,
                                )
                                tariffConfig = updated
                                ElectricityTariffStore.save(context, updated)
                            }
                            showPriceDialog = false
                        },
                        enabled = parsed != null || tariffApplicable,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Save")
                    }
                }
            }
        }
    }
}

@Composable
private fun RefuelEventRow(
    ev: RefuelEvent,
    capacity: VehicleCapacity?,
    costEntry: SessionCostEntry?,
    defaultPrice: Double?,
    homeCurrency: AppCurrency,
    distUnit: DistanceUnit,
    offPeak: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val estUnits = costEntry?.actualUnits ?: capacity?.value?.let { it * (ev.deltaPercent / 100.0) }
    val costText = when {
        costEntry != null && estUnits != null -> {
            val localTotal = estUnits * costEntry.pricePerUnit
            if (costEntry.currency == homeCurrency) {
                homeCurrency.format(localTotal, 2)
            } else {
                val homeTotal = localTotal * costEntry.rateToHome
                "${costEntry.currency.format(localTotal, 2)} (${homeCurrency.format(homeTotal, 2)})"
            }
        }
        defaultPrice != null && estUnits != null -> homeCurrency.format(estUnits * defaultPrice, 2)
        else -> null
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = if (ev.isElectric) {
                    "Charged +${ev.deltaPercent.roundToInt()}% (${ev.fromPercent.roundToInt()}% → ${ev.toPercent.roundToInt()}%)"
                } else {
                    "Refuelled +${ev.deltaPercent.roundToInt()}% (${ev.fromPercent.roundToInt()}% → ${ev.toPercent.roundToInt()}%)"
                },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            val sub = buildList {
                add(formatEpochMs(ev.ts, "d MMM, HH:mm"))
                ev.kmSincePrevious?.let { add("${distUnit.formatDistance(it)} since last") }
            }.joinToString(" · ")
            Text(sub, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            if (costText != null || offPeak) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    costText?.let { cost ->
                        Text(
                            cost,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = scheme.primary,
                        )
                    }
                    if (offPeak) {
                        Text(
                            "Off-peak",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = scheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(scheme.primary.copy(alpha = 0.12f))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
            }
        }
        ev.mileageKm?.let {
            MicroLabel(distUnit.formatDistance(it))
        }
        Spacer(Modifier.width(4.dp))
        Icon(
            AppIcons.ChevronRight,
            contentDescription = null,
            tint = scheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(16.dp),
        )
    }
}

/** Hour-of-day stepper (0..23, wraps past midnight) for the off-peak window in the price sheet. */
@Composable
private fun HourStepper(
    label: String,
    hour: Int,
    onHourChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        MicroLabel(label)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { onHourChange((hour + 23) % 24) },
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    AppIcons.Remove,
                    contentDescription = "$label one hour earlier",
                    modifier = Modifier.size(18.dp),
                    tint = scheme.onSurfaceVariant,
                )
            }
            Text(
                text = String.format(Locale.ROOT, "%02d:00", hour),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = { onHourChange((hour + 1) % 24) },
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    AppIcons.Add,
                    contentDescription = "$label one hour later",
                    modifier = Modifier.size(18.dp),
                    tint = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Local parking & trip journal rebuilt from parking-position changes between refreshes. */
@Composable
private fun TripJournalCard(
    history: List<VehicleSnapshot>,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val trips = remember(history) { history.tripJournal(maxTrips = 6) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Place, null, Modifier.size(16.dp), tint = scheme.primary)
                Spacer(Modifier.width(8.dp))
                MicroLabel("Recent trips & stops")
            }
            Spacer(Modifier.height(12.dp))
            Hairline()
            Spacer(Modifier.height(10.dp))

            if (trips.isEmpty()) {
                CardNote("Trips are logged automatically whenever the car parks at a new location (> 150 m away).")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    trips.forEach { trip ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                val routeTitle = when {
                                    !trip.fromAddress.isNullOrBlank() && !trip.toAddress.isNullOrBlank() ->
                                        "${trip.fromAddress} → ${trip.toAddress}"
                                    !trip.toAddress.isNullOrBlank() -> "Parked at ${trip.toAddress}"
                                    else -> "Trip recorded"
                                }
                                Text(
                                    text = routeTitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = formatEpochMs(trip.arrivedAtMs, "d MMM, HH:mm"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            trip.distanceKm?.let { km ->
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "$km km",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = scheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Fuel type tag shown next to each car in the fleet cost comparison. */
private enum class FleetFuelType(val label: String) {
    EV("EV"),
    PHEV("PHEV"),
    Petrol("Petrol"),
    Diesel("Diesel"),
}

/** Multi-car fleet comparison across all vehicles in the garage. */
@Composable
private fun FleetMetricsList(
    accounts: List<Account>,
    allCache: Map<String, CachedVehicle>,
    allHistory: Map<String, List<VehicleSnapshot>>,
    allSpecs: Map<String, VehicleSpec>,
    onSelectVin: (String) -> Unit,
    state: LazyListState,
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val distUnit = LocalDistanceUnit.current
    val homeCurrency = LocalAppCurrency.current

    // Service logs are loaded from disk (suspend) — fetch once for the fleet service-spend total.
    var serviceEntries by remember { mutableStateOf<List<ServiceEntry>>(emptyList()) }
    LaunchedEffect(Unit) { serviceEntries = ServiceLogStore.loadAll(context) }

    val tariffConfig = remember { ElectricityTariffStore.load(context) }
    val evSettings = remember { EvImpactPrefs.load(context) }

    val rows = remember(
        accounts, allCache, allHistory, allSpecs,
        serviceEntries, tariffConfig, evSettings, homeCurrency, distUnit,
    ) {
        val now = System.currentTimeMillis()
        val cutoff7 = now - 7L * 24 * 60 * 60 * 1000
        val cutoff30 = now - 30L * 24 * 60 * 60 * 1000
        val fleetVins = accounts.flatMap { it.vehicleVins }.toSet()
        val serviceSpendByVin = serviceEntries
            .filter { it.vin in fleetVins && it.cost != null }
            .groupBy { it.vin }
            .mapValues { (_, entries) -> entries.sumOf { it.cost ?: 0.0 } }

        // Grid CO₂ intensity for the fleet CO₂-saved total — same resolution order as EvImpactCard.
        val gridCo2 = when (evSettings.gridMode) {
            EvImpactSettings.MODE_SOLAR -> 0.0
            EvImpactSettings.MODE_EU -> 250.0
            EvImpactSettings.MODE_CUSTOM -> evSettings.customGridCo2GPerKwh
            else -> 250.0 // EU average fallback; live fetch is per-car in EvImpactCard
        }
        val comparisonFuel = if (evSettings.compareDiesel) ComparisonFuel.Diesel else ComparisonFuel.Petrol
        val fuelPrice = when (comparisonFuel) {
            ComparisonFuel.Petrol -> evSettings.petrolPriceOverride
                ?: EvImpactCalculator.defaultFuelPricePerLiter(homeCurrency, ComparisonFuel.Petrol)
            ComparisonFuel.Diesel -> evSettings.dieselPriceOverride
                ?: EvImpactCalculator.defaultFuelPricePerLiter(homeCurrency, ComparisonFuel.Diesel)
        }

        accounts.flatMap { acc ->
            acc.vehicleVins.map { vin ->
                val vehicleState = allCache[vin]?.state
                val hist = allHistory[vin].orEmpty()
                val spec = allSpecs[vin] ?: VehicleSpec()
                val name = acc.label.ifBlank { vehicleState?.name ?: vin }
                val km7 = hist.distanceSince(cutoff7)
                val km30 = hist.distanceSince(cutoff30)
                val rangeKm = vehicleState?.fuelStatus?.totalRangeInKm
                    ?: vehicleState?.charging?.batteryRangeInMeters?.let { it / 1000.0 }
                val engine = vehicleState?.fuelStatus?.primaryEngine
                    ?: vehicleState?.fuelStatus?.secondaryEngine
                val pct = engine?.let {
                    if (it.engineType == "ELECTRIC") it.stateOfChargeInPercent else it.fuelLevelInPercent
                } ?: vehicleState?.charging?.batterySocInPercent?.toDouble()

                // Lock status from the overall status map ("LOCKED" / "UNLOCKED").
                val lockedRaw = vehicleState?.status?.overall?.get("locked")
                val isLocked = when {
                    lockedRaw == null -> null
                    lockedRaw.equals("LOCKED", ignoreCase = true) ||
                        lockedRaw.equals("YES", ignoreCase = true) ||
                        lockedRaw.equals("true", ignoreCase = true) -> true
                    lockedRaw.equals("UNLOCKED", ignoreCase = true) ||
                        lockedRaw.equals("NO", ignoreCase = true) ||
                        lockedRaw.equals("false", ignoreCase = true) -> false
                    else -> null
                }
                val isCharging = vehicleState?.charging?.state
                    ?.equals("CHARGING", ignoreCase = true) == true
                val chargingSoc = vehicleState?.charging?.batterySocInPercent

                // Fuel type tag for the comparison card.
                val burnsFuel = vehicleState?.burnsFuel ?: false
                val fuelStatus = vehicleState?.fuelStatus
                val isPhev = fuelStatus?.carType?.contains("HYBRID", ignoreCase = true) == true ||
                    (fuelStatus?.primaryEngine?.engineType == "ELECTRIC" &&
                        fuelStatus.secondaryEngine?.engineType?.let { it != "ELECTRIC" } == true) ||
                    (fuelStatus?.secondaryEngine?.engineType == "ELECTRIC" &&
                        fuelStatus.primaryEngine?.engineType?.let { it != "ELECTRIC" } == true)
                val modelHint = listOfNotNull(spec.engine, spec.trim, vehicleState?.name)
                    .joinToString(" ")
                val isDiesel = modelHint.contains("tdi", ignoreCase = true)
                val fuelType = when {
                    isPhev -> FleetFuelType.PHEV
                    !burnsFuel -> FleetFuelType.EV
                    isDiesel -> FleetFuelType.Diesel
                    else -> FleetFuelType.Petrol
                }

                // Capacity + consumption for cost / 100 km.
                val capacity = resolveCapacity(
                    modelHint.ifBlank { name },
                    spec.tankCapacityLitres,
                    burnsFuel,
                    trim = spec.trim,
                    engine = spec.engine,
                )
                val consumption = capacity?.let { hist.estimatedConsumptionPer100Km(it) }
                val sessionCosts = SessionCostStore.loadForVin(context, vin)
                val events = hist.refuelEvents(maxEvents = 50)

                // Regional default fuel price for ICE cars without a manual price.
                val regionalFuelPrice = EvImpactCalculator.defaultFuelPricePerLiter(
                    homeCurrency,
                    if (isDiesel) ComparisonFuel.Diesel else ComparisonFuel.Petrol,
                )

                // 30-day spend: sum of per-session costs (manual entry or tariff/default price).
                val recent30Events = events.filter { it.ts >= cutoff30 }
                var spend30d = 0.0
                var anyPriced = false
                for (ev in recent30Events) {
                    val entry = SessionCostStore.findForEvent(
                        sessionCosts, ev.sessionKey, ev.startTs, ev.ts, ev.isElectric,
                    )
                    val units = entry?.actualUnits
                        ?: capacity?.value?.let { it * (ev.deltaPercent / 100.0) }
                        ?: continue
                    val homeCost = when {
                        entry != null -> units * entry.pricePerUnit * entry.rateToHome
                        ev.isElectric -> {
                            val price = tariffConfig.effectivePriceForSession(ev.startTs, ev.ts)
                                ?: spec.energyPricePerUnit
                            if (price != null) units * price else null
                        }
                        else -> {
                            val price = spec.energyPricePerUnit ?: regionalFuelPrice
                            units * price
                        }
                    } ?: continue
                    spend30d += homeCost
                    anyPriced = true
                }

                // Effective unit price for cost / 100 km: weighted average of 30d session
                // costs when available, otherwise the spec/default price.
                var totalUnits30 = 0.0
                for (ev in recent30Events) {
                    val entry = SessionCostStore.findForEvent(
                        sessionCosts, ev.sessionKey, ev.startTs, ev.ts, ev.isElectric,
                    )
                    val units = entry?.actualUnits
                        ?: capacity?.value?.let { it * (ev.deltaPercent / 100.0) }
                        ?: continue
                    totalUnits30 += units
                }
                val effectiveUnitPrice: Double? = when {
                    anyPriced && totalUnits30 > 0.0 -> spend30d / totalUnits30
                    else -> spec.energyPricePerUnit
                        ?: if (!burnsFuel) {
                            tariffConfig.effectivePriceForSession(now, now)
                                ?: defaultElectricityPricePerKwh(homeCurrency)
                        } else {
                            regionalFuelPrice
                        }
                }
                val costPer100Km = if (consumption != null && effectiveUnitPrice != null && effectiveUnitPrice > 0.0) {
                    consumption * effectiveUnitPrice
                } else {
                    null
                }

                // CO₂ saved for EVs/PHEVs from recorded charging sessions.
                val co2SavedKg = if (fuelType == FleetFuelType.EV || fuelType == FleetFuelType.PHEV) {
                    val usableKwh = capacity?.takeIf { it.unit == CapacityUnit.KWh }?.value
                        ?: if (fuelType == FleetFuelType.PHEV) 10.4 else 32.3
                    val electricEvents = events.filter { it.isElectric }
                    val inputs = electricEvents.mapNotNull { ev ->
                        val entry = SessionCostStore.findForEvent(
                            sessionCosts, ev.sessionKey, ev.startTs, ev.ts, true,
                        )
                        val kwh = entry?.actualUnits
                            ?: ev.integratedKwh
                            ?: (ev.deltaPercent / 100.0) * usableKwh
                        if (kwh <= 0.0) return@mapNotNull null
                        val costHome = if (entry != null) {
                            kwh * entry.pricePerUnit * entry.rateToHome
                        } else {
                            kwh * (spec.energyPricePerUnit ?: 0.0)
                        }
                        EvImpactCalculator.SessionInput(
                            kwh = kwh,
                            costInHomeCurrency = costHome,
                            gridCo2GPerKwh = gridCo2,
                        )
                    }
                    if (inputs.isNotEmpty()) {
                        val firstTs = hist.firstOrNull()?.ts ?: now
                        val trackedKm = hist.distanceSince(firstTs)
                        EvImpactCalculator.compute(
                            sessions = inputs,
                            trackedKm = trackedKm,
                            petrolPricePerLiter = fuelPrice,
                            fallbackGridCo2GPerKwh = gridCo2,
                            odometerKm = vehicleState?.odometer?.mileageInKm?.toInt(),
                            grossBatteryKwh = capacity?.grossValue,
                            fuel = comparisonFuel,
                        ).co2SavedKg.coerceAtLeast(0.0)
                    } else {
                        0.0
                    }
                } else {
                    0.0
                }

                FleetCarSummary(
                    vin = vin,
                    name = name,
                    km7 = km7,
                    km30 = km30,
                    rangeKm = rangeKm,
                    energyPercent = pct,
                    isLocked = isLocked,
                    isCharging = isCharging,
                    chargingSoc = chargingSoc,
                    fuelType = fuelType,
                    costPer100Km = costPer100Km,
                    spend30dHome = if (anyPriced) spend30d else null,
                    serviceSpendHome = serviceSpendByVin[vin],
                    co2SavedKg = co2SavedKg,
                )
            }
        }
    }

    val total7 = rows.sumOf { it.km7 }
    val total30 = rows.sumOf { it.km30 }
    val total30Spend = rows.sumOf { it.spend30dHome ?: 0.0 }
    val anySpendPriced = rows.any { it.spend30dHome != null }
    val totalServiceSpend = rows.sumOf { it.serviceSpendHome ?: 0.0 }
    val anyServicePriced = rows.any { it.serviceSpendHome != null }
    val totalCo2Saved = rows.sumOf { it.co2SavedKg }
    val maxCar30 = (rows.maxOfOrNull { it.km30 } ?: 0.0).coerceAtLeast(1.0)

    // Fleet health: lock status across all known cars.
    val knownLockRows = rows.filter { it.isLocked != null }
    val lockedCount = knownLockRows.count { it.isLocked == true }
    val unlockedRows = knownLockRows.filter { it.isLocked == false }
    val allLocked = knownLockRows.isNotEmpty() && unlockedRows.isEmpty()
    val chargingRows = rows.filter { it.isCharging }

    // Cost / 100 km comparison: only cars with a computable cost, sorted cheapest first.
    val costRows = rows
        .filter { it.costPer100Km != null && it.costPer100Km > 0.0 }
        .sortedBy { it.costPer100Km }
    val maxCostPer100 = (costRows.maxOfOrNull { it.costPer100Km ?: 0.0 } ?: 0.0).coerceAtLeast(0.01)

    LazyColumn(
        state = state,
        contentPadding = PaddingValues(top = 6.dp, bottom = 164.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // --- Fleet Health & Security Strip ---
        item(key = "fleet-health") {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
            ) {
                Column(
                    Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Shield, null, Modifier.size(16.dp), tint = scheme.primary)
                        Spacer(Modifier.width(8.dp))
                        MicroLabel("Fleet health & security")
                    }
                    Hairline()
                    // Lock status line.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (allLocked) {
                            Icon(
                                AppIcons.Lock, null,
                                Modifier.size(18.dp),
                                tint = scheme.primary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "All $lockedCount cars locked",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.primary,
                            )
                        } else if (unlockedRows.isNotEmpty()) {
                            Icon(
                                AppIcons.LockOpen, null,
                                Modifier.size(18.dp),
                                tint = scheme.error,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "${unlockedRows.size} unlocked · ${unlockedRows.joinToString(", ") { it.name }}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = scheme.error,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            Icon(
                                AppIcons.Lock, null,
                                Modifier.size(18.dp),
                                tint = scheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Lock status unknown",
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                    // Charging line — one chip per actively charging car.
                    chargingRows.forEach { car ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                AppIcons.BatteryChargingFull, null,
                                Modifier.size(18.dp),
                                tint = scheme.primary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Charging · ${car.name}" +
                                    (car.chargingSoc?.let { " ($it%)" } ?: ""),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = scheme.primary,
                            )
                        }
                    }
                }
            }
        }

        // --- Fleet-Wide Totals Card ---
        item(key = "fleet-totals") {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
            ) {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.BarChart, null, Modifier.size(16.dp), tint = scheme.primary)
                        Spacer(Modifier.width(8.dp))
                        MicroLabel("Fleet totals")
                    }
                    Spacer(Modifier.height(12.dp))
                    Hairline()
                    Spacer(Modifier.height(12.dp))
                    val totalsStats = buildList {
                        add(Stat("30d distance", distUnit.formatDistance(total30), null))
                        if (anySpendPriced) {
                            add(Stat("30d energy/fuel", homeCurrency.format(total30Spend, 0), null))
                        }
                        if (anyServicePriced) {
                            add(Stat("Service spend", homeCurrency.format(totalServiceSpend, 0), null))
                        }
                        if (totalCo2Saved > 0.0) {
                            val co2Text = if (totalCo2Saved >= 1000.0) {
                                String.format(Locale.ROOT, "%.2f t", totalCo2Saved / 1000.0)
                            } else {
                                "${totalCo2Saved.roundToInt()} kg"
                            }
                            add(Stat("CO₂ saved", co2Text, null))
                        }
                        add(Stat("Cars", "${rows.size}", null))
                    }
                    // 2×2 grid (or fewer) of totals.
                    totalsStats.chunked(2).forEachIndexed { rowIdx, chunk ->
                        if (rowIdx > 0) Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            chunk.forEach { stat ->
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        stat.value,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    stat.unit?.let {
                                        Text(
                                            it,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    MicroLabel(stat.label)
                                }
                            }
                            // Fill empty slot when odd number of stats.
                            if (chunk.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // --- Side-by-Side Cost / 100 km Comparison Card ---
        if (costRows.size > 1) {
            item(key = "fleet-cost-comparison") {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
                ) {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(AppIcons.LocalGasStation, null, Modifier.size(16.dp), tint = scheme.primary)
                            Spacer(Modifier.width(8.dp))
                            MicroLabel("Cost per ${distUnit.perHundredLabel}")
                        }
                        Spacer(Modifier.height(12.dp))
                        Hairline()
                        Spacer(Modifier.height(14.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            costRows.forEachIndexed { idx, car ->
                                val isCheapest = idx == 0
                                val barColor = if (isCheapest) {
                                    scheme.primary
                                } else {
                                    scheme.onSurfaceVariant.copy(alpha = 0.45f)
                                }
                                val fraction = ((car.costPer100Km ?: 0.0) / maxCostPer100)
                                    .toFloat()
                                    .coerceIn(0.06f, 1f)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onSelectVin(car.vin) }
                                        .padding(horizontal = 4.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f, fill = false),
                                        ) {
                                            Text(
                                                car.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = if (isCheapest) FontWeight.SemiBold else FontWeight.Normal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                car.fuelType.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Medium,
                                                color = scheme.onSurfaceVariant,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(scheme.surfaceContainerHighest)
                                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                                            )
                                        }
                                        Text(
                                            "${homeCurrency.format(distUnit.convertPer100(car.costPer100Km ?: 0.0), 0)}/${distUnit.perHundredLabel}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = if (isCheapest) scheme.primary else scheme.onSurfaceVariant,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(scheme.surfaceContainerHighest),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(fraction)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(barColor),
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        CardNote("Tap a car to open its full metrics.")
                    }
                }
            }
        }

        // --- Fleet summary strip (7d / 30d distance) ---
        item(key = "fleet-summary") {
            StatStrip(
                stats = listOf(
                    Stat("Fleet 7d", distUnit.formatDistance(total7), null),
                    Stat("Fleet 30d", distUnit.formatDistance(total30), null),
                    Stat("Cars", "${rows.size}", null),
                ),
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }

        // --- Per-car breakdown (clickable rows) ---
        item(key = "fleet-breakdown") {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
            ) {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.DirectionsCar, null, Modifier.size(16.dp), tint = scheme.primary)
                        Spacer(Modifier.width(8.dp))
                        MicroLabel("30-day breakdown by car")
                    }
                    Hairline()
                    val palette = listOf(
                        scheme.primary,
                        scheme.tertiary,
                        scheme.secondary,
                        Color(0xFF00897B),
                        Color(0xFF5E8C31),
                    )
                    if (total30 > 0.0 && rows.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(14.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(scheme.surfaceContainerHighest),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            rows.forEachIndexed { idx, car ->
                                if (car.km30 > 0.0) {
                                    Box(
                                        modifier = Modifier
                                            .weight((car.km30 / total30).toFloat().coerceAtLeast(0.03f))
                                            .fillMaxHeight()
                                            .background(palette[idx % palette.size]),
                                    )
                                }
                            }
                        }
                    }
                    rows.forEachIndexed { idx, car ->
                        val carColor = palette[idx % palette.size]
                        val sharePct = if (total30 > 0.0) ((car.km30 / total30) * 100.0).roundToInt() else null
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectVin(car.vin) }
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(carColor),
                                    )
                                    Text(
                                        car.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    // Lock / charging status dot.
                                    when {
                                        car.isCharging -> Icon(
                                            AppIcons.BatteryChargingFull, null,
                                            Modifier.size(14.dp),
                                            tint = scheme.primary,
                                        )
                                        car.isLocked == false -> Icon(
                                            AppIcons.LockOpen, null,
                                            Modifier.size(14.dp),
                                            tint = scheme.error,
                                        )
                                    }
                                }
                                sharePct?.let { pct ->
                                    Text(
                                        "$pct%",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = carColor,
                                    )
                                }
                            }
                            val meta = buildList {
                                add("${distUnit.formatDistance(car.km30)} (30d)")
                                car.spend30dHome?.let { add(homeCurrency.format(it, 0)) }
                                car.rangeKm?.let { add("${distUnit.formatDistance(it)} range") }
                                car.energyPercent?.let { add("${it.roundToInt()}%") }
                            }.joinToString(" · ")
                            Text(
                                meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class FleetCarSummary(
    val vin: String,
    val name: String,
    val km7: Double,
    val km30: Double,
    val rangeKm: Double?,
    val energyPercent: Double?,
    val isLocked: Boolean?,
    val isCharging: Boolean,
    val chargingSoc: Int?,
    val fuelType: FleetFuelType,
    val costPer100Km: Double?,
    val spend30dHome: Double?,
    val serviceSpendHome: Double?,
    val co2SavedKg: Double,
)

/** Fuel burned, fuel type and actual spend feeding [IceImpactCard] for pure ICE cars. */
private data class IceFuelStats(
    val fuelLiters: Double,
    val isDiesel: Boolean,
    val fuelSpendHome: Double?,
)

/** Fallback household electricity price per kWh when no dual-tariff rate is configured. */
private fun defaultElectricityPricePerKwh(currency: AppCurrency): Double = when (currency) {
    AppCurrency.EUR -> 0.28
    AppCurrency.CZK -> 6.5
    AppCurrency.GBP -> 0.26
    AppCurrency.USD -> 0.17
    AppCurrency.PLN -> 1.10
    AppCurrency.CHF -> 0.30
    AppCurrency.AUD -> 0.30
    AppCurrency.NZD -> 0.32
    AppCurrency.ZAR -> 3.00
    AppCurrency.SEK -> 2.20
    AppCurrency.NOK -> 2.00
    AppCurrency.DKK -> 2.60
    AppCurrency.HUF -> 90.0
}

/** State words read better in sentence case: NOT_CHARGING -> "Not charging". */
private fun sentenceCase(raw: String): String {
    val words = raw.split('_', ' ').filter { it.isNotBlank() }.map { it.lowercase() }
    if (words.isEmpty()) return raw
    return words.joinToString(" ") { it }.replaceFirstChar { it.uppercaseChar() }
}

/** Enum-ish API value (YES, CONNECT_CABLE, startCharging...) -> readable text. */
private fun pretty(raw: String): String = when (raw) {
    "YES" -> "Yes"
    "NO" -> "No"
    "UNSUPPORTED" -> "Unsupported"
    else -> raw.split('_').joinToString(" ") { word ->
        word.lowercase().replaceFirstChar { it.uppercaseChar() }
    }
}
