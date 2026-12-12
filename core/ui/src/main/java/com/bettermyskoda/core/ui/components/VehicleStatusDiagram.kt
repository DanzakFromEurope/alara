package com.bettermyskoda.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.bettermyskoda.core.model.StatusSection

/**
 * Minimalist top-down car diagram visualizing locks, doors, windows, bonnet, trunk,
 * sunroof, and lights. Closed/safe subsystems stay calm; any open/alert zone highlights
 * in the theme's error colour.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VehicleStatusDiagram(
    status: StatusSection,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val all = buildMap<String, String> {
        status.overall.forEach { (k, v) -> if (v != null) put(k.lowercase(), v.uppercase()) }
        status.detail.forEach { (k, v) -> if (v != null) put(k.lowercase(), v.uppercase()) }
    }

    fun isOpen(vararg keys: String): Boolean = keys.any { k ->
        val v = all[k] ?: return@any false
        v == "OPEN" || v == "UNLOCKED" || v == "AJAR"
    }

    val locked = all["locked"] == "YES" || all["doorslocked"] == "YES"
    val unlocked = all["locked"] == "NO" || all["doorslocked"] == "NO"
    val bonnetOpen = isOpen("bonnet")
    val trunkOpen = isOpen("trunk")
    val sunroofOpen = isOpen("sunroof")
    val lightsOn = all["lights"] == "ON"
    val anyDoorOpen = isOpen("doors")
    val anyWindowOpen = isOpen("windows")

    val frontLeftOpen = anyDoorOpen || anyWindowOpen || isOpen("doorfrontleft", "windowfrontleft", "frontleft")
    val frontRightOpen = anyDoorOpen || anyWindowOpen || isOpen("doorfrontright", "windowfrontright", "frontright")
    val rearLeftOpen = anyDoorOpen || anyWindowOpen || isOpen("doorrearleft", "windowrearleft", "rearleft")
    val rearRightOpen = anyDoorOpen || anyWindowOpen || isOpen("doorrearright", "windowrearright", "rearright")

    val bodyFill = scheme.surfaceContainerHighest.copy(alpha = 0.65f)
    val bodyStroke = scheme.outline.copy(alpha = 0.7f)
    val glassFill = scheme.onSurface.copy(alpha = 0.10f)
    val okColor = scheme.primary
    val alertColor = scheme.error
    val headlightColor = Color(0xFFFFC107)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier.size(width = 112.dp, height = 168.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                val carW = w * 0.62f
                val carH = h * 0.84f
                val left = (w - carW) / 2f
                val top = (h - carH) / 2f
                val right = left + carW
                val bottom = top + carH

                // Outer car body silhouette
                drawRoundRect(
                    color = bodyFill,
                    topLeft = Offset(left, top),
                    size = Size(carW, carH),
                    cornerRadius = CornerRadius(carW * 0.34f, carW * 0.34f),
                )
                drawRoundRect(
                    color = if (unlocked) alertColor else bodyStroke,
                    topLeft = Offset(left, top),
                    size = Size(carW, carH),
                    cornerRadius = CornerRadius(carW * 0.34f, carW * 0.34f),
                    style = Stroke(width = 2.dp.toPx()),
                )

                // Headlight beams when lights are ON
                if (lightsOn) {
                    val beamL = Path().apply {
                        moveTo(left + carW * 0.16f, top + 2f)
                        lineTo(left - carW * 0.06f, 0f)
                        lineTo(left + carW * 0.34f, 0f)
                        close()
                    }
                    val beamR = Path().apply {
                        moveTo(right - carW * 0.16f, top + 2f)
                        lineTo(right + carW * 0.06f, 0f)
                        lineTo(right - carW * 0.34f, 0f)
                        close()
                    }
                    drawPath(beamL, headlightColor.copy(alpha = 0.38f))
                    drawPath(beamR, headlightColor.copy(alpha = 0.38f))
                }

                // Headlight strips
                drawLine(
                    color = if (lightsOn) headlightColor else okColor.copy(alpha = 0.45f),
                    start = Offset(left + carW * 0.14f, top + carH * 0.05f),
                    end = Offset(left + carW * 0.34f, top + carH * 0.03f),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = if (lightsOn) headlightColor else okColor.copy(alpha = 0.45f),
                    start = Offset(right - carW * 0.34f, top + carH * 0.03f),
                    end = Offset(right - carW * 0.14f, top + carH * 0.05f),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                )

                // Bonnet highlight if open
                if (bonnetOpen) {
                    drawRoundRect(
                        color = alertColor.copy(alpha = 0.32f),
                        topLeft = Offset(left + carW * 0.10f, top + carH * 0.06f),
                        size = Size(carW * 0.80f, carH * 0.17f),
                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                    )
                }

                // Windshield
                drawRoundRect(
                    color = glassFill,
                    topLeft = Offset(left + carW * 0.14f, top + carH * 0.24f),
                    size = Size(carW * 0.72f, carH * 0.15f),
                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                )

                // Roof / Sunroof
                drawRoundRect(
                    color = if (sunroofOpen) alertColor.copy(alpha = 0.38f) else glassFill.copy(alpha = 0.6f),
                    topLeft = Offset(left + carW * 0.22f, top + carH * 0.43f),
                    size = Size(carW * 0.56f, carH * 0.24f),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )
                if (sunroofOpen) {
                    drawRoundRect(
                        color = alertColor,
                        topLeft = Offset(left + carW * 0.22f, top + carH * 0.43f),
                        size = Size(carW * 0.56f, carH * 0.24f),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                        style = Stroke(width = 1.8.dp.toPx()),
                    )
                }

                // Rear glass
                drawRoundRect(
                    color = glassFill,
                    topLeft = Offset(left + carW * 0.18f, top + carH * 0.72f),
                    size = Size(carW * 0.64f, carH * 0.12f),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )

                // Trunk highlight if open
                if (trunkOpen) {
                    drawRoundRect(
                        color = alertColor.copy(alpha = 0.35f),
                        topLeft = Offset(left + carW * 0.12f, bottom - carH * 0.13f),
                        size = Size(carW * 0.76f, carH * 0.11f),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                    )
                }

                // Side door/window indicators (4 zones)
                fun drawDoorIndicator(x: Float, yStart: Float, yEnd: Float, open: Boolean, isLeft: Boolean) {
                    val color = if (open) alertColor else okColor.copy(alpha = 0.45f)
                    val offsetX = if (open) (if (isLeft) -5.dp.toPx() else 5.dp.toPx()) else 0f
                    drawLine(
                        color = color,
                        start = Offset(x + offsetX, yStart),
                        end = Offset(x + offsetX, yEnd),
                        strokeWidth = if (open) 3.5.dp.toPx() else 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                drawDoorIndicator(left - 3.dp.toPx(), top + carH * 0.30f, top + carH * 0.50f, frontLeftOpen, isLeft = true)
                drawDoorIndicator(right + 3.dp.toPx(), top + carH * 0.30f, top + carH * 0.50f, frontRightOpen, isLeft = false)
                drawDoorIndicator(left - 3.dp.toPx(), top + carH * 0.54f, top + carH * 0.73f, rearLeftOpen, isLeft = true)
                drawDoorIndicator(right + 3.dp.toPx(), top + carH * 0.54f, top + carH * 0.73f, rearRightOpen, isLeft = false)
            }

            // Center lock badge on the roof
            Icon(
                imageVector = if (unlocked) Icons.Default.LockOpen else Icons.Default.Lock,
                contentDescription = if (unlocked) "Unlocked" else "Locked",
                tint = if (unlocked) alertColor else okColor,
                modifier = Modifier.size(20.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val pills = buildList {
                when {
                    locked -> add("Locked" to StatusTone.Active)
                    unlocked -> add("Unlocked" to StatusTone.Alert)
                }
                if (bonnetOpen) add("Bonnet open" to StatusTone.Alert)
                if (trunkOpen) add("Trunk open" to StatusTone.Alert)
                if (sunroofOpen) add("Sunroof open" to StatusTone.Alert)
                if (anyDoorOpen) add("Doors open" to StatusTone.Alert)
                if (anyWindowOpen) add("Windows open" to StatusTone.Alert)
                if (lightsOn) add("Lights on" to StatusTone.Alert)
                if (!bonnetOpen && !trunkOpen && !sunroofOpen && !anyDoorOpen && !anyWindowOpen && !lightsOn) {
                    add("All closed" to StatusTone.Active)
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                pills.forEach { (text, tone) -> StatusPill(text, tone) }
            }
            Spacer(Modifier.height(2.dp))
            MicroLabel(
                text = if (unlocked || bonnetOpen || trunkOpen || sunroofOpen || anyDoorOpen || anyWindowOpen || lightsOn) {
                    "Attention needed"
                } else {
                    "All zones secure"
                },
                color = if (unlocked || bonnetOpen || trunkOpen || sunroofOpen || anyDoorOpen || anyWindowOpen || lightsOn) {
                    alertColor
                } else {
                    scheme.onSurfaceVariant
                },
            )
        }
    }
}
