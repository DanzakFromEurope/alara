package com.alara.core.ui.components

import com.alara.core.ui.theme.AppIcons

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import com.alara.core.common.formatEpochMs
import com.alara.core.model.Account
import com.alara.core.model.VehicleLoadResult

/**
 * One account as one contained card: its cars, then a footer with the key expiry and the
 * rename action. Nothing about the account floats above the card any more.
 */
@Composable
fun AccountCard(
    account: Account,
    vehicles: List<VehicleLoadResult>,
    imageLoader: ImageLoader,
    onVehicleClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    lastVehicleVin: String? = null,
    isSharedFullControl: Boolean = false,
    onShare: (() -> Unit)? = null,
    onEditLabel: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column {
            if (vehicles.isEmpty()) {
                Text(
                    text = "No vehicles in this account yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
                )
            } else {
                vehicles.forEachIndexed { index, result ->
                    if (index > 0) Hairline()
                    VehicleRow(
                        result = result,
                        accountLabel = account.label,
                        imageLoader = imageLoader,
                        isSelected = result.vin == lastVehicleVin,
                        onClick = { onVehicleClick(result.vin) },
                    )
                }
            }
            Hairline()
            AccountFooter(
                account = account,
                isSharedFullControl = isSharedFullControl,
                onShare = onShare,
                onEditLabel = onEditLabel,
            )
        }
    }
}

/** Key expiry plus share/rename affordances — the account's own metadata, inside the card. */
@Composable
private fun AccountFooter(
    account: Account,
    isSharedFullControl: Boolean,
    onShare: (() -> Unit)?,
    onEditLabel: (() -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    val expiry = account.keyExpiresAtEpochMs
    val expiringSoon = expiry != null && expiry - System.currentTimeMillis() < EXPIRING_SOON_MS
    val isCloudViewOnly = account.id.startsWith("cloud_") || account.label.endsWith(" (Cloud)")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isCloudViewOnly) {
            Icon(
                imageVector = AppIcons.CloudSync,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = scheme.primary,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Shared car · View only",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        } else if (isSharedFullControl) {
            Icon(
                imageVector = AppIcons.CloudSync,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = scheme.primary,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Shared car · Full control",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        } else if (expiry != null) {
            Icon(
                imageVector = AppIcons.Key,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = if (expiringSoon) scheme.error else scheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "key expires ${formatEpochMs(expiry)}" +
                    if (expiringSoon) " — renew it in the MySkoda app" else "",
                style = MaterialTheme.typography.labelSmall,
                color = if (expiringSoon) scheme.error else scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (onShare != null) {
            IconButton(onClick = onShare, modifier = Modifier.size(32.dp)) {
                Icon(
                    AppIcons.Share,
                    contentDescription = "Share car",
                    modifier = Modifier.size(15.dp),
                    tint = scheme.onSurfaceVariant,
                )
            }
        }
        if (onEditLabel != null) {
            IconButton(onClick = onEditLabel, modifier = Modifier.size(32.dp)) {
                Icon(
                    AppIcons.Edit,
                    contentDescription = "Rename account",
                    modifier = Modifier.size(15.dp),
                    tint = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

private const val EXPIRING_SOON_MS = 7L * 24 * 60 * 60 * 1000
