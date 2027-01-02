package com.alara.feature.garage

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alara.core.ui.components.AppOutlinedTextField
import com.alara.core.ui.components.Hairline
import com.alara.core.ui.theme.AppIcons

/**
 * Collapsible developer card. The API endpoint override is strictly for debug builds
 * ([showEndpointOverride]); the offline demo garage section is available in both debug and
 * release builds once the developer card has been unlocked.
 */
@Composable
fun DeveloperCard(
    apiBaseUrl: String,
    onApply: (String) -> Unit,
    modifier: Modifier = Modifier,
    showEndpointOverride: Boolean = true,
    demoModeActive: Boolean = false,
    onLoadDemoGarage: (() -> Unit)? = null,
    onExitDemoMode: (() -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    var text by remember(apiBaseUrl) { mutableStateOf(apiBaseUrl) }
    val scheme = MaterialTheme.colorScheme

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Developer", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (showEndpointOverride) {
                            "API endpoint override & offline demo mode"
                        } else {
                            "Offline demo mode"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Icon(
                    if (expanded) AppIcons.ExpandLess else AppIcons.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = scheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (showEndpointOverride) {
                        Hairline()
                        AppOutlinedTextField(
                            value = text,
                            onValueChange = { text = it },
                            label = { Text("API base URL") },
                            singleLine = true,
                            supportingText = {
                                Text("Mock server from the emulator: http://10.0.2.2:8080/ — empty/default resets to the real API")
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onApply(text) }) { Text("Apply") }
                            OutlinedButton(
                                onClick = {
                                    val defaultUrl = com.alara.core.storage.SettingsStore.DEFAULT_API_BASE_URL
                                    text = defaultUrl
                                    onApply(defaultUrl)
                                },
                            ) {
                                Text("Reset to real API")
                            }
                        }
                    }

                    if (onLoadDemoGarage != null || onExitDemoMode != null) {
                        Hairline()
                        Text(
                            "Demo mode",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "Loads 3 offline mock cars with sample history, specs, and service " +
                                "entries. Zero network calls, zero API keys — demo cars are " +
                                "excluded from Cloud Sync and sharing.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (demoModeActive) {
                                OutlinedButton(onClick = { onExitDemoMode?.invoke() }) {
                                    Text("Exit demo mode")
                                }
                            } else {
                                Button(onClick = { onLoadDemoGarage?.invoke() }) {
                                    Text("Load demo garage")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
