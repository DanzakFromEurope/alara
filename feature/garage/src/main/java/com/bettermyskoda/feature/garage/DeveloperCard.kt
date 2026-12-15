package com.bettermyskoda.feature.garage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import com.bettermyskoda.core.ui.components.AppOutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Debug-only card to override the API base URL (e.g. the local mock server). */
@Composable
fun DeveloperCard(
    apiBaseUrl: String,
    onApply: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by remember(apiBaseUrl) { mutableStateOf(apiBaseUrl) }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Developer", style = MaterialTheme.typography.titleLarge)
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
                        val defaultUrl = com.bettermyskoda.core.storage.SettingsStore.DEFAULT_API_BASE_URL
                        text = defaultUrl
                        onApply(defaultUrl)
                    },
                ) {
                    Text("Reset to real API")
                }
            }
        }
    }
}
