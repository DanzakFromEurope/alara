package com.bettermyskoda.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bettermyskoda.core.model.ChargeCurvePoint
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Charging curve for one session: battery level as a filled line, power as a second line on its
 * own scale. Power is solid when the car reported it and dashed when we derived it from the level
 * slope, and the legend says which, so an estimate never reads as a measurement.
 */
@Composable
fun ChargeCurveChart(
    points: List<ChargeCurvePoint>,
    modifier: Modifier = Modifier,
    levelLabel: String = "Battery %",
    powerLabel: String = "kW",
) {
    val scheme = MaterialTheme.colorScheme
    val hasPower = points.any { it.powerKw != null }
    val powerEstimated = points.any { it.powerEstimated }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendDot(color = scheme.primary, label = levelLabel)
            if (hasPower) {
                LegendDot(
                    color = scheme.tertiary,
                    label = if (powerEstimated) "$powerLabel (estimated)" else "$powerLabel (reported)",
                )
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .height(120.dp),
        ) {
            if (points.size < 2) return@Canvas
            val startTs = points.first().ts
            val spanMs = (points.last().ts - startTs).coerceAtLeast(1L)
            val levels = points.map { it.levelPercent }
            val lowLevel = (levels.minOrNull() ?: 0.0) - LEVEL_PADDING_PERCENT
            val highLevel = (levels.maxOrNull() ?: 100.0) + LEVEL_PADDING_PERCENT
            val levelSpan = (highLevel - lowLevel).coerceAtLeast(1.0)
            val maxPower = (points.mapNotNull { it.powerKw }.maxOrNull() ?: 0.0)
                .coerceAtLeast(MIN_POWER_SCALE_KW) * POWER_HEADROOM

            val topPad = 6.dp.toPx()
            val bottomPad = 6.dp.toPx()
            val usableHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)

            fun xOf(ts: Long): Float = ((ts - startTs).toFloat() / spanMs.toFloat()) * size.width
            fun yOfLevel(level: Double): Float =
                size.height - bottomPad - (((level - lowLevel) / levelSpan).toFloat() * usableHeight)
            fun yOfPower(kw: Double): Float =
                size.height - bottomPad - ((kw / maxPower).toFloat() * usableHeight)

            repeat(GRID_LINES - 1) { index ->
                val y = topPad + usableHeight * (index + 1) / GRID_LINES
                drawLine(
                    color = scheme.outlineVariant.copy(alpha = 0.45f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            val levelLine = Path()
            val levelFill = Path()
            points.forEachIndexed { index, point ->
                val x = xOf(point.ts)
                val y = yOfLevel(point.levelPercent)
                if (index == 0) {
                    levelLine.moveTo(x, y)
                    levelFill.moveTo(x, size.height - bottomPad)
                    levelFill.lineTo(x, y)
                } else {
                    levelLine.lineTo(x, y)
                    levelFill.lineTo(x, y)
                }
            }
            levelFill.lineTo(xOf(points.last().ts), size.height - bottomPad)
            levelFill.close()
            drawPath(
                path = levelFill,
                brush = Brush.verticalGradient(
                    listOf(scheme.primary.copy(alpha = 0.26f), scheme.primary.copy(alpha = 0f)),
                ),
            )
            drawPath(
                path = levelLine,
                color = scheme.primary,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )

            if (hasPower) {
                val powerLine = Path()
                var started = false
                points.forEachIndexed { index, point ->
                    val kw = point.powerKw ?: return@forEachIndexed
                    val x = xOf(point.ts)
                    val y = yOfPower(kw)
                    val previous = points.getOrNull(index - 1)
                    if (point.powerEstimated && previous != null) {
                        // An estimate is an average over the interval since the previous sample,
                        // so it is drawn across that interval rather than as a single point.
                        val previousX = xOf(previous.ts)
                        if (started) powerLine.lineTo(previousX, y) else powerLine.moveTo(previousX, y)
                        powerLine.lineTo(x, y)
                        started = true
                    } else {
                        if (started) powerLine.lineTo(x, y) else powerLine.moveTo(x, y)
                        started = true
                    }
                    drawCircle(
                        color = scheme.tertiary,
                        radius = 2.5.dp.toPx(),
                        center = Offset(x, y),
                    )
                }
                if (started) {
                    drawPath(
                        path = powerLine,
                        color = scheme.tertiary,
                        style = Stroke(
                            width = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                            pathEffect = if (powerEstimated) {
                                PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                            } else {
                                null
                            },
                        ),
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = points.firstOrNull()?.ts?.let { TIME_FORMAT.format(Instant.ofEpochMilli(it)) } ?: "",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                fontSize = 10.sp,
            )
            Text(
                text = points.lastOrNull()?.ts?.let { TIME_FORMAT.format(Instant.ofEpochMilli(it)) } ?: "",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                fontSize = 10.sp,
            )
        }
    }
}

@Composable
private fun LegendDot(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .size(8.dp)
                .background(color, CircleShape),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private val TIME_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())

private const val LEVEL_PADDING_PERCENT = 4.0
private const val MIN_POWER_SCALE_KW = 2.0
private const val POWER_HEADROOM = 1.15
private const val GRID_LINES = 3
