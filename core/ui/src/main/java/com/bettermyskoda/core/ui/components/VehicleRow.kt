package com.bettermyskoda.core.ui.components

import com.bettermyskoda.core.ui.theme.AppIcons

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import com.bettermyskoda.core.model.VehicleLoadResult

/**
 * One car as a plain row: thumb, name, model, plate and the selected chevron/pill.
 * Bordered by its parent card rather than its own, so a card can hold the account too.
 */
@Composable
fun VehicleRow(
    result: VehicleLoadResult,
    accountLabel: String,
    imageLoader: ImageLoader,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    // Normalise the three load states into one row so the layout never jumps between cars.
    val info = when (result) {
        is VehicleLoadResult.Success -> result.info
        is VehicleLoadResult.RateLimited -> result.info
        is VehicleLoadResult.Failure -> null
    }
    // Big line = the name we gave the car in OurSkoda; micro line = the model the API reports.
    val title = accountLabel.ifBlank { info?.name ?: result.vin }
    val model = info?.name?.takeIf { it.isNotBlank() && it != title }
    val meta = when (result) {
        is VehicleLoadResult.Failure -> result.error.message ?: "Unknown error"
        is VehicleLoadResult.RateLimited -> listOfNotNull(
            info?.licensePlate ?: result.vin,
            "quota exhausted — cached",
        ).joinToString("  ·  ")
        is VehicleLoadResult.Success -> result.info.licensePlate ?: result.vin
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (result) {
            is VehicleLoadResult.Failure -> Box(
                modifier = Modifier
                    .size(width = 88.dp, height = 62.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(scheme.errorContainer.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    AppIcons.ErrorOutline,
                    contentDescription = null,
                    modifier = Modifier.size(26.dp),
                    tint = scheme.error,
                )
            }
            else -> VehicleThumb(info?.renderUrl, imageLoader)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (model != null) {
                Spacer(Modifier.height(3.dp))
                MicroLabel(model)
            }
            Spacer(Modifier.height(5.dp))
            Text(
                meta,
                style = MaterialTheme.typography.labelSmall,
                color = if (result is VehicleLoadResult.Failure) scheme.error else scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isSelected) {
            Spacer(Modifier.width(8.dp))
            StatusPill("Current", StatusTone.Active)
        } else {
            Icon(
                AppIcons.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = scheme.onSurfaceVariant.copy(alpha = 0.6f),
            )
        }
    }
}

/** Car render on a tonal tile; falls back to the car glyph when the API has no image. */
@Composable
private fun VehicleThumb(renderUrl: String?, imageLoader: ImageLoader) {
    val tile = Modifier
        .size(width = 88.dp, height = 62.dp)
        .clip(MaterialTheme.shapes.medium)
        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
    if (renderUrl == null) {
        Box(tile, contentAlignment = Alignment.Center) {
            Icon(
                imageVector = AppIcons.DirectionsCar,
                contentDescription = null,
                modifier = Modifier.size(28.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        Box(tile, contentAlignment = Alignment.Center) {
            AsyncImage(
                model = renderUrl,
                imageLoader = imageLoader,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.14f
                        scaleY = 1.14f
                    },
                contentScale = ContentScale.Fit,
            )
        }
    }
}
