package com.bettermyskoda.core.ui.components

import android.graphics.Paint as AndroidPaint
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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bettermyskoda.core.model.ChargeCurvePoint
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.roundToInt

/**
 * Charging curve for one session: battery level as a filled line against the left axis in percent,
 * power as a second line against the right axis in [powerLabel]. Power is solid when the car
 * reported it and dashed when we derived it from the level slope, and the legend says which, so an
 * estimate never reads as a measurement.
 */
@Composable
fun ChargeCurveChart(
    points: List<ChargeCurvePoint>,
    modifier: Modifier = Modifier,
    levelLabel: String = "Battery %",
    levelUnit: String = "%",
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
                .height(170.dp),
        ) {
            if (points.size < 2) return@Canvas
            val startTs = points.first().ts
            val endTs = points.last().ts
            val spanMs = (endTs - startTs).coerceAtLeast(1L)

            // Left axis: level in percent, on round ten-percent bounds so the ticks read cleanly.
            val levels = points.map { it.levelPercent }
            val dataMin = levels.minOrNull() ?: 0.0
            val dataMax = levels.maxOrNull() ?: 100.0
            var lowLevel = (floor((dataMin - LEVEL_PADDING_PERCENT) / LEVEL_STEP) * LEVEL_STEP)
                .coerceAtLeast(0.0)
            var highLevel = (ceil((dataMax + LEVEL_PADDING_PERCENT) / LEVEL_STEP) * LEVEL_STEP)
                .coerceAtMost(100.0)
            if (highLevel - lowLevel < MIN_LEVEL_SPAN) {
                highLevel = (lowLevel + MIN_LEVEL_SPAN).coerceAtMost(100.0)
                lowLevel = (highLevel - MIN_LEVEL_SPAN).coerceAtLeast(0.0)
            }
            val levelSpan = (highLevel - lowLevel).coerceAtLeast(1.0)

            // Right axis: power, scaled to a round ceiling above the largest reading.
            val maxReading = points.mapNotNull { it.powerKw }.maxOrNull() ?: 0.0
            val maxPower = niceCeil(maxReading.coerceAtLeast(MIN_POWER_SCALE_KW))

            val leftAxisWidth = 32.dp.toPx()
            val rightAxisWidth = if (hasPower) 44.dp.toPx() else 8.dp.toPx()
            val topPad = 10.dp.toPx()
            val bottomAxisHeight = 20.dp.toPx()
            val plotLeft = leftAxisWidth
            val plotRight = size.width - rightAxisWidth
            val plotTop = topPad
            val plotBottom = size.height - bottomAxisHeight
            val plotWidth = (plotRight - plotLeft).coerceAtLeast(1f)
            val plotHeight = (plotBottom - plotTop).coerceAtLeast(1f)

            fun xOf(ts: Long): Float = plotLeft + ((ts - startTs).toFloat() / spanMs.toFloat()) * plotWidth
            fun yOfLevel(level: Double): Float =
                plotBottom - (((level - lowLevel) / levelSpan).toFloat() * plotHeight)
            fun yOfPower(kw: Double): Float = plotBottom - ((kw / maxPower).toFloat() * plotHeight)

            val labelPaint = AndroidPaint().apply {
                isAntiAlias = true
                color = scheme.onSurfaceVariant.toArgb()
                textSize = 9.sp.toPx()
            }
            fun label(text: String, x: Float, y: Float, align: AndroidPaint.Align) {
                labelPaint.textAlign = align
                drawContext.canvas.nativeCanvas.drawText(text, x, y, labelPaint)
            }
            val gridColor = scheme.outlineVariant.copy(alpha = 0.45f)
            val axisColor = scheme.outlineVariant.copy(alpha = 0.9f)

            // Horizontal gridlines and left axis labels at each level tick.
            val levelTicks = listOf(lowLevel, (lowLevel + highLevel) / 2.0, highLevel)
            levelTicks.forEach { tick ->
                val y = yOfLevel(tick)
                drawLine(gridColor, Offset(plotLeft, y), Offset(plotRight, y), strokeWidth = 1.dp.toPx())
                label(
                    "${tick.roundToInt()}$levelUnit",
                    plotLeft - 4.dp.toPx(),
                    y + labelPaint.textSize / 3,
                    AndroidPaint.Align.RIGHT,
                )
            }

            // Right axis labels for power, unit on the top tick only.
            if (hasPower) {
                val powerTicks = listOf(0.0, maxPower / 2.0, maxPower)
                powerTicks.forEachIndexed { index, tick ->
                    val y = yOfPower(tick)
                    if (index > 0) {
                        drawLine(gridColor, Offset(plotLeft, y), Offset(plotRight, y), strokeWidth = 1.dp.toPx())
                    }
                    val text = if (index == powerTicks.lastIndex) {
                        "${formatAxisNumber(tick)} $powerLabel"
                    } else {
                        formatAxisNumber(tick)
                    }
                    label(text, plotRight + 4.dp.toPx(), y + labelPaint.textSize / 3, AndroidPaint.Align.LEFT)
                }
            }

            // Axes and time ticks along the bottom.
            drawLine(axisColor, Offset(plotLeft, plotTop), Offset(plotLeft, plotBottom), strokeWidth = 1.dp.toPx())
            drawLine(axisColor, Offset(plotLeft, plotBottom), Offset(plotRight, plotBottom), strokeWidth = 1.dp.toPx())
            val timeTicks = listOf(startTs, startTs + spanMs / 2, endTs)
            timeTicks.forEachIndexed { index, ts ->
                val x = xOf(ts)
                drawLine(axisColor, Offset(x, plotBottom), Offset(x, plotBottom + 3.dp.toPx()), strokeWidth = 1.dp.toPx())
                val align = when (index) {
                    0 -> AndroidPaint.Align.LEFT
                    timeTicks.lastIndex -> AndroidPaint.Align.RIGHT
                    else -> AndroidPaint.Align.CENTER
                }
                label(
                    TIME_FORMAT.format(Instant.ofEpochMilli(ts)),
                    x,
                    size.height - 4.dp.toPx(),
                    align,
                )
            }

            val levelLine = Path()
            val levelFill = Path()
            points.forEachIndexed { index, point ->
                val x = xOf(point.ts)
                val y = yOfLevel(point.levelPercent)
                if (index == 0) {
                    levelLine.moveTo(x, y)
                    levelFill.moveTo(x, plotBottom)
                    levelFill.lineTo(x, y)
                } else {
                    levelLine.lineTo(x, y)
                    levelFill.lineTo(x, y)
                }
            }
            levelFill.lineTo(xOf(endTs), plotBottom)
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

/** Rounds up to a 1/2/5 x 10^n ceiling so axis ticks land on readable numbers. */
private fun niceCeil(value: Double): Double {
    if (value <= 0.0) return 1.0
    val base = Math.pow(10.0, floor(log10(value)))
    val normalized = value / base
    val nice = when {
        normalized <= 1.0 -> 1.0
        normalized <= 2.0 -> 2.0
        normalized <= 5.0 -> 5.0
        else -> 10.0
    }
    return nice * base
}

private fun formatAxisNumber(value: Double): String {
    val rounded = value.roundToInt()
    return if (value == rounded.toDouble()) {
        rounded.toString()
    } else {
        String.format(java.util.Locale.ROOT, "%.1f", value)
    }
}

private val TIME_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())

private const val LEVEL_PADDING_PERCENT = 2.0
private const val LEVEL_STEP = 10.0
private const val MIN_LEVEL_SPAN = 20.0
private const val MIN_POWER_SCALE_KW = 2.0
