package com.alara.app.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.alara.app.AlaraApplication
import com.alara.app.data.ElectricityTariffStore
import com.alara.app.data.EvImpactPrefs
import com.alara.app.data.EvImpactSettings
import com.alara.app.data.SessionCostStore
import com.alara.core.model.AppCurrency
import com.alara.core.model.ComparisonFuel
import com.alara.core.model.EvImpactCalculator
import com.alara.core.model.VehicleSnapshot
import com.alara.core.model.VehicleSpec
import com.alara.core.model.VehicleState
import com.alara.core.model.computeIceImpact
import com.alara.core.model.distanceSince
import com.alara.core.model.refuelEvents
import com.alara.core.model.resolveCapacity
import com.alara.core.ui.components.AppOutlinedTextField
import com.alara.core.ui.components.Hairline
import com.alara.core.ui.components.MicroLabel
import com.alara.core.ui.theme.AppIcons
import com.alara.core.ui.theme.LocalAppCurrency
import com.alara.core.ui.theme.LocalDistanceUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * EV Impact & Carbon Payback card shown in Metrics for electric and plug-in hybrid cars.
 * Uses physics-based energy equivalence (1 L petrol = 8.9 kWh, 28% ICE vs 88% EV drivetrain
 * efficiency), live European grid CO₂ intensity from Fraunhofer Energy-Charts, and gross
 * battery manufacturing footprint (~85 kg CO₂/kWh).
 */
@Composable
internal fun EvImpactCard(
    vin: String,
    history: List<VehicleSnapshot>,
    spec: VehicleSpec,
    vehicle: VehicleState?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val currency = LocalAppCurrency.current
    val distUnit = LocalDistanceUnit.current
    val gridClient = remember(context) {
        (context.applicationContext as AlaraApplication).container.gridCarbonClient
    }

    var settings by remember { mutableStateOf(EvImpactPrefs.load(context)) }
    var showEditDialog by remember { mutableStateOf(false) }

    val countryCode = remember(vehicle?.parkingPosition?.formattedAddress) {
        EvImpactCalculator.inferCountryCode(vehicle?.parkingPosition?.formattedAddress)
    }
    var liveGridCo2 by remember(countryCode) { mutableStateOf<Double?>(null) }

    LaunchedEffect(countryCode, settings.gridMode) {
        if (settings.gridMode == EvImpactSettings.MODE_AUTO) {
            liveGridCo2 = gridClient.fetchGridCo2GPerKwh(countryCode)
        }
    }

    val effectiveGridCo2 = when (settings.gridMode) {
        EvImpactSettings.MODE_SOLAR -> 0.0
        EvImpactSettings.MODE_EU -> 250.0
        EvImpactSettings.MODE_CUSTOM -> settings.customGridCo2GPerKwh
        else -> liveGridCo2 ?: EvImpactCalculator.defaultGridCo2GPerKwh(countryCode)
    }
    val gridSourceLabel = when (settings.gridMode) {
        EvImpactSettings.MODE_SOLAR -> "0 g/kWh · Solar"
        EvImpactSettings.MODE_EU -> "250 g/kWh · EU avg"
        EvImpactSettings.MODE_CUSTOM -> "${settings.customGridCo2GPerKwh.roundToInt()} g/kWh · Custom"
        else -> {
            val tag = if (liveGridCo2 != null) "live ${countryCode.uppercase()}" else "${countryCode.uppercase()} avg"
            "${effectiveGridCo2.roundToInt()} g/kWh · $tag"
        }
    }

    val comparisonFuel = if (settings.compareDiesel) ComparisonFuel.Diesel else ComparisonFuel.Petrol
    val fuelPrice = when (comparisonFuel) {
        ComparisonFuel.Petrol -> settings.petrolPriceOverride ?: EvImpactCalculator.defaultFuelPricePerLiter(currency, ComparisonFuel.Petrol)
        ComparisonFuel.Diesel -> settings.dieselPriceOverride ?: EvImpactCalculator.defaultFuelPricePerLiter(currency, ComparisonFuel.Diesel)
    }
    val isPhev = remember(vehicle?.fuelStatus) {
        val f = vehicle?.fuelStatus
        f?.carType?.contains("HYBRID", ignoreCase = true) == true ||
            f?.primaryEngine?.engineType?.let { it != "ELECTRIC" } == true ||
            f?.secondaryEngine?.engineType?.let { it != "ELECTRIC" } == true
    }
    val resolvedCapacity = remember(vehicle?.name, isPhev, spec.tankCapacityLitres, spec.trim, spec.engine) {
        // For PHEVs, spec.tankCapacityLitres is the fuel tank — don't mistake it for the traction battery.
        resolveCapacity(
            vehicle?.name,
            if (isPhev) null else spec.tankCapacityLitres,
            burnsFuel = false,
            trim = spec.trim,
            engine = spec.engine,
        )
    }
    val fuelTankLitres = remember(vehicle?.name, isPhev, spec.tankCapacityLitres, spec.trim, spec.engine) {
        if (!isPhev) null
        else resolveCapacity(vehicle?.name, spec.tankCapacityLitres, burnsFuel = true, trim = spec.trim, engine = spec.engine)?.value ?: 45.0
    }
    val usableKwh = resolvedCapacity?.value ?: if (isPhev) 10.4 else 32.3
    val grossKwh = resolvedCapacity?.grossValue ?: (usableKwh * 1.15)

    val sessionCosts = remember(vin, history.size) { SessionCostStore.loadForVin(context, vin) }
    val impact = remember(history, sessionCosts, fuelPrice, comparisonFuel, effectiveGridCo2, usableKwh, grossKwh, isPhev, fuelTankLitres, spec.energyPricePerUnit, vehicle?.odometer?.mileageInKm) {
        val allEvents = history.refuelEvents(maxEvents = 50)
        val events = allEvents.filter { it.isElectric }
        val defaultPricePerKwh = spec.energyPricePerUnit ?: 0.0
        val inputs = events.map { ev ->
            val saved = SessionCostStore.findForEvent(
                entries = sessionCosts,
                sessionKey = ev.sessionKey,
                startTs = ev.startTs,
                endTs = ev.ts,
                isElectric = true,
            )
            val kwh = saved?.actualUnits ?: ((ev.deltaPercent / 100.0) * usableKwh)
            val costHome = if (saved != null) {
                kwh * saved.pricePerUnit * saved.rateToHome
            } else {
                kwh * defaultPricePerKwh
            }
            EvImpactCalculator.SessionInput(
                kwh = kwh,
                costInHomeCurrency = costHome,
                gridCo2GPerKwh = effectiveGridCo2,
            )
        }
        val electricShare = if (!isPhev) {
            1.0
        } else {
            val fuelEvents = allEvents.filter { !it.isElectric }
            val totalEvEquivL = inputs.sumOf { it.kwh } / comparisonFuel.kwhPerEquivLiter
            val totalFuelL = fuelEvents.sumOf { ev ->
                val saved = SessionCostStore.findForEvent(sessionCosts, ev.sessionKey, ev.startTs, ev.ts, isElectric = false)
                saved?.actualUnits ?: ((ev.deltaPercent / 100.0) * (fuelTankLitres ?: 45.0))
            }
            if (totalEvEquivL > 0.5 && totalFuelL > 0.5) {
                (totalEvEquivL / (totalEvEquivL + totalFuelL)).coerceIn(0.10, 0.95)
            } else {
                0.50
            }
        }
        val firstTs = history.firstOrNull()?.ts ?: System.currentTimeMillis()
        val trackedKm = history.distanceSince(firstTs)
        EvImpactCalculator.compute(
            sessions = inputs,
            trackedKm = trackedKm,
            petrolPricePerLiter = fuelPrice,
            fallbackGridCo2GPerKwh = effectiveGridCo2,
            odometerKm = vehicle?.odometer?.mileageInKm?.toInt(),
            grossBatteryKwh = grossKwh,
            fuel = comparisonFuel,
            electricShare = electricShare,
        )
    }

    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.EvStation, null, Modifier.size(16.dp), tint = scheme.primary)
                Spacer(Modifier.width(8.dp))
                MicroLabel("EV impact & payback")
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = { showEditDialog = true },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        AppIcons.Edit,
                        contentDescription = "Tune EV impact assumptions",
                        modifier = Modifier.size(16.dp),
                        tint = scheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Hairline()
            Spacer(Modifier.height(14.dp))

            if (impact.totalKwh > 0.1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = formatCo2(impact.co2SavedKg),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (impact.co2SavedKg >= 0) scheme.primary else scheme.error,
                        )
                        MicroLabel("CO₂ saved vs ${comparisonFuel.label}")
                        if (impact.treesEquivalent >= 0.1) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "≈ ${String.format(Locale.ROOT, "%.1f", impact.treesEquivalent)} trees / yr",
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(MaterialTheme.shapes.small)
                            .clickable {
                                val updated = settings.copy(compareDiesel = !settings.compareDiesel)
                                settings = updated
                                EvImpactPrefs.save(context, updated)
                            }
                            .padding(vertical = 2.dp),
                        horizontalAlignment = Alignment.End,
                    ) {
                        val sign = if (impact.moneySavedHome >= 0) "+" else "-"
                        Text(
                            text = "$sign${currency.format(abs(impact.moneySavedHome), 0)}",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (impact.moneySavedHome >= 0) scheme.primary else scheme.error,
                        )
                        MicroLabel("Saved vs ${comparisonFuel.label} ⇄")
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Energy equivalence summary
                val eqText = buildString {
                    append("${String.format(Locale.ROOT, "%.1f", impact.totalKwh)} kWh charged")
                    append(" ≈ ${String.format(Locale.ROOT, "%.1f", impact.equivalentPetrolLiters)} L ${comparisonFuel.label} work")
                    impact.rawPetrolEqLPer100Km?.let { raw ->
                        append(" · ${String.format(Locale.ROOT, "%.1f", raw)}\u00A0L/100\u00A0km raw eq.")
                    }
                }
                Text(
                    text = eqText,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(12.dp))

                // Side-by-side CO₂ comparison bar
                val maxCo2 = maxOf(impact.petrolCo2Kg, impact.evCo2Kg, 0.1)
                Co2BarRow(
                    label = "Your EV ($gridSourceLabel)",
                    valueText = formatCo2(impact.evCo2Kg),
                    fraction = (impact.evCo2Kg / maxCo2).toFloat().coerceIn(0f, 1f),
                    barColor = scheme.primary,
                )
                Spacer(Modifier.height(8.dp))
                Co2BarRow(
                    label = "${comparisonFuel.label.replaceFirstChar { it.uppercase() }} equivalent",
                    valueText = formatCo2(impact.petrolCo2Kg),
                    fraction = (impact.petrolCo2Kg / maxCo2).toFloat().coerceIn(0f, 1f),
                    barColor = scheme.onSurfaceVariant.copy(alpha = 0.55f),
                )

                // Local air quality avoided (tailpipe NOx & PM2.5)
                Spacer(Modifier.height(14.dp))
                MicroLabel("Tailpipe pollutants avoided")
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AirPollutantTile(
                        name = "NOx",
                        valueText = formatMassG(impact.noxAvoidedG),
                        intensity = if (comparisonFuel == ComparisonFuel.Diesel) 1f else 0.22f,
                        modifier = Modifier.weight(1f),
                    )
                    AirPollutantTile(
                        name = "PM2.5 soot",
                        valueText = formatMassMg(impact.pm25AvoidedMg),
                        intensity = if (comparisonFuel == ComparisonFuel.Diesel) 0.9f else 0.32f,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                Text(
                    text = "Charge your car once to start tracking CO₂ and fuel savings vs ${comparisonFuel.label} ($gridSourceLabel).",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }

            // Carbon Payback (battery manufacturing CO₂ debt vs lifetime odometer)
            impact.carbonPayback?.let { pb ->
                Spacer(Modifier.height(16.dp))
                Hairline()
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MicroLabel("Carbon payback · ${String.format(Locale.ROOT, "%.1f", pb.grossBatteryKwh)} kWh gross")
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = if (pb.isPaidOff) "Paid off" else "${(pb.progress * 100f).roundToInt().coerceIn(0, 100)}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (pb.isPaidOff) scheme.primary else scheme.onSurface,
                    )
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { pb.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape),
                    color = scheme.primary,
                    trackColor = scheme.surfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                val debtStr = formatCo2(pb.batteryDebtKg)
                val breakEvenStr = distUnit.formatDistance(pb.breakEvenKm.toDouble())
                val shareNote = if (pb.electricShare < 0.99) " (est. ${(pb.electricShare * 100).roundToInt()}% electric)" else ""
                val statusText = if (pb.isPaidOff) {
                    "Est. $debtStr battery mfg. debt paid off around $breakEvenStr$shareNote — now ${formatCo2(pb.netAheadKg)} net ahead of ${comparisonFuel.label}."
                } else {
                    val remainingKm = (pb.breakEvenKm - pb.odometerKm).coerceAtLeast(0)
                    "Est. $debtStr battery mfg. debt breaks even around $breakEvenStr$shareNote (~${distUnit.formatDistance(remainingKm.toDouble())} to go)."
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }

    if (showEditDialog) {
        EvImpactSettingsDialog(
            current = settings,
            defaultPetrolPrice = EvImpactCalculator.defaultFuelPricePerLiter(currency, ComparisonFuel.Petrol),
            defaultDieselPrice = EvImpactCalculator.defaultFuelPricePerLiter(currency, ComparisonFuel.Diesel),
            currencySymbol = currency.symbol,
            countryCode = countryCode,
            onDismiss = { showEditDialog = false },
            onSave = { updated ->
                settings = updated
                EvImpactPrefs.save(context, updated)
                showEditDialog = false
            },
        )
    }
}

/**
 * ICE emissions & EV comparison card shown in Metrics for pure combustion cars.
 * The reverse of [EvImpactCard]: tailpipe CO₂, NOx & PM2.5 actually emitted by the fuel
 * burned, plus what an equivalent EV would have emitted on the grid and cost at home for
 * the same wheel work. Shares the grid-intensity assumptions with [EvImpactCard].
 */
@Composable
internal fun IceImpactCard(
    fuelLiters: Double,
    isDiesel: Boolean,
    fuelSpendHome: Double?,
    vehicle: VehicleState?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val currency = LocalAppCurrency.current
    val gridClient = remember(context) {
        (context.applicationContext as AlaraApplication).container.gridCarbonClient
    }

    val settings = remember { EvImpactPrefs.load(context) }

    val countryCode = remember(vehicle?.parkingPosition?.formattedAddress) {
        EvImpactCalculator.inferCountryCode(vehicle?.parkingPosition?.formattedAddress)
    }
    var liveGridCo2 by remember(countryCode) { mutableStateOf<Double?>(null) }

    LaunchedEffect(countryCode, settings.gridMode) {
        if (settings.gridMode == EvImpactSettings.MODE_AUTO) {
            liveGridCo2 = gridClient.fetchGridCo2GPerKwh(countryCode)
        }
    }

    val effectiveGridCo2 = when (settings.gridMode) {
        EvImpactSettings.MODE_SOLAR -> 0.0
        EvImpactSettings.MODE_EU -> 250.0
        EvImpactSettings.MODE_CUSTOM -> settings.customGridCo2GPerKwh
        else -> liveGridCo2 ?: EvImpactCalculator.defaultGridCo2GPerKwh(countryCode)
    }
    val gridSourceLabel = when (settings.gridMode) {
        EvImpactSettings.MODE_SOLAR -> "0 g/kWh · Solar"
        EvImpactSettings.MODE_EU -> "250 g/kWh · EU avg"
        EvImpactSettings.MODE_CUSTOM -> "${settings.customGridCo2GPerKwh.roundToInt()} g/kWh · Custom"
        else -> {
            val tag = if (liveGridCo2 != null) "live ${countryCode.uppercase()}" else "${countryCode.uppercase()} avg"
            "${effectiveGridCo2.roundToInt()} g/kWh · $tag"
        }
    }

    // Blended EV charging price (70% home + 20% public AC + 10% DC fast) for a realistic comparison.
    val tariffConfig = remember { ElectricityTariffStore.load(context) }
    val peakPrice = tariffConfig.peakPricePerKwh
    val offPeakPrice = tariffConfig.offPeakPricePerKwh
    val homeRate = when {
        tariffConfig.enabled && offPeakPrice != null && peakPrice != null -> (offPeakPrice + peakPrice) / 2.0
        tariffConfig.enabled && peakPrice != null -> peakPrice
        tariffConfig.enabled && offPeakPrice != null -> offPeakPrice
        else -> defaultElectricityPricePerKwh(currency)
    }
    val blendedEvPricePerKwh = homeRate * (0.70 + 0.20 * 1.65 + 0.10 * 2.50)
    val effectiveFuelSpend = fuelSpendHome
        ?: (fuelLiters * EvImpactCalculator.defaultFuelPricePerLiter(currency, if (isDiesel) ComparisonFuel.Diesel else ComparisonFuel.Petrol))

    val impact = remember(fuelLiters, isDiesel, effectiveFuelSpend, blendedEvPricePerKwh, effectiveGridCo2) {
        computeIceImpact(
            fuelLiters = fuelLiters,
            isDiesel = isDiesel,
            fuelSpendHome = effectiveFuelSpend,
            electricityPricePerKwh = blendedEvPricePerKwh,
            gridCo2GPerKwh = effectiveGridCo2,
        )
    }

    val fuelLabel = if (isDiesel) "diesel" else "petrol"
    val moneySaved = impact.moneyEvWouldSaveHome
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.LocalGasStation, null, Modifier.size(16.dp), tint = scheme.primary)
                Spacer(Modifier.width(8.dp))
                MicroLabel("ICE emissions & EV comparison")
            }
            Spacer(Modifier.height(10.dp))
            Hairline()
            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = formatCo2(impact.co2EmittedKg),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                    MicroLabel("CO₂ emitted")
                    if (impact.treesPerYearToOffset >= 0.1) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "≈ ${String.format(Locale.ROOT, "%.1f", impact.treesPerYearToOffset)} trees / yr to offset",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End,
                ) {
                    if (moneySaved != null) {
                        val sign = if (moneySaved >= 0) "+" else "-"
                        Text(
                            text = "$sign${currency.format(abs(moneySaved), 0)}",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (moneySaved >= 0) scheme.primary else scheme.error,
                        )
                        MicroLabel("EV would save")
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "≈ ${currency.format(impact.evCostHome, 0)} home/AC/DC",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = formatCo2(impact.co2EvWouldSaveKg),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.primary,
                        )
                        MicroLabel("CO₂ EV would save")
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Energy equivalence summary
            Text(
                text = "${String.format(Locale.ROOT, "%.1f", fuelLiters)} L $fuelLabel burned" +
                    " ≈ ${String.format(Locale.ROOT, "%.1f", impact.evGridKwh)} kWh from the grid" +
                    " would do the same wheel work in an EV",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(12.dp))

            // Side-by-side CO₂ comparison bar
            val maxCo2 = maxOf(impact.co2EmittedKg, impact.evCo2Kg, 0.1)
            Co2BarRow(
                label = "Your ${fuelLabel.replaceFirstChar { it.uppercase() }} (tailpipe)",
                valueText = formatCo2(impact.co2EmittedKg),
                fraction = (impact.co2EmittedKg / maxCo2).toFloat().coerceIn(0f, 1f),
                barColor = scheme.onSurfaceVariant.copy(alpha = 0.55f),
            )
            Spacer(Modifier.height(8.dp))
            Co2BarRow(
                label = "Equivalent EV ($gridSourceLabel)",
                valueText = formatCo2(impact.evCo2Kg),
                fraction = (impact.evCo2Kg / maxCo2).toFloat().coerceIn(0f, 1f),
                barColor = scheme.primary,
            )

            // Local air quality impact (tailpipe NOx & PM2.5)
            Spacer(Modifier.height(14.dp))
            MicroLabel("Tailpipe pollutants emitted")
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AirPollutantTile(
                    name = "NOx",
                    valueText = formatMassG(impact.noxEmittedGrams),
                    intensity = if (isDiesel) 1f else 0.13f,
                    modifier = Modifier.weight(1f),
                )
                AirPollutantTile(
                    name = "PM2.5 soot",
                    valueText = formatMassG(impact.pm25EmittedGrams),
                    intensity = if (isDiesel) 1f else 0.3f,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun Co2BarRow(
    label: String,
    valueText: String,
    fraction: Float,
    barColor: androidx.compose.ui.graphics.Color,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
            )
        }
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceAtLeast(0.02f))
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(barColor),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun EvImpactSettingsDialog(
    current: EvImpactSettings,
    defaultPetrolPrice: Double,
    defaultDieselPrice: Double,
    currencySymbol: String,
    countryCode: String,
    onDismiss: () -> Unit,
    onSave: (EvImpactSettings) -> Unit,
) {
    var petrolText by remember {
        mutableStateOf(current.petrolPriceOverride?.let { String.format(Locale.ROOT, "%.2f", it) } ?: "")
    }
    var dieselText by remember {
        mutableStateOf(current.dieselPriceOverride?.let { String.format(Locale.ROOT, "%.2f", it) } ?: "")
    }
    var gridMode by remember { mutableStateOf(current.gridMode) }
    var customCo2Text by remember {
        mutableStateOf(current.customGridCo2GPerKwh.roundToInt().toString())
    }

    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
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
                    AppIcons.EvStation,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    "EV impact assumptions",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
            }
            Hairline()

            AppOutlinedTextField(
                value = petrolText,
                onValueChange = { petrolText = it },
                label = { Text("Petrol price ($currencySymbol / L)") },
                placeholder = { Text(String.format(Locale.ROOT, "%.2f (default)", defaultPetrolPrice)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            AppOutlinedTextField(
                value = dieselText,
                onValueChange = { dieselText = it },
                label = { Text("Diesel price ($currencySymbol / L)") },
                placeholder = { Text(String.format(Locale.ROOT, "%.2f (default)", defaultDieselPrice)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            MicroLabel("Electricity carbon source")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilterChip(
                    selected = gridMode == EvImpactSettings.MODE_AUTO,
                    onClick = { gridMode = EvImpactSettings.MODE_AUTO },
                    label = { Text("Live (${countryCode.uppercase()})") },
                )
                FilterChip(
                    selected = gridMode == EvImpactSettings.MODE_SOLAR,
                    onClick = { gridMode = EvImpactSettings.MODE_SOLAR },
                    label = { Text("Solar (0 g)") },
                )
                FilterChip(
                    selected = gridMode == EvImpactSettings.MODE_EU,
                    onClick = { gridMode = EvImpactSettings.MODE_EU },
                    label = { Text("EU avg (250 g)") },
                )
                FilterChip(
                    selected = gridMode == EvImpactSettings.MODE_CUSTOM,
                    onClick = { gridMode = EvImpactSettings.MODE_CUSTOM },
                    label = { Text("Custom") },
                )
            }
            if (gridMode == EvImpactSettings.MODE_CUSTOM) {
                AppOutlinedTextField(
                    value = customCo2Text,
                    onValueChange = { customCo2Text = it },
                    label = { Text("Grid intensity (g CO₂ / kWh)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val parsedPrice = petrolText.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
                        val parsedDiesel = dieselText.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
                        val parsedCo2 = customCo2Text.trim().toDoubleOrNull()?.coerceIn(0.0, 1500.0)
                            ?: current.customGridCo2GPerKwh
                        onSave(
                            current.copy(
                                petrolPriceOverride = parsedPrice,
                                dieselPriceOverride = parsedDiesel,
                                gridMode = gridMode,
                                customGridCo2GPerKwh = parsedCo2,
                            ),
                        )
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Save")
                }
            }
        }
    }
}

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

private fun formatCo2(kg: Double): String {
    val absKg = abs(kg)
    return if (absKg >= 1000.0) {
        String.format(Locale.ROOT, "%.2f t", kg / 1000.0)
    } else if (absKg >= 10.0) {
        "${kg.roundToInt()} kg"
    } else {
        String.format(Locale.ROOT, "%.1f kg", kg)
    }
}

private fun formatMassG(grams: Double): String = when {
    grams >= 1000.0 -> String.format(Locale.ROOT, "%.2f kg", grams / 1000.0)
    grams >= 10.0 -> String.format(Locale.ROOT, "%.0f g", grams)
    else -> String.format(Locale.ROOT, "%.1f g", grams)
}

private fun formatMassMg(mg: Double): String = when {
    mg >= 1000.0 -> String.format(Locale.ROOT, "%.2f g", mg / 1000.0)
    else -> "${mg.roundToInt()} mg"
}

@Composable
private fun AirPollutantTile(
    name: String,
    valueText: String,
    intensity: Float,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(scheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.primary,
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(scheme.outlineVariant.copy(alpha = 0.5f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(intensity.coerceIn(0.12f, 1f))
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(scheme.primary),
            )
        }
    }
}
