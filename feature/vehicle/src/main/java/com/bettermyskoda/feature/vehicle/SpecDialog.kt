package com.bettermyskoda.feature.vehicle

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.bettermyskoda.core.model.VehicleCapacity
import com.bettermyskoda.core.model.VehicleSpec

/**
 * Editor for the details the public API does not expose. Everything is optional; the
 * capacity only feeds the local consumption estimate, and leaving it blank keeps the
 * built-in figure for the model ([defaultCapacity]). The colour named in [detectedColour] was
 * sampled from the render and is only offered as a hint.
 */
@Composable
fun SpecDialog(
    spec: VehicleSpec,
    onDismiss: () -> Unit,
    onSave: (VehicleSpec) -> Unit,
    defaultCapacity: VehicleCapacity? = null,
    detectedColour: String? = null,
) {
    var trim by remember(spec) { mutableStateOf(spec.trim.orEmpty()) }
    var engine by remember(spec) { mutableStateOf(spec.engine.orEmpty()) }
    var colour by remember(spec) { mutableStateOf(spec.colour.orEmpty()) }
    var dimensions by remember(spec) { mutableStateOf(spec.dimensions.orEmpty()) }
    var tank by remember(spec) {
        mutableStateOf(spec.tankCapacityLitres?.let { formatLitres(it) }.orEmpty())
    }
    var price by remember(spec) {
        mutableStateOf(spec.energyPricePerUnit?.let { formatLitres(it) }.orEmpty())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Car details") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "The public API only knows the model name, VIN, plate and mileage. " +
                        "These fields stay on this phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = trim,
                    onValueChange = { trim = it },
                    label = { Text("Trim") },
                    placeholder = { Text("e.g. RS") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = engine,
                    onValueChange = { engine = it },
                    label = { Text("Engine") },
                    placeholder = { Text("e.g. 2.0 TSI 195 kW") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = colour,
                    onValueChange = { colour = it },
                    label = { Text("Colour") },
                    placeholder = { Text(detectedColour ?: "e.g. Graphite Grey") },
                    supportingText = detectedColour?.let { name -> { Text("$name read from the car image") } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = dimensions,
                    onValueChange = { dimensions = it },
                    label = { Text("Dimensions") },
                    placeholder = { Text("e.g. 4689 × 1829 × 1470 mm") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = tank,
                    onValueChange = { input ->
                        tank = input.filter { it.isDigit() || it == '.' || it == ',' }
                    },
                    label = { Text("Tank / battery capacity (l or kWh)") },
                    placeholder = defaultCapacity?.let { cap -> { Text(cap.label) } },
                    supportingText = {
                        Text(
                            if (defaultCapacity != null) {
                                "Nominal ${defaultCapacity.label} for this model — leave blank to keep it"
                            } else {
                                "Used for local consumption & cost estimates"
                            },
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = price,
                    onValueChange = { input ->
                        price = input.filter { it.isDigit() || it == '.' || it == ',' }
                    },
                    label = { Text("Fuel / energy price (optional)") },
                    supportingText = { Text("Price per litre or kWh for cost / 100 km") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        VehicleSpec(
                            trim = trim.ifBlank { null },
                            engine = engine.ifBlank { null },
                            colour = colour.ifBlank { null },
                            dimensions = dimensions.ifBlank { null },
                            tankCapacityLitres = tank.replace(',', '.').toDoubleOrNull(),
                            energyPricePerUnit = price.replace(',', '.').toDoubleOrNull(),
                        ),
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

private fun formatLitres(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()
