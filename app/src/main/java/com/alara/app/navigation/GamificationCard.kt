package com.alara.app.navigation

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.alara.core.model.GamificationBadge
import com.alara.core.model.GamificationSummary
import com.alara.core.ui.components.Hairline
import com.alara.core.ui.theme.AppIcons
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GamificationCard(
    summary: GamificationSummary,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    var showAllBadges by remember { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    AppIcons.Speed,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = scheme.primary,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "ECO SCORE & BADGES",
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { showAllBadges = true }) {
                    Text("Badges ${summary.unlockedCount}/${summary.badges.size}")
                }
            }

            // Score gauge + tier + active streak
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                EcoScoreGauge(
                    score = summary.ecoScore,
                    tierLabel = summary.tierLabel,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        summary.tierLabel,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        if (summary.currentEcoStreak > 0) {
                            "${summary.currentEcoStreak}-trip eco streak active"
                        } else {
                            "Beat your average to start an eco streak"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    if (summary.bestWeekConsumption != null) {
                        val unit = if (summary.isElectric) "kWh/100 km" else "L/100 km"
                        Text(
                            "Best week: ${String.format(Locale.ROOT, "%.1f", summary.bestWeekConsumption)} $unit",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.primary,
                        )
                    }
                }
            }

            Hairline()

            // Personal Bests 3-column strip (visually centered)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                val bestTripStr = summary.bestTripConsumption?.let {
                    val u = if (summary.isElectric) "kWh" else "L"
                    "${String.format(Locale.ROOT, "%.1f", it)} $u"
                } ?: "—"
                val longestStr = summary.longestTripKm?.let { "$it km" } ?: "—"
                val streakStr = if (summary.bestEcoStreak > 0) "${summary.bestEcoStreak} trips" else "—"

                BestStatCell("BEST TRIP", bestTripStr, Modifier.weight(1f))
                BestStatCell("LONGEST", longestStr, Modifier.weight(1f))
                BestStatCell("BEST STREAK", streakStr, Modifier.weight(1f))
            }

            // Preview of top badges (unlocked first, then closest in-progress)
            val previewBadges = remember(summary.badges) {
                val unlocked = summary.badges.filter { it.unlocked }.takeLast(4)
                val nextUp = summary.badges.filter { !it.unlocked }.sortedByDescending { it.progress }.take(2)
                (unlocked + nextUp).take(5)
            }
            if (previewBadges.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    previewBadges.forEach { badge ->
                        Surface(
                            onClick = { showAllBadges = true },
                            shape = RoundedCornerShape(999.dp),
                            color = if (badge.unlocked) scheme.primaryContainer else scheme.surfaceContainerHigh,
                        ) {
                            Text(
                                if (badge.unlocked) "✓ ${badge.title}" else badge.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (badge.unlocked) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAllBadges) {
        AllBadgesSheet(
            summary = summary,
            onDismiss = { showAllBadges = false },
        )
    }
}

@Composable
private fun EcoScoreGauge(
    score: Int,
    tierLabel: String,
) {
    val scheme = MaterialTheme.colorScheme
    val trackColor = scheme.surfaceContainerHigh
    val arcColor = scheme.primary
    Box(
        modifier = Modifier.size(84.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(84.dp)) {
            val stroke = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = trackColor,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                style = stroke,
            )
            drawArc(
                color = arcColor,
                startAngle = 135f,
                sweepAngle = 270f * (score / 100f).coerceIn(0f, 1f),
                useCenter = false,
                style = stroke,
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "$score",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
            )
            Text(
                "/ 100",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BestStatCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AllBadgesSheet(
    summary: GamificationSummary,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val grouped = remember(summary.badges) { summary.badges.groupBy { it.category } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Badges (${summary.unlockedCount}/${summary.badges.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Eco score ${summary.ecoScore}",
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.primary,
                )
            }
            Hairline()

            grouped.forEach { (category, list) ->
                Text(
                    category.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
                list.forEach { badge ->
                    BadgeRow(badge)
                }
            }
        }
    }
}

@Composable
private fun BadgeRow(badge: GamificationBadge) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (badge.unlocked) scheme.primaryContainer.copy(alpha = 0.45f) else scheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            if (badge.unlocked) scheme.primary.copy(alpha = 0.45f) else scheme.outlineVariant.copy(alpha = 0.6f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (badge.unlocked) "✓ ${badge.title}" else badge.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                    Text(
                        badge.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Text(
                    badge.progressLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (badge.unlocked) scheme.primary else scheme.onSurfaceVariant,
                )
            }
            LinearProgressIndicator(
                progress = { badge.progress },
                modifier = Modifier.fillMaxWidth().height(5.dp),
                color = if (badge.unlocked) scheme.primary else scheme.onSurfaceVariant.copy(alpha = 0.5f),
                trackColor = scheme.surfaceContainerHigh,
            )
        }
    }
}
