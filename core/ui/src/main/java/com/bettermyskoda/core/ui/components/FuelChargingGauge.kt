package com.bettermyskoda.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bettermyskoda.core.common.formatEpochMs
import com.bettermyskoda.core.model.ChargingSection
import com.bettermyskoda.core.ui.theme.LocalDistanceUnit
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Horizontal segmented fuel / battery gauge with optional target tick (for EV target SoC)
 * and low-level error tint below 15%.
 */
@Composable
fun EnergyLevelBar(
    label: String,
    percent: Double,
    rangeKm: Double? = null,
    targetPercent: Int? = null,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val clamped = percent.coerceIn(0.0, 100.0)
    val fillColor = if (clamped < 15.0) scheme.error else scheme.primary
    val trackColor = scheme.surfaceContainerHighest
    val tickColor = scheme.surfaceContainerLow.copy(alpha = 0.7f)
    val targetColor = scheme.onSurface

    val distUnit = LocalDistanceUnit.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MicroLabel(label)
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rangeKm?.let {
                    Text(
                        distUnit.formatDistance(it),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Text(
                    "${clamped.roundToInt()}%",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (clamped < 15.0) scheme.error else scheme.onSurface,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp),
        ) {
            val barH = 10.dp.toPx()
            val top = (size.height - barH) / 2f
            val corner = CornerRadius(barH / 2f, barH / 2f)

            // Track
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(0f, top),
                size = Size(size.width, barH),
                cornerRadius = corner,
            )

            // Filled level
            val fillW = (size.width * (clamped / 100.0)).toFloat().coerceAtLeast(if (clamped > 0) barH else 0f)
            if (fillW > 0f) {
                drawRoundRect(
                    color = fillColor,
                    topLeft = Offset(0f, top),
                    size = Size(fillW.coerceAtMost(size.width), barH),
                    cornerRadius = corner,
                )
            }

            // Subtle quarter ticks (25%, 50%, 75%)
            for (q in 1..3) {
                val tx = size.width * (q * 0.25f)
                drawLine(
                    color = tickColor,
                    start = Offset(tx, top + 1.5.dp.toPx()),
                    end = Offset(tx, top + barH - 1.5.dp.toPx()),
                    strokeWidth = 1.2.dp.toPx(),
                )
            }

            // Optional target SoC marker
            if (targetPercent != null && targetPercent in 1..100) {
                val mx = size.width * (targetPercent / 100f)
                drawLine(
                    color = targetColor,
                    start = Offset(mx, 0f),
                    end = Offset(mx, size.height),
                    strokeWidth = 2.dp.toPx(),
                )
            }
        }
    }
}

/** Live EV charging bar with target SoC marker and power/ETA pills. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChargingProgressGauge(
    charging: ChargingSection,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        charging.batterySocInPercent?.let { soc ->
            EnergyLevelBar(
                label = if (charging.targetSocInPercent != null) {
                    "Battery · target ${charging.targetSocInPercent}%"
                } else {
                    "Battery"
                },
                percent = soc.toDouble(),
                rangeKm = charging.batteryRangeInMeters?.let { it / 1000.0 },
                targetPercent = charging.targetSocInPercent,
            )
        }

        val distUnit = LocalDistanceUnit.current
        val pills = buildList {
            charging.state?.takeIf { it.isNotBlank() }?.let { raw ->
                val tone = when (raw.uppercase()) {
                    "CHARGING" -> StatusTone.Active
                    "ERROR" -> StatusTone.Alert
                    else -> StatusTone.Neutral
                }
                add(raw.replace('_', ' ').lowercase().replaceFirstChar { it.uppercaseChar() } to tone)
            }
            charging.chargePowerInKw?.takeIf { it > 0.0 }?.let { kw ->
                add(String.format(Locale.ROOT, "%.1f kW", kw) to StatusTone.Active)
            }
            charging.chargingRateInKmPerHour?.takeIf { it > 0.0 }?.let { kmh ->
                add("+${distUnit.formatRate(kmh)}" to StatusTone.Active)
            }
            val isCharging = charging.state?.equals("CHARGING", ignoreCase = true) == true
            if (isCharging) {
                val now = System.currentTimeMillis()
                val etaMs = charging.remainingTimeToFullInMinutes?.takeIf { it > 0 }?.let { mins ->
                    (charging.capturedAtEpochMs ?: now) + mins * 60_000L
                }?.takeIf { it > now }
                    ?: charging.fullyChargedAtEpochMs?.takeIf { it > now }
                etaMs?.let { eta ->
                    add("Full at ${formatEpochMs(eta, "HH:mm")}" to StatusTone.Neutral)
                } ?: charging.remainingTimeToFullInMinutes?.takeIf { it > 0 }?.let { mins ->
                    val h = mins / 60
                    val m = mins % 60
                    val text = if (h > 0) "${h}h ${m}m left" else "${m}m left"
                    add(text to StatusTone.Neutral)
                }
            }
        }
        if (pills.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                pills.forEach { (text, tone) -> StatusPill(text, tone) }
            }
        }
    }
}
