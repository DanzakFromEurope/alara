package com.bettermyskoda.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.bettermyskoda.core.model.StatusSection

/**
 * Sleek top-down car diagram visualizing locks, doors, windows, bonnet, trunk,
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

    val bodyFill = scheme.surfaceContainerHighest.copy(alpha = 0.72f)
    val bodyStroke = scheme.outline.copy(alpha = 0.75f)
    val glassFill = scheme.onSurface.copy(alpha = 0.14f)
    val detailStroke = scheme.onSurface.copy(alpha = 0.16f)
    val okColor = scheme.primary
    val alertColor = scheme.error
    val headlightColor = Color(0xFFFFC107)
    val taillightColor = Color(0xFFE53935)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier.size(width = 116.dp, height = 178.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                val cx = w / 2f
                val carW = w * 0.56f
                val carH = h * 0.86f
                val top = (h - carH) / 2f
                val bottom = top + carH
                val halfW = carW / 2f

                // Tapered automotive body contour (sleek hood, wider fenders, tapered tail)
                val body = Path().apply {
                    moveTo(cx - halfW * 0.58f, top + carH * 0.02f)
                    // Front bumper curve
                    cubicTo(
                        cx - halfW * 0.25f, top,
                        cx + halfW * 0.25f, top,
                        cx + halfW * 0.58f, top + carH * 0.02f,
                    )
                    // Right front fender
                    cubicTo(
                        cx + halfW * 0.96f, top + carH * 0.06f,
                        cx + halfW * 1.02f, top + carH * 0.18f,
                        cx + halfW * 0.98f, top + carH * 0.34f,
                    )
                    // Right body side -> rear haunch
                    cubicTo(
                        cx + halfW * 0.96f, top + carH * 0.58f,
                        cx + halfW * 1.02f, top + carH * 0.76f,
                        cx + halfW * 0.90f, top + carH * 0.92f,
                    )
                    // Rear bumper curve
                    cubicTo(
                        cx + halfW * 0.72f, bottom,
                        cx - halfW * 0.72f, bottom,
                        cx - halfW * 0.90f, top + carH * 0.92f,
                    )
                    // Left rear haunch -> body side
                    cubicTo(
                        cx - halfW * 1.02f, top + carH * 0.76f,
                        cx - halfW * 0.96f, top + carH * 0.58f,
                        cx - halfW * 0.98f, top + carH * 0.34f,
                    )
                    // Left front fender
                    cubicTo(
                        cx - halfW * 1.02f, top + carH * 0.18f,
                        cx - halfW * 0.96f, top + carH * 0.06f,
                        cx - halfW * 0.58f, top + carH * 0.02f,
                    )
                    close()
                }

                // Side mirrors
                val mirrorY = top + carH * 0.29f
                val mirrorW = halfW * 0.26f
                val mirrorH = carH * 0.055f
                drawRoundRect(
                    color = bodyFill,
                    topLeft = Offset(cx - halfW - mirrorW * 0.78f, mirrorY),
                    size = Size(mirrorW, mirrorH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                )
                drawRoundRect(
                    color = bodyStroke,
                    topLeft = Offset(cx - halfW - mirrorW * 0.78f, mirrorY),
                    size = Size(mirrorW, mirrorH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    style = Stroke(width = 1.4.dp.toPx()),
                )
                drawRoundRect(
                    color = bodyFill,
                    topLeft = Offset(cx + halfW - mirrorW * 0.22f, mirrorY),
                    size = Size(mirrorW, mirrorH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                )
                drawRoundRect(
                    color = bodyStroke,
                    topLeft = Offset(cx + halfW - mirrorW * 0.22f, mirrorY),
                    size = Size(mirrorW, mirrorH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    style = Stroke(width = 1.4.dp.toPx()),
                )

                // Fill + stroke main body
                drawPath(body, color = bodyFill)
                drawPath(
                    body,
                    color = if (unlocked) alertColor else bodyStroke,
                    style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round),
                )

                // Headlight beams when lights are ON
                if (lightsOn) {
                    val beamL = Path().apply {
                        moveTo(cx - halfW * 0.62f, top + carH * 0.03f)
                        lineTo(cx - halfW * 0.95f, 0f)
                        lineTo(cx - halfW * 0.22f, 0f)
                        close()
                    }
                    val beamR = Path().apply {
                        moveTo(cx + halfW * 0.62f, top + carH * 0.03f)
                        lineTo(cx + halfW * 0.95f, 0f)
                        lineTo(cx + halfW * 0.22f, 0f)
                        close()
                    }
                    drawPath(beamL, headlightColor.copy(alpha = 0.40f))
                    drawPath(beamR, headlightColor.copy(alpha = 0.40f))
                }

                // LED headlight accents
                drawLine(
                    color = if (lightsOn) headlightColor else okColor.copy(alpha = 0.55f),
                    start = Offset(cx - halfW * 0.72f, top + carH * 0.055f),
                    end = Offset(cx - halfW * 0.32f, top + carH * 0.03f),
                    strokeWidth = 2.6.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = if (lightsOn) headlightColor else okColor.copy(alpha = 0.55f),
                    start = Offset(cx + halfW * 0.32f, top + carH * 0.03f),
                    end = Offset(cx + halfW * 0.72f, top + carH * 0.055f),
                    strokeWidth = 2.6.dp.toPx(),
                    cap = StrokeCap.Round,
                )

                // Rear taillight accents
                drawLine(
                    color = if (lightsOn) taillightColor else taillightColor.copy(alpha = 0.35f),
                    start = Offset(cx - halfW * 0.70f, bottom - carH * 0.035f),
                    end = Offset(cx - halfW * 0.32f, bottom - carH * 0.025f),
                    strokeWidth = 2.4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = if (lightsOn) taillightColor else taillightColor.copy(alpha = 0.35f),
                    start = Offset(cx + halfW * 0.32f, bottom - carH * 0.025f),
                    end = Offset(cx + halfW * 0.70f, bottom - carH * 0.035f),
                    strokeWidth = 2.4.dp.toPx(),
                    cap = StrokeCap.Round,
                )

                // Sculpted hood crease lines (or bonnet alert fill)
                if (bonnetOpen) {
                    val bonnetPath = Path().apply {
                        moveTo(cx - halfW * 0.65f, top + carH * 0.07f)
                        lineTo(cx + halfW * 0.65f, top + carH * 0.07f)
                        lineTo(cx + halfW * 0.78f, top + carH * 0.25f)
                        lineTo(cx - halfW * 0.78f, top + carH * 0.25f)
                        close()
                    }
                    drawPath(bonnetPath, alertColor.copy(alpha = 0.32f))
                } else {
                    drawLine(
                        color = detailStroke,
                        start = Offset(cx - halfW * 0.42f, top + carH * 0.08f),
                        end = Offset(cx - halfW * 0.56f, top + carH * 0.24f),
                        strokeWidth = 1.1.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = detailStroke,
                        start = Offset(cx + halfW * 0.42f, top + carH * 0.08f),
                        end = Offset(cx + halfW * 0.56f, top + carH * 0.24f),
                        strokeWidth = 1.1.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                // Curved panoramic windshield
                val windshield = Path().apply {
                    moveTo(cx - halfW * 0.76f, top + carH * 0.27f)
                    quadraticTo(cx, top + carH * 0.22f, cx + halfW * 0.76f, top + carH * 0.27f)
                    lineTo(cx + halfW * 0.66f, top + carH * 0.41f)
                    quadraticTo(cx, top + carH * 0.38f, cx - halfW * 0.66f, top + carH * 0.41f)
                    close()
                }
                drawPath(windshield, glassFill)

                // Roof / sunroof panel
                val roofTop = top + carH * 0.43f
                val roofH = carH * 0.27f
                if (sunroofOpen) {
                    drawRoundRect(
                        color = alertColor.copy(alpha = 0.32f),
                        topLeft = Offset(cx - halfW * 0.52f, roofTop),
                        size = Size(carW * 0.52f, roofH),
                        cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx()),
                    )
                    drawRoundRect(
                        color = alertColor,
                        topLeft = Offset(cx - halfW * 0.52f, roofTop),
                        size = Size(carW * 0.52f, roofH),
                        cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx()),
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                } else {
                    drawRoundRect(
                        color = detailStroke.copy(alpha = 0.28f),
                        topLeft = Offset(cx - halfW * 0.54f, roofTop),
                        size = Size(carW * 0.54f, roofH),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }

                // Curved rear glass
                val rearGlass = Path().apply {
                    moveTo(cx - halfW * 0.64f, top + carH * 0.73f)
                    quadraticTo(cx, top + carH * 0.76f, cx + halfW * 0.64f, top + carH * 0.73f)
                    lineTo(cx + halfW * 0.72f, top + carH * 0.86f)
                    quadraticTo(cx, top + carH * 0.89f, cx - halfW * 0.72f, top + carH * 0.86f)
                    close()
                }
                drawPath(rearGlass, glassFill)

                // Trunk highlight if open
                if (trunkOpen) {
                    drawRoundRect(
                        color = alertColor.copy(alpha = 0.35f),
                        topLeft = Offset(cx - halfW * 0.72f, bottom - carH * 0.13f),
                        size = Size(carW * 0.72f, carH * 0.10f),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                    )
                }

                // Side door/window indicators (4 subtle curves hugging the fenders)
                fun drawDoorIndicator(side: Float, yStart: Float, yEnd: Float, open: Boolean) {
                    val color = if (open) alertColor else okColor.copy(alpha = 0.40f)
                    val baseX = cx + side * (halfW + 4.dp.toPx())
                    val swingX = if (open) side * 5.dp.toPx() else 0f
                    drawLine(
                        color = color,
                        start = Offset(baseX, yStart),
                        end = Offset(baseX + swingX, yEnd),
                        strokeWidth = if (open) 3.dp.toPx() else 1.8.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                drawDoorIndicator(-1f, top + carH * 0.36f, top + carH * 0.54f, frontLeftOpen)
                drawDoorIndicator(1f, top + carH * 0.36f, top + carH * 0.54f, frontRightOpen)
                drawDoorIndicator(-1f, top + carH * 0.58f, top + carH * 0.75f, rearLeftOpen)
                drawDoorIndicator(1f, top + carH * 0.58f, top + carH * 0.75f, rearRightOpen)
            }

            // Crisp circular lock badge centered on the roof
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(if (unlocked) scheme.errorContainer else scheme.surfaceContainerLowest)
                    .border(
                        width = 1.5.dp,
                        color = if (unlocked) alertColor else okColor.copy(alpha = 0.65f),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (unlocked) Icons.Default.LockOpen else Icons.Default.Lock,
                    contentDescription = if (unlocked) "Unlocked" else "Locked",
                    tint = if (unlocked) alertColor else okColor,
                    modifier = Modifier.size(16.dp),
                )
            }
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
