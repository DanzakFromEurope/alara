package com.bettermyskoda.app.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import com.bettermyskoda.core.common.formatEpochMs
import com.bettermyskoda.core.data.VehicleRepository
import com.bettermyskoda.core.model.VehicleSnapshot
import com.bettermyskoda.core.model.dailyDistances
import com.bettermyskoda.core.model.distanceSince
import com.bettermyskoda.core.ui.components.CardNote
import com.bettermyskoda.core.ui.components.Hairline
import com.bettermyskoda.core.ui.components.HeroPanel
import com.bettermyskoda.core.ui.components.MicroLabel
import com.bettermyskoda.core.ui.components.ScreenTitle
import com.bettermyskoda.core.ui.components.Stat
import com.bettermyskoda.core.ui.components.StatStrip
import com.bettermyskoda.core.ui.components.StatusTone
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Numbers for the selected car. "Driving data" is rebuilt from the local odometer
 * snapshots (the public API has no trip/statistics endpoints) — history starts when the
 * car was first seen by OurSkoda, so it is not a full 30-day/1-year picture yet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetricsScreen(
    repository: VehicleRepository,
    imageLoader: ImageLoader,
) {
    val accounts by repository.accounts.collectAsState(initial = emptyList())
    val selectedVin by repository.lastVehicleVin.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }

    val vin = selectedVin
    val account = accounts.find { vin != null && vin in it.vehicleVins }
    val cached by remember(vin) {
        if (vin != null) repository.cachedVehicle(vin) else kotlinx.coroutines.flow.flowOf(null)
    }.collectAsState(initial = null)
    val history by remember(vin) {
        if (vin != null) repository.historyFor(vin) else kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    Scaffold(
        topBar = { ScreenTitle("Metrics", caption = "Local odometer history") },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                if (vin == null || account == null || refreshing) return@PullToRefreshBox
                refreshing = true
                scope.launch {
                    try {
                        repository.refreshVehicle(account, vin)
                    } finally {
                        refreshing = false
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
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
            LazyColumn(
                contentPadding = PaddingValues(top = 6.dp, bottom = 110.dp),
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
                val stats = metricsStats(cached?.state)
                if (stats.isNotEmpty()) {
                    item(key = "stats-$vin") {
                        StatStrip(stats, Modifier.padding(horizontal = 16.dp))
                    }
                }
                cached?.state?.charging?.let { charging ->
                    item(key = "charging-$vin") {
                        MetricSection("Charging", Icons.Default.Bolt) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                ChargingFigure("State", sentenceCase(charging.state ?: "—"), Modifier.weight(1f))
                                ChargingFigure(
                                    "Power",
                                    charging.chargePowerInKw?.let { "${it.roundToInt()} kW" } ?: "—",
                                    Modifier.weight(1f),
                                )
                                ChargingFigure(
                                    "Target",
                                    charging.targetSocInPercent?.let { "$it%" } ?: "—",
                                    Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
                item(key = "driving-$vin") {
                    DrivingDataCard(
                        history = history,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                item {
                    CardNote(
                        "Snapshot taken ${cached?.state?.fetchedAtEpochMs?.let { formatEpochMs(it, "d MMM HH:mm") } ?: "—"}",
                        Modifier.padding(horizontal = 22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricsHero(
    cached: com.bettermyskoda.core.model.CachedVehicle?,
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
private fun metricsStats(vehicle: com.bettermyskoda.core.model.VehicleState?): List<Stat> {
    val out = mutableListOf<Stat>()
    val fuel = vehicle?.fuelStatus
    val engine = fuel?.primaryEngine ?: fuel?.secondaryEngine
    val electric = engine?.engineType == "ELECTRIC"
    fuel?.totalRangeInKm?.let { out += Stat("Range", "${it.roundToInt()}", "km") }
    vehicle?.odometer?.mileageInKm?.let { out += Stat("Mileage", "$it", "km") }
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
private fun ChargingFigure(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        // Two lines allowed: enum-ish states ("Not charging") are words, not numbers.
        Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 2)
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
                Icon(Icons.Default.Route, null, Modifier.height(16.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                MicroLabel("Driving data")
            }
            Spacer(Modifier.height(12.dp))
            Hairline()
            Spacer(Modifier.height(8.dp))

            if (history.isEmpty()) {
                CardNote(
                    "No local history yet. Snapshots are recorded on every refresh — the API has " +
                        "no trip endpoints, so stats start from the first time OurSkoda saw this car.",
                    Modifier.padding(top = 8.dp),
                )
                return@Column
            }

            StatStrip(
                stats = listOf(
                    Stat("7 days", "${last7Total.roundToInt()}", "km"),
                    Stat("30 days", "${last30Total.roundToInt()}", "km"),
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
                    "Average ${(last30Total / activeDays30).roundToInt()} km per active day (30d)"
                } else {
                    "Average 0 km per day"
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
