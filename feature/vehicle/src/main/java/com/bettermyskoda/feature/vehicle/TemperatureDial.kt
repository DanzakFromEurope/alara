package com.bettermyskoda.feature.vehicle

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val START_ANGLE = 135f
private const val SWEEP_ANGLE = 270f

/**
 * Circular temperature control, like the dial in the official app: drag or tap on the
 * ring to pick a target, the value snaps to 0.5 °C steps.
 */
@Composable
fun TemperatureDial(
    value: Double,
    range: ClosedFloatingPointRange<Double>,
    onValueChange: (Double) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Target",
    subtitle: String? = null,
) {
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val thumbColor = MaterialTheme.colorScheme.primaryContainer
    val onThumb = MaterialTheme.colorScheme.onPrimaryContainer
    val latestOnChange by rememberUpdatedState(onValueChange)

    Box(modifier = modifier.fillMaxWidth().height(210.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(range) {
                    detectTapGestures { offset ->
                        pick(offset, size, range, latestOnChange)
                    }
                }
                .pointerInput(range) {
                    detectDragGestures { change, _ ->
                        pick(change.position, size, range, latestOnChange)
                    }
                },
        ) {
            val stroke = 16.dp.toPx()
            val diameter = minOf(this.size.width, this.size.height) - stroke - 12.dp.toPx()
            val topLeft = Offset(
                (this.size.width - diameter) / 2f,
                (this.size.height - diameter) / 2f,
            )
            val arcSize = Size(diameter, diameter)
            val fraction = ((value - range.start) / (range.endInclusive - range.start))
                .toFloat()
                .coerceIn(0f, 1f)

            drawArc(
                color = track,
                startAngle = START_ANGLE,
                sweepAngle = SWEEP_ANGLE,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = primary,
                startAngle = START_ANGLE,
                sweepAngle = SWEEP_ANGLE * fraction,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            // knob
            val radius = diameter / 2f
            val angle = Math.toRadians((START_ANGLE + SWEEP_ANGLE * fraction).toDouble())
            val center = Offset(
                topLeft.x + radius + radius * cos(angle).toFloat(),
                topLeft.y + radius + radius * sin(angle).toFloat(),
            )
            drawCircle(color = thumbColor, radius = stroke * 0.95f, center = center)
            drawCircle(color = onThumb, radius = stroke * 0.32f, center = center)
        }
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                String.format(Locale.ROOT, "%.1f °C", value),
                style = MaterialTheme.typography.displaySmall,
            )
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            subtitle?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Converts a touch position on the ring into a snapped value. */
private fun pick(
    offset: Offset,
    size: IntSize,
    range: ClosedFloatingPointRange<Double>,
    onValueChange: (Double) -> Unit,
) {
    if (size.width == 0 || size.height == 0) return
    val cx = size.width / 2f
    val cy = size.height / 2f
    var degrees = Math.toDegrees(atan2(offset.y - cy, offset.x - cx).toDouble()).toFloat()
    if (degrees < 0f) degrees += 360f
    if (degrees < START_ANGLE) degrees += 360f
    val swept = degrees - START_ANGLE
    val fraction = if (swept > SWEEP_ANGLE) {
        // Bottom 90° dead-zone: snap to whichever end of the arc is closer.
        if (swept > SWEEP_ANGLE + (360f - SWEEP_ANGLE) / 2f) 0f else 1f
    } else {
        (swept / SWEEP_ANGLE).coerceIn(0f, 1f)
    }
    val raw = range.start + fraction * (range.endInclusive - range.start)
    val snapped = (raw * 2).roundToInt() / 2.0
    onValueChange(snapped.coerceIn(range.start, range.endInclusive))
}
