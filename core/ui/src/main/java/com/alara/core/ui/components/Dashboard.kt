package com.alara.core.ui.components

import com.alara.core.ui.theme.AppIcons

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.ImageLoader
import coil3.compose.AsyncImage

/** One number in a [StatStrip]. */
data class Stat(val label: String, val value: String, val unit: String? = null)

/**
 * Small uppercase caption with wide tracking — the telemetry-style label used above
 * numbers and inside cards instead of another row of body text.
 */
@Composable
fun MicroLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** Big number + unit + caption, three or four across, separated by hairlines. */
@Composable
fun StatStrip(
    stats: List<Stat>,
    modifier: Modifier = Modifier,
    bordered: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = if (bordered) scheme.surfaceContainerLow else Color.Transparent,
        border = if (bordered) BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)) else null,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = if (bordered) 18.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            stats.forEachIndexed { index, stat ->
                if (index > 0) {
                    Box(
                        Modifier
                            .width(1.dp)
                            .height(36.dp)
                            .background(scheme.outlineVariant.copy(alpha = 0.7f)),
                    )
                }
                val hPad = if (stats.size >= 3) 10.dp else 16.dp
                val valueStyle = if (stats.size >= 3) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall
                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = hPad),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            stat.value,
                            style = valueStyle,
                            maxLines = 1,
                            softWrap = false,
                        )
                        stat.unit?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 2.dp, bottom = 2.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    MicroLabel(stat.label)
                }
            }
        }
    }
}

enum class StatusTone { Active, Idle, Alert, Neutral }

/** Small pill with a coloured dot, used in the hero for lock/doors/windows state. */
@Composable
fun StatusPill(
    text: String,
    tone: StatusTone = StatusTone.Neutral,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val dot = when (tone) {
        StatusTone.Active -> scheme.primary
        StatusTone.Idle -> scheme.outline
        StatusTone.Alert -> scheme.error
        StatusTone.Neutral -> scheme.primary.copy(alpha = 0.5f)
    }
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = scheme.surfaceContainerLowest.copy(alpha = if (scheme.background.luminance() > 0.5f) 0.75f else 0.35f),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
            Text(text, style = MaterialTheme.typography.labelSmall, color = scheme.onSurface)
        }
    }
}

/**
 * Brand header for a car: account as eyebrow, name in display type, plate/VIN as
 * micro meta and status pills at the bottom. Uses the API render when available and a
 * large translucent car glyph otherwise, so it never collapses to an empty banner.
 * Callers that already show the car nearby pass [fallbackGlyph] = false.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HeroPanel(
    eyebrow: String?,
    title: String,
    subtitle: String?,
    meta: List<String>,
    modifier: Modifier = Modifier,
    pills: List<Pair<String, StatusTone>> = emptyList(),
    renderUrl: String? = null,
    imageLoader: ImageLoader? = null,
    fallbackGlyph: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.background.luminance() < 0.2f
    // Flat brand block — electric mint by day, emerald at night. No gradient, no glow.
    val heroColor = scheme.primaryContainer
    val heroInk = scheme.onPrimaryContainer

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = heroColor,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Box {
            if (renderUrl != null && imageLoader != null) {
                AsyncImage(
                    model = renderUrl,
                    imageLoader = imageLoader,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = 12.dp, end = 12.dp)
                        .width(168.dp)
                        .height(82.dp),
                )
            } else if (fallbackGlyph) {
                Icon(
                    AppIcons.DirectionsCar,
                    contentDescription = null,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset(x = 42.dp, y = 26.dp)
                        .size(142.dp),
                    tint = heroInk.copy(alpha = if (isDark) 0.16f else 0.10f),
                )
            }

            Column(Modifier.padding(horizontal = 22.dp, vertical = 22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        eyebrow?.takeIf { it.isNotBlank() }?.let {
                            MicroLabel(it, color = heroInk)
                            Spacer(Modifier.height(6.dp))
                        }
                        Text(
                            title,
                            style = MaterialTheme.typography.displayMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        subtitle?.takeIf { it.isNotBlank() && it != title }?.let {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                it,
                                style = MaterialTheme.typography.bodyMedium,
                                color = heroInk.copy(alpha = 0.72f),
                            )
                        }
                    }
                    trailing?.invoke()
                }
                if (meta.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        meta.joinToString("  ·  "),
                        style = MaterialTheme.typography.labelSmall,
                        color = heroInk.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (pills.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    FlowRow(
                        modifier = if (renderUrl != null) Modifier.padding(end = 164.dp) else Modifier,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pills.forEach { (text, tone) -> StatusPill(text, tone) }
                    }
                }
            }
        }
    }
}

/** Left-aligned screen header: optional uppercase eyebrow, big title, trailing action. */
@Composable
fun ScreenTitle(
    title: String,
    modifier: Modifier = Modifier,
    caption: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            caption?.takeIf { it.isNotBlank() }?.let {
                MicroLabel(it)
                Spacer(Modifier.height(4.dp))
            }
            Text(
                title,
                style = MaterialTheme.typography.displayMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing?.invoke()
    }
}

/** Thin hairline used between a card header and its content. */
@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    )
}

/** Muted helper text used inside cards for the "where does this come from" notes. */
@Composable
fun CardNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.Normal,
        modifier = modifier,
    )
}

/**
 * Closing remark under a card's values. A hairline and a gap separate it from the data, and the
 * smallest type keeps it from reading as one more row or competing with the numbers above it.
 *
 * @param divider false for a remark that already sits outside a card, where a rule would read as
 *   part of the page instead of closing the block.
 */
@Composable
fun Footnote(text: String, modifier: Modifier = Modifier, divider: Boolean = true) {
    Column(modifier.fillMaxWidth()) {
        if (divider) {
            Hairline(Modifier.padding(top = 14.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
            fontWeight = FontWeight.Normal,
            lineHeight = 14.sp,
            modifier = Modifier.padding(top = if (divider) 8.dp else 0.dp),
        )
    }
}
