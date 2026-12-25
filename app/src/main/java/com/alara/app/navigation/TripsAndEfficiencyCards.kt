package com.alara.app.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alara.core.common.formatEpochMs
import com.alara.core.model.DetectedTrip
import com.alara.core.model.DistanceUnit
import com.alara.core.model.haversineMeters
import com.alara.core.model.weeklyEfficiencyTrends
import com.alara.core.ui.components.CardNote
import com.alara.core.ui.components.Hairline
import com.alara.core.ui.components.MicroLabel
import com.alara.core.ui.components.Stat
import com.alara.core.ui.components.StatStrip
import com.alara.core.ui.theme.AppIcons
import com.alara.core.ui.theme.LocalAppCurrency
import com.alara.core.ui.theme.LocalDistanceUnit
import java.util.Locale
import kotlin.math.roundToInt

/** Matches a coordinate pair to a saved place within 200 m. */
private fun matchSavedPlace(
    lat: Double?,
    lon: Double?,
    places: List<SavedPlace>,
): SavedPlace? {
    if (lat == null || lon == null) return null
    return places.firstOrNull { haversineMeters(it.latitude, it.longitude, lat, lon) <= 200.0 }
}

private val POSTAL_CITY_REGEX = Regex("""^\d{3}\s?\d{2}\s+(.+)$|^\d{4,5}\s+(.+)$""")

/** Extracts the city/town/village from a formatted address (e.g. "Pražská 552, 294 71 Benátky nad Jizerou, Czechia" -> "Benátky nad Jizerou"). */
private fun extractCity(address: String?): String? {
    val raw = address?.trim()?.takeIf { it.isNotBlank() } ?: return null
    val parts = raw.split(",").map { it.trim() }.filter { it.isNotBlank() }
    for (part in parts) {
        val m = POSTAL_CITY_REGEX.matchEntire(part)
        if (m != null) {
            return (m.groupValues[1].ifBlank { m.groupValues[2] }).trim().takeIf { it.isNotBlank() }
        }
    }
    return when {
        parts.size >= 3 -> parts[parts.size - 2]
        parts.size == 2 -> parts[1]
        else -> parts.firstOrNull()
    }
}

/** Short route label for a trip overview row: Saved Place name first, else city/town/village. */
private fun tripRouteLabel(trip: DetectedTrip, places: List<SavedPlace>): String? {
    val from = matchSavedPlace(trip.startLat, trip.startLon, places)?.name
        ?: extractCity(trip.startAddress)
    val to = matchSavedPlace(trip.endLat, trip.endLon, places)?.name
        ?: extractCity(trip.endAddress)
    return when {
        from != null && to != null && from != to -> "$from → $to"
        to != null -> to
        from != null -> from
        else -> null
    }
}

/** "kWh/100 km" or "L/100 km" (or per 100 mi when Imperial). */
private fun consumptionUnitLabel(isElectric: Boolean, perHundredLabel: String): String =
    "${if (isElectric) "kWh" else "L"}/$perHundredLabel"

/** Formats a per-100-km consumption value honouring the active distance unit. */
private fun formatConsumption(
    per100Km: Double,
    isElectric: Boolean,
    distUnit: DistanceUnit,
): String {
    val converted = distUnit.convertPer100(per100Km)
    val formatted = String.format(Locale.ROOT, "%.1f", converted)
    return "$formatted ${consumptionUnitLabel(isElectric, distUnit.perHundredLabel)}"
}

/**
 * Weekly efficiency trend chart with a 30-day average and best-trip stat row.
 * Shown when at least one trip has a valid consumption figure.
 */
@Composable
fun EfficiencyTrendsCard(
    trips: List<DetectedTrip>,
    isElectric: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val distUnit = LocalDistanceUnit.current
    val weekly = remember(trips) { trips.weeklyEfficiencyTrends(maxWeeks = 8) }

    val avg30 = remember(trips) {
        val cutoff = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
        val recent = trips.filter { it.endTs >= cutoff && it.consumptionPer100Km != null }
        if (recent.isEmpty()) {
            null
        } else {
            val totalKm = recent.sumOf { it.distanceKm }
            val weighted = recent.sumOf { (it.consumptionPer100Km ?: 0.0) * it.distanceKm.toDouble() }
            if (totalKm > 0L) weighted / totalKm.toDouble() else null
        }
    }
    val bestTrip = remember(trips) {
        trips.filter { it.consumptionPer100Km != null }.minByOrNull { it.consumptionPer100Km!! }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.BarChart, null, Modifier.size(16.dp), tint = scheme.primary)
                Spacer(Modifier.width(8.dp))
                MicroLabel("Efficiency trends")
            }
            Spacer(Modifier.height(12.dp))
            Hairline()
            Spacer(Modifier.height(12.dp))

            // Stat row: 30-day average + best trip
            val stats = buildList {
                avg30?.let {
                    add(Stat("30-day avg", String.format(Locale.ROOT, "%.1f", distUnit.convertPer100(it)), consumptionUnitLabel(isElectric, distUnit.perHundredLabel)))
                }
                bestTrip?.let {
                    add(Stat("Best trip", String.format(Locale.ROOT, "%.1f", distUnit.convertPer100(it.consumptionPer100Km!!)), consumptionUnitLabel(isElectric, distUnit.perHundredLabel)))
                }
            }
            if (stats.isNotEmpty()) {
                StatStrip(stats, bordered = false)
                Spacer(Modifier.height(14.dp))
            }

            // Weekly bar chart
            if (weekly.isNotEmpty()) {
                val maxAvg = (weekly.maxOfOrNull { it.avgPer100Km } ?: 1.0).coerceAtLeast(0.1)
                val bestWeekStartMs = weekly.minByOrNull { it.avgPer100Km }?.weekStartMs
                Row(
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    weekly.forEach { week ->
                        val isBest = week.weekStartMs == bestWeekStartMs
                        val barColor = if (isBest) scheme.primary else scheme.primaryContainer
                        Column(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                String.format(Locale.ROOT, "%.1f", distUnit.convertPer100(week.avgPer100Km)),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .width(22.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(scheme.surfaceContainerHighest),
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight((week.avgPer100Km / maxAvg).toFloat().coerceIn(0.06f, 1f))
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(barColor),
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            MicroLabel(week.weekLabel)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                CardNote(
                    "Distance-weighted ${consumptionUnitLabel(isElectric, distUnit.perHundredLabel)} per ISO week · " +
                        "highlighted bar = most efficient week",
                )
            }
        }
    }
}

/**
 * Recent trips list with per-trip consumption, cost estimate, and a detail bottom sheet.
 * Shown when at least one trip has been detected from odometer snapshots.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecentTripsCard(
    trips: List<DetectedTrip>,
    savedPlaces: List<SavedPlace>,
    unitPrice: Double?,
    overallAvgConsumption: Double?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    var selectedTrip by remember { mutableStateOf<DetectedTrip?>(null) }
    var showAllTrips by remember { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.DirectionsCar, null, Modifier.size(16.dp), tint = scheme.primary)
                Spacer(Modifier.width(8.dp))
                MicroLabel("Recent trips", modifier = Modifier.weight(1f))
                if (trips.size > 5) {
                    TextButton(
                        onClick = { showAllTrips = true },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) {
                        Text("View all", style = MaterialTheme.typography.labelMedium)
                        Icon(AppIcons.ChevronRight, null, Modifier.size(16.dp))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Hairline()
            Spacer(Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                trips.take(5).forEach { trip ->
                    TripRow(
                        trip = trip,
                        savedPlaces = savedPlaces,
                        unitPrice = unitPrice,
                        onClick = { selectedTrip = trip },
                    )
                }
            }
        }
    }

    // Trip detail sheet
    selectedTrip?.let { trip ->
        TripDetailSheet(
            trip = trip,
            savedPlaces = savedPlaces,
            unitPrice = unitPrice,
            overallAvgConsumption = overallAvgConsumption,
            onDismiss = { selectedTrip = null },
        )
    }

    // "View all" sheet listing every detected trip
    if (showAllTrips) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAllTrips = false },
            sheetState = sheetState,
            containerColor = scheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
            ) {
                Text("All trips", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(2.dp))
                MicroLabel("${trips.size} trips · tap any for details")
                Spacer(Modifier.height(12.dp))
                Hairline()
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(400.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(trips.size) { idx ->
                        TripRow(
                            trip = trips[idx],
                            savedPlaces = savedPlaces,
                            unitPrice = unitPrice,
                            onClick = {
                                showAllTrips = false
                                selectedTrip = trips[idx]
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Single clickable trip row used in both the card and the "View all" sheet. */
@Composable
private fun TripRow(
    trip: DetectedTrip,
    savedPlaces: List<SavedPlace>,
    unitPrice: Double?,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val distUnit = LocalDistanceUnit.current
    val homeCurrency = LocalAppCurrency.current

    val routeLabel = remember(trip, savedPlaces) { tripRouteLabel(trip, savedPlaces) }
    val dateTimeStr = formatEpochMs(trip.endTs, "d MMM, HH:mm")
    val title = routeLabel ?: dateTimeStr

    val subtitle = buildList {
        if (routeLabel != null) add(dateTimeStr)
        add(distUnit.formatDistance(trip.distanceKm))
        trip.avgOutsideTempC?.let { add("${it.roundToInt()}°C") }
    }.joinToString(" · ")

    val estUnits = trip.estimatedUnits
    val costText = if (estUnits != null && unitPrice != null) {
        homeCurrency.format(estUnits * unitPrice, 2)
    } else {
        null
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
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            trip.consumptionPer100Km?.let { consumption ->
                Text(
                    text = formatConsumption(consumption, trip.isElectric, distUnit),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = scheme.primary,
                    maxLines = 1,
                )
            }
            costText?.let { cost ->
                Text(
                    text = cost,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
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

/** Detail bottom sheet for a single detected trip. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TripDetailSheet(
    trip: DetectedTrip,
    savedPlaces: List<SavedPlace>,
    unitPrice: Double?,
    overallAvgConsumption: Double?,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val distUnit = LocalDistanceUnit.current
    val homeCurrency = LocalAppCurrency.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val routeLabel = remember(trip, savedPlaces) { tripRouteLabel(trip, savedPlaces) }
    val dateTimeStr = formatEpochMs(trip.endTs, "d MMM yyyy, HH:mm")
    val headerTitle = routeLabel ?: formatEpochMs(trip.endTs, "d MMM, HH:mm")

    val durationMs = trip.endTs - trip.startTs
    val durationMin = (durationMs / 60_000L).toInt()
    val durationStr = if (durationMin >= 60) {
        "${durationMin / 60}h ${durationMin % 60}m"
    } else {
        "${durationMin}m"
    }

    val unitLabel = if (trip.isElectric) "kWh" else "L"
    val estUnits = trip.estimatedUnits
    val costText = if (estUnits != null && unitPrice != null) {
        homeCurrency.format(estUnits * unitPrice, 2)
    } else {
        null
    }

    // Efficiency comparison vs the car's overall average
    val comparisonText: String?
    val comparisonHighlight: Boolean
    val tripConsumption = trip.consumptionPer100Km
    if (tripConsumption != null && overallAvgConsumption != null && overallAvgConsumption > 0.0) {
        val diff = tripConsumption - overallAvgConsumption
        val pct = kotlin.math.abs(diff) / overallAvgConsumption * 100.0
        val pctRounded = pct.roundToInt()
        if (diff < 0.0) {
            comparisonText = "$pctRounded% more efficient than avg"
            comparisonHighlight = true
        } else if (diff > 0.0) {
            comparisonText = "$pctRounded% above avg"
            comparisonHighlight = false
        } else {
            comparisonText = null
            comparisonHighlight = false
        }
    } else {
        comparisonText = null
        comparisonHighlight = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    AppIcons.DirectionsCar,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        headerTitle,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (routeLabel != null) {
                        MicroLabel(dateTimeStr)
                    }
                }
            }
            Hairline()

            // Distance / time stats
            val timeStats = buildList {
                add(Stat("Distance", distUnit.formatDistance(trip.distanceKm), null))
                add(Stat("Duration", durationStr, null))
            }
            StatStrip(timeStats, bordered = false)

            // Start & end times + full places/addresses
            val startPlaceLabel = matchSavedPlace(trip.startLat, trip.startLon, savedPlaces)?.name
            val endPlaceLabel = matchSavedPlace(trip.endLat, trip.endLon, savedPlaces)?.name
            val fullStart = listOfNotNull(startPlaceLabel, trip.startAddress?.takeIf { it.isNotBlank() }).distinct().joinToString(" · ")
            val fullEnd = listOfNotNull(endPlaceLabel, trip.endAddress?.takeIf { it.isNotBlank() }).distinct().joinToString(" · ")

            TripEndpointRow(
                label = "Start",
                address = fullStart,
                timestampMs = trip.startTs,
                indicatorColor = scheme.primary,
            )
            TripEndpointRow(
                label = "End",
                address = fullEnd,
                timestampMs = trip.endTs,
                indicatorColor = scheme.outline,
            )

            Hairline()

            // Energy / fuel used + consumption
            val energyStats = buildList {
                trip.estimatedUnits?.let {
                    add(Stat("Used", String.format(Locale.ROOT, "%.1f", it), unitLabel))
                }
                trip.consumptionPer100Km?.let {
                    add(Stat(
                        "Consumption",
                        String.format(Locale.ROOT, "%.1f", distUnit.convertPer100(it)),
                        consumptionUnitLabel(trip.isElectric, distUnit.perHundredLabel),
                    ))
                }
                trip.energyDeltaPct?.let {
                    add(Stat("Level drop", String.format(Locale.ROOT, "%.0f", it), "%"))
                }
            }
            if (energyStats.isNotEmpty()) {
                StatStrip(energyStats, bordered = false)
            }

            // Efficiency comparison badge
            comparisonText?.let { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = if (comparisonHighlight) scheme.primary else scheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (comparisonHighlight) {
                                scheme.primary.copy(alpha = 0.12f)
                            } else {
                                scheme.surfaceContainerHighest
                            },
                        )
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }

            Hairline()

            // Cost & temperature
            costText?.let { cost ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Estimated cost", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    Text(
                        cost,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = scheme.primary,
                    )
                }
            }
            trip.avgOutsideTempC?.let { temp ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Outside temp", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    Text(
                        String.format(Locale.ROOT, "%.1f°C", temp),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    }
}

/** One Start/End row in the trip detail sheet: dot indicator, label + full address, timestamp. */
@Composable
private fun TripEndpointRow(
    label: String,
    address: String,
    timestampMs: Long,
    indicatorColor: Color,
) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .padding(top = 6.dp)
                .size(8.dp)
                .clip(CircleShape)
                .background(indicatorColor),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
            )
            if (address.isNotBlank()) {
                Text(
                    address,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            formatEpochMs(timestampMs, "d MMM, HH:mm"),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurface,
        )
    }
}
