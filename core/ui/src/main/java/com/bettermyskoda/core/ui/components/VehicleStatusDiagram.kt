package com.bettermyskoda.core.ui.components

import com.bettermyskoda.core.ui.theme.AppIcons

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bettermyskoda.core.model.StatusSection
import com.bettermyskoda.core.ui.R

/**
 * Precision top-down Škoda CAD outline visualizing locks, doors, windows, bonnet, trunk,
 * sunroof, and lights. Individual glass panes, clamshell bonnet, tailgate trunk, and
 * full-length door swing arcs highlight in warm orange when open; closed/locked zones
 * stay uniformly calm and theme-aware.
 */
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

    val doorFL = isOpen("doorfrontleft", "frontleftdoor") || (anyDoorOpen && !hasPerZone(all, "door"))
    val doorFR = isOpen("doorfrontright", "frontrightdoor") || (anyDoorOpen && !hasPerZone(all, "door"))
    val doorRL = isOpen("doorrearleft", "rearleftdoor") || (anyDoorOpen && !hasPerZone(all, "door"))
    val doorRR = isOpen("doorrearright", "rearrightdoor") || (anyDoorOpen && !hasPerZone(all, "door"))

    val winFL = isOpen("windowfrontleft", "frontleftwindow") || (anyWindowOpen && !hasPerZone(all, "window"))
    val winFR = isOpen("windowfrontright", "frontrightwindow") || (anyWindowOpen && !hasPerZone(all, "window"))
    val winRL = isOpen("windowrearleft", "rearleftwindow") || (anyWindowOpen && !hasPerZone(all, "window"))
    val winRR = isOpen("windowrearright", "rearrightwindow") || (anyWindowOpen && !hasPerZone(all, "window"))

    val alertColor = Color(0xFFE8743B)
    val carFill = scheme.surfaceContainerLowest
    val carStroke = scheme.onSurface.copy(alpha = 0.72f)
    val detailStroke = scheme.onSurfaceVariant.copy(alpha = 0.52f)
    val glassFill = scheme.surfaceContainerHighest.copy(alpha = 0.78f)
    val glassSideStroke = scheme.onSurfaceVariant.copy(alpha = 0.65f)
    val headlightOnColor = Color(0xFFFFC107)
    val taillightColor = Color(0xFFDE7E7E)

    val hasAlert = unlocked || bonnetOpen || trunkOpen || sunroofOpen || anyDoorOpen || anyWindowOpen || lightsOn

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Left: uniform vertical status tile stack
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            StatusZoneTile(
                iconVector = if (unlocked) AppIcons.LockOpen else AppIcons.Lock,
                title = when {
                    unlocked -> "Unlocked"
                    locked -> "Locked"
                    else -> "Lock"
                },
                subtitle = when {
                    unlocked -> "Attention"
                    locked -> "Secure"
                    else -> "Unknown"
                },
                isAlert = unlocked,
                alertColor = alertColor,
            )
            StatusZoneTile(
                iconRes = R.drawable.ic_vehicle_door,
                title = "Doors",
                subtitle = if (anyDoorOpen) "Open" else "Closed",
                isAlert = anyDoorOpen,
                alertColor = alertColor,
            )
            StatusZoneTile(
                iconRes = R.drawable.ic_vehicle_window,
                title = "Windows",
                subtitle = if (anyWindowOpen) "Open" else "Closed",
                isAlert = anyWindowOpen,
                alertColor = alertColor,
            )
            StatusZoneTile(
                iconRes = R.drawable.ic_vehicle_bonnet,
                title = "Bonnet",
                subtitle = if (bonnetOpen) "Open" else "Closed",
                isAlert = bonnetOpen,
                alertColor = alertColor,
            )
            StatusZoneTile(
                iconRes = R.drawable.ic_vehicle_trunk,
                title = "Trunk",
                subtitle = if (trunkOpen) "Open" else "Closed",
                isAlert = trunkOpen,
                alertColor = alertColor,
            )
            if (lightsOn) {
                StatusZoneTile(
                    iconVector = AppIcons.Highlight,
                    title = "Lights",
                    subtitle = "On",
                    isAlert = true,
                    alertColor = alertColor,
                )
            }
            Spacer(Modifier.height(2.dp))
            MicroLabel(
                text = if (hasAlert) "Attention needed" else "All zones secure",
                color = if (hasAlert) alertColor else scheme.onSurfaceVariant,
            )
        }

        // Right: Precision 260×540 Škoda CAD outline
        Canvas(
            modifier = Modifier.size(width = 148.dp, height = 252.dp),
        ) {
            // Uniform scale to fit 260×540 coordinate space with room for full-length open doors
            val vbW = 360f
            val vbH = 540f
            val scale = minOf(size.width / vbW, size.height / vbH)
            val ox = (size.width - 260f * scale) / 2f
            val oy = (size.height - 540f * scale) / 2f

            fun sx(x: Float) = ox + x * scale
            fun sy(y: Float) = oy + y * scale
            fun sw(w: Float) = (w * scale).coerceAtLeast(1f)

            val bodyOutlineStroke = Stroke(width = sw(1.85f), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val detailLineStroke = Stroke(width = sw(1.15f), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val glassStroke = Stroke(width = sw(1.3f), join = StrokeJoin.Round)
            val glassSideStrokeStyle = Stroke(width = sw(1.15f), join = StrokeJoin.Round)
            val alertStroke = Stroke(width = sw(1.8f), join = StrokeJoin.Round)

            // Main Body Silhouette
            val body = Path().apply {
                moveTo(sx(130f), sy(22f))
                cubicTo(sx(164f), sy(22f), sx(198f), sy(34f), sx(212f), sy(56f))
                cubicTo(sx(224f), sy(76f), sx(226f), sy(112f), sx(224f), sy(148f))
                cubicTo(sx(222f), sy(215f), sx(222f), sy(300f), sx(224f), sy(365f))
                cubicTo(sx(225f), sy(415f), sx(223f), sy(458f), sx(214f), sy(486f))
                cubicTo(sx(206f), sy(508f), sx(170f), sy(517f), sx(130f), sy(517f))
                cubicTo(sx(90f), sy(517f), sx(54f), sy(508f), sx(46f), sy(486f))
                cubicTo(sx(37f), sy(458f), sx(35f), sy(415f), sx(36f), sy(365f))
                cubicTo(sx(38f), sy(300f), sx(38f), sy(215f), sx(36f), sy(148f))
                cubicTo(sx(34f), sy(112f), sx(36f), sy(76f), sx(48f), sy(56f))
                cubicTo(sx(62f), sy(34f), sx(96f), sy(22f), sx(130f), sy(22f))
                close()
            }
            drawPath(body, color = carFill)
            drawPath(body, color = carStroke, style = bodyOutlineStroke)

            // Bonnet open highlight (flush with front bumper curve, wrapping headlights to fender edge)
            if (bonnetOpen) {
                val bonnetHighlight = Path().apply {
                    moveTo(sx(81f), sy(31f))
                    quadraticTo(sx(130f), sy(13f), sx(179f), sy(31f))
                    lineTo(sx(184f), sy(44f))
                    cubicTo(sx(195f), sy(49f), sx(203f), sy(57f), sx(208f), sy(68f))
                    lineTo(sx(213f), sy(64f))
                    cubicTo(sx(224f), sy(84f), sx(226f), sy(116f), sx(224f), sy(148f))
                    lineTo(sx(224f), sy(158f))
                    lineTo(sx(210f), sy(158f))
                    lineTo(sx(208f), sy(148f))
                    quadraticTo(sx(130f), sy(114f), sx(52f), sy(148f))
                    lineTo(sx(50f), sy(158f))
                    lineTo(sx(36f), sy(158f))
                    lineTo(sx(36f), sy(148f))
                    cubicTo(sx(34f), sy(116f), sx(36f), sy(84f), sx(47f), sy(64f))
                    lineTo(sx(52f), sy(68f))
                    cubicTo(sx(57f), sy(57f), sx(65f), sy(49f), sx(76f), sy(44f))
                    close()
                }
                drawPath(bonnetHighlight, color = alertColor.copy(alpha = 0.28f))
                drawPath(bonnetHighlight, color = alertColor, style = alertStroke)
            }

            // Headlights
            val headlightLeft = Path().apply {
                moveTo(sx(47f), sy(64f))
                cubicTo(sx(53f), sy(49f), sx(66f), sy(37f), sx(81f), sy(31f))
                lineTo(sx(76f), sy(44f))
                cubicTo(sx(65f), sy(49f), sx(57f), sy(57f), sx(52f), sy(68f))
                close()
            }
            val headlightRight = Path().apply {
                moveTo(sx(213f), sy(64f))
                cubicTo(sx(207f), sy(49f), sx(194f), sy(37f), sx(179f), sy(31f))
                lineTo(sx(184f), sy(44f))
                cubicTo(sx(195f), sy(49f), sx(203f), sy(57f), sx(208f), sy(68f))
                close()
            }
            if (lightsOn) {
                drawPath(headlightLeft, color = headlightOnColor.copy(alpha = 0.55f))
                drawPath(headlightRight, color = headlightOnColor.copy(alpha = 0.55f))
            }
            drawPath(headlightLeft, color = if (lightsOn) headlightOnColor else detailStroke, style = detailLineStroke)
            drawPath(headlightRight, color = if (lightsOn) headlightOnColor else detailStroke, style = detailLineStroke)

            // Hood Powerdome & Character Lines
            drawCubic(sx(116f), sy(32f), sx(115f), sy(62f), sx(113f), sy(94f), sx(111f), sy(128f), detailStroke, detailLineStroke)
            drawCubic(sx(144f), sy(32f), sx(145f), sy(62f), sx(147f), sy(94f), sx(149f), sy(128f), detailStroke, detailLineStroke)
            drawCubic(sx(78f), sy(46f), sx(65f), sy(76f), sx(56f), sy(112f), sx(52f), sy(146f), detailStroke, detailLineStroke)
            drawCubic(sx(182f), sy(46f), sx(195f), sy(76f), sx(204f), sy(112f), sx(208f), sy(146f), detailStroke, detailLineStroke)
            drawCubic(sx(46f), sy(86f), sx(42f), sy(112f), sx(41f), sy(136f), sx(43f), sy(158f), detailStroke.copy(alpha = 0.30f), detailLineStroke)
            drawCubic(sx(214f), sy(86f), sx(218f), sy(112f), sx(219f), sy(136f), sx(217f), sy(158f), detailStroke.copy(alpha = 0.30f), detailLineStroke)

            // Windshield
            val windshield = Path().apply {
                moveTo(sx(52f), sy(148f))
                quadraticTo(sx(130f), sy(114f), sx(208f), sy(148f))
                lineTo(sx(196f), sy(204f))
                quadraticTo(sx(130f), sy(192f), sx(64f), sy(204f))
                close()
            }
            drawPath(windshield, color = glassFill)
            drawPath(windshield, color = carStroke, style = glassStroke)

            // Sunroof highlight if open
            if (sunroofOpen) {
                drawRoundRect(
                    color = alertColor.copy(alpha = 0.25f),
                    topLeft = Offset(sx(82f), sy(226f)),
                    size = Size(96f * scale, 120f * scale),
                    cornerRadius = CornerRadius(10f * scale, 10f * scale),
                )
                drawRoundRect(
                    color = alertColor,
                    topLeft = Offset(sx(82f), sy(226f)),
                    size = Size(96f * scale, 120f * scale),
                    cornerRadius = CornerRadius(10f * scale, 10f * scale),
                    style = detailLineStroke,
                )
            }

            // Roof side rails, straight tailgate seam, and spoiler
            drawCubic(sx(64f), sy(204f), sx(62f), sy(275f), sx(63f), sy(355f), sx(68f), sy(424f), detailStroke, detailLineStroke)
            drawCubic(sx(196f), sy(204f), sx(198f), sy(275f), sx(197f), sy(355f), sx(192f), sy(424f), detailStroke, detailLineStroke)
            drawLine(detailStroke, Offset(sx(68f), sy(424f)), Offset(sx(192f), sy(424f)), strokeWidth = sw(1.15f), cap = StrokeCap.Round)
            val spoiler = Path().apply {
                moveTo(sx(68f), sy(424f))
                lineTo(sx(68f), sy(444f))
                quadraticTo(sx(130f), sy(460f), sx(192f), sy(444f))
                lineTo(sx(192f), sy(424f))
            }
            drawPath(spoiler, color = detailStroke, style = detailLineStroke)

            // Side Windows (Left & Right)
            fun drawSidePane(path: Path, open: Boolean) {
                drawPath(path, color = if (open) alertColor.copy(alpha = 0.34f) else glassFill)
                drawPath(path, color = if (open) alertColor else glassSideStroke, style = glassSideStrokeStyle)
            }

            // Left panes
            drawSidePane(
                Path().apply {
                    moveTo(sx(48f), sy(164f))
                    lineTo(sx(59f), sy(204f))
                    cubicTo(sx(58f), sy(228f), sx(58f), sy(252f), sx(58f), sy(272f))
                    lineTo(sx(44f), sy(272f))
                    cubicTo(sx(44f), sy(236f), sx(45f), sy(198f), sx(48f), sy(164f))
                    close()
                },
                open = winFL,
            )
            drawSidePane(
                Path().apply {
                    moveTo(sx(44f), sy(278f))
                    lineTo(sx(58f), sy(278f))
                    cubicTo(sx(58f), sy(312f), sx(58f), sy(346f), sx(60f), sy(374f))
                    lineTo(sx(46f), sy(378f))
                    cubicTo(sx(44f), sy(346f), sx(44f), sy(312f), sx(44f), sy(278f))
                    close()
                },
                open = winRL,
            )
            drawSidePane(
                Path().apply {
                    moveTo(sx(46f), sy(384f))
                    lineTo(sx(60f), sy(380f))
                    cubicTo(sx(61f), sy(400f), sx(62f), sy(418f), sx(63f), sy(434f))
                    lineTo(sx(50f), sy(450f))
                    cubicTo(sx(48f), sy(429f), sx(47f), sy(407f), sx(46f), sy(384f))
                    close()
                },
                open = false,
            )

            // Right panes
            drawSidePane(
                Path().apply {
                    moveTo(sx(212f), sy(164f))
                    lineTo(sx(201f), sy(204f))
                    cubicTo(sx(202f), sy(228f), sx(202f), sy(252f), sx(202f), sy(272f))
                    lineTo(sx(216f), sy(272f))
                    cubicTo(sx(216f), sy(236f), sx(215f), sy(198f), sx(212f), sy(164f))
                    close()
                },
                open = winFR,
            )
            drawSidePane(
                Path().apply {
                    moveTo(sx(216f), sy(278f))
                    lineTo(sx(202f), sy(278f))
                    cubicTo(sx(202f), sy(312f), sx(202f), sy(346f), sx(200f), sy(374f))
                    lineTo(sx(214f), sy(378f))
                    cubicTo(sx(216f), sy(346f), sx(216f), sy(312f), sx(216f), sy(278f))
                    close()
                },
                open = winRR,
            )
            drawSidePane(
                Path().apply {
                    moveTo(sx(214f), sy(384f))
                    lineTo(sx(200f), sy(380f))
                    cubicTo(sx(199f), sy(400f), sx(198f), sy(418f), sx(197f), sy(434f))
                    lineTo(sx(210f), sy(450f))
                    cubicTo(sx(212f), sy(429f), sx(213f), sy(407f), sx(214f), sy(384f))
                    close()
                },
                open = false,
            )

            // Side Mirrors (tucked into A-pillar / window corner, drawn on top)
            val mirrorLeft = Path().apply {
                moveTo(sx(43f), sy(165f))
                cubicTo(sx(29f), sy(166f), sx(15f), sy(174f), sx(11f), sy(183f))
                cubicTo(sx(10f), sy(186f), sx(13f), sy(187f), sx(19f), sy(185f))
                lineTo(sx(43f), sy(179f))
                close()
            }
            val mirrorRight = Path().apply {
                moveTo(sx(217f), sy(165f))
                cubicTo(sx(231f), sy(166f), sx(245f), sy(174f), sx(249f), sy(183f))
                cubicTo(sx(250f), sy(186f), sx(247f), sy(187f), sx(241f), sy(185f))
                lineTo(sx(217f), sy(179f))
                close()
            }
            drawPath(mirrorLeft, color = carFill)
            drawPath(mirrorLeft, color = carStroke, style = bodyOutlineStroke)
            drawPath(mirrorRight, color = carFill)
            drawPath(mirrorRight, color = carStroke, style = bodyOutlineStroke)

            // Rear Window / Tailgate Glass (concentric with rear bumper)
            val rearWindow = Path().apply {
                moveTo(sx(68f), sy(444f))
                quadraticTo(sx(130f), sy(460f), sx(192f), sy(444f))
                lineTo(sx(200f), sy(493f))
                cubicTo(sx(188f), sy(503f), sx(164f), sy(509f), sx(130f), sy(509f))
                cubicTo(sx(96f), sy(509f), sx(72f), sy(503f), sx(60f), sy(493f))
                close()
            }
            drawPath(rearWindow, color = glassFill)
            drawPath(rearWindow, color = carStroke, style = glassStroke)

            // Trunk open overlay (roof seam + spoiler + rear window + tailgate lip)
            if (trunkOpen) {
                val trunkHighlight = Path().apply {
                    moveTo(sx(68f), sy(424f))
                    lineTo(sx(192f), sy(424f))
                    lineTo(sx(192f), sy(444f))
                    lineTo(sx(202f), sy(502f))
                    cubicTo(sx(188f), sy(511f), sx(162f), sy(517f), sx(130f), sy(517f))
                    cubicTo(sx(98f), sy(517f), sx(72f), sy(511f), sx(58f), sy(502f))
                    lineTo(sx(68f), sy(444f))
                    close()
                }
                drawPath(trunkHighlight, color = alertColor.copy(alpha = 0.28f))
                drawPath(trunkHighlight, color = alertColor, style = alertStroke)
            }

            // Taillights
            val tailStroke = Stroke(width = sw(2.4f), cap = StrokeCap.Round)
            val tailColor = if (lightsOn) Color(0xFFE53935) else taillightColor
            drawCubic(sx(48f), sy(488f), sx(56f), sy(504f), sx(74f), sy(512f), sx(98f), sy(515f), tailColor, tailStroke)
            drawCubic(sx(212f), sy(488f), sx(204f), sy(504f), sx(186f), sy(512f), sx(162f), sy(515f), tailColor, tailStroke)

            // Full-length open door swing indicators
            fun drawOpenDoorSwing(left: Boolean, hingeY: Float, doorLen: Float) {
                val baseX = sx(if (left) 36f else 224f)
                val swingDx = doorLen * 0.60f
                val swingDy = doorLen * 0.80f
                val tipX = sx(if (left) 36f - swingDx else 224f + swingDx)
                val y0 = sy(hingeY)
                val y1 = sy(hingeY + swingDy)
                drawLine(
                    color = alertColor,
                    start = Offset(baseX, y0),
                    end = Offset(tipX, y1),
                    strokeWidth = sw(3.6f),
                    cap = StrokeCap.Round,
                )
                val arcPath = Path().apply {
                    moveTo(baseX, sy(hingeY + doorLen))
                    quadraticTo((baseX + tipX) / 2f, sy(hingeY + doorLen * 0.96f), tipX, y1)
                }
                drawPath(
                    arcPath,
                    color = alertColor.copy(alpha = 0.45f),
                    style = Stroke(
                        width = sw(1.5f),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f * scale, 5f * scale)),
                    ),
                )
            }
            if (doorFL) drawOpenDoorSwing(left = true, hingeY = 168f, doorLen = 104f)
            if (doorFR) drawOpenDoorSwing(left = false, hingeY = 168f, doorLen = 104f)
            if (doorRL) drawOpenDoorSwing(left = true, hingeY = 278f, doorLen = 96f)
            if (doorRR) drawOpenDoorSwing(left = false, hingeY = 278f, doorLen = 96f)
        }
    }
}

private fun hasPerZone(all: Map<String, String>, prefix: String): Boolean =
    all.keys.any { k ->
        k.contains(prefix) && (k.contains("front") || k.contains("rear") || k.contains("left") || k.contains("right"))
    }

private fun DrawScope.drawCubic(
    x0: Float,
    y0: Float,
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float,
    x3: Float,
    y3: Float,
    color: Color,
    style: Stroke,
) {
    val p = Path().apply {
        moveTo(x0, y0)
        cubicTo(x1, y1, x2, y2, x3, y3)
    }
    drawPath(p, color = color, style = style)
}

@Composable
private fun StatusZoneTile(
    title: String,
    subtitle: String,
    isAlert: Boolean,
    alertColor: Color,
    iconVector: ImageVector? = null,
    @DrawableRes iconRes: Int? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val tint = if (isAlert) alertColor else scheme.onSurfaceVariant
    val container = if (isAlert) alertColor.copy(alpha = 0.14f) else scheme.surfaceContainerHigh
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            modifier = Modifier.size(34.dp),
            shape = RoundedCornerShape(10.dp),
            color = container,
            border = if (isAlert) BorderStroke(1.dp, alertColor.copy(alpha = 0.65f)) else null,
        ) {
            Box(contentAlignment = Alignment.Center) {
                when {
                    iconRes != null -> Icon(
                        painter = painterResource(iconRes),
                        contentDescription = title,
                        tint = tint,
                        modifier = Modifier.size(18.dp),
                    )
                    iconVector != null -> Icon(
                        imageVector = iconVector,
                        contentDescription = title,
                        tint = tint,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (isAlert) alertColor else scheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}
