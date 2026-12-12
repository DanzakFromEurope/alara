package com.bettermyskoda.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bettermyskoda.core.common.formatEpochMs
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Thermal pre-conditioning summary showing Outside -> Target temperature with a
 * directional cool/warm gradient bar, ETA pill, and front/rear window heating badges.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClimateThermalVisual(
    state: String?,
    outsideCelsius: Double?,
    targetCelsius: Double?,
    reachEstimateEpochMs: Long? = null,
    windowHeatingFront: String? = null,
    windowHeatingRear: String? = null,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val isRunning = state?.equals("ON", ignoreCase = true) == true ||
        state?.equals("HEATING", ignoreCase = true) == true ||
        state?.equals("COOLING", ignoreCase = true) == true

    val warming = (outsideCelsius != null && targetCelsius != null && targetCelsius > outsideCelsius) ||
        state?.equals("HEATING", ignoreCase = true) == true
    val cooling = (outsideCelsius != null && targetCelsius != null && targetCelsius < outsideCelsius) ||
        state?.equals("COOLING", ignoreCase = true) == true

    val coolBlue = Color(0xFF42A5F5)
    val warmAmber = Color(0xFFFF8A3D)
    val mint = scheme.primary

    val gradientColors = when {
        warming -> listOf(coolBlue.copy(alpha = 0.75f), mint, warmAmber)
        cooling -> listOf(warmAmber.copy(alpha = 0.75f), mint, coolBlue)
        else -> listOf(scheme.outlineVariant, mint, scheme.outlineVariant)
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (outsideCelsius != null || targetCelsius != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(horizontalAlignment = Alignment.Start) {
                    MicroLabel("Outside")
                    Text(
                        text = outsideCelsius?.let { "${it.roundToInt()} °C" } ?: "—",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Brush.horizontalGradient(gradientColors)),
                )

                Column(horizontalAlignment = Alignment.End) {
                    MicroLabel("Target")
                    Text(
                        text = targetCelsius?.let { String.format(Locale.ROOT, "%.1f °C", it) } ?: "—",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isRunning) scheme.primary else scheme.onSurface,
                    )
                }
            }
        }

        val pills = buildList {
            state?.takeIf { it.isNotBlank() }?.let { raw ->
                val label = raw.replace('_', ' ').lowercase().replaceFirstChar { it.uppercaseChar() }
                add(label to if (isRunning) StatusTone.Active else StatusTone.Idle)
            }
            reachEstimateEpochMs?.let { eta ->
                add("Ready at ${formatEpochMs(eta, "HH:mm")}" to StatusTone.Active)
            }
            if (windowHeatingFront?.equals("ON", ignoreCase = true) == true) {
                add("Front window heat" to StatusTone.Active)
            }
            if (windowHeatingRear?.equals("ON", ignoreCase = true) == true) {
                add("Rear window heat" to StatusTone.Active)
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
