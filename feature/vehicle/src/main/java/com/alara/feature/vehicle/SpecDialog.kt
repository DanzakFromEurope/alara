package com.alara.feature.vehicle

import com.alara.core.ui.theme.AppIcons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import com.alara.core.ui.components.AppOutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.alara.core.model.SkodaCatalog
import com.alara.core.model.VehicleCapacity
import com.alara.core.model.VehicleSpec
import com.alara.core.model.resolveCapacity

/**
 * Full-width bottom sheet editor for the details the public API does not expose.
 * Uses model- and year-aware dropdown pickers (with custom text entry) for Trim & Engine,
 * a segmented Drivetrain toggle, and a compact 2-column Capacity + Price row.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpecDialog(
    spec: VehicleSpec,
    onDismiss: () -> Unit,
    onSave: (VehicleSpec) -> Unit,
    modelName: String? = null,
    modelYear: Int? = null,
    burnsFuel: Boolean = true,
    defaultCapacity: VehicleCapacity? = null,
    detectedColour: String? = null,
) {
    val catalog = remember(modelName, modelYear) { SkodaCatalog.optionsFor(modelName, modelYear) }
    val knownDrives = listOf("4x4", "FWD", "RWD")
    val initialDrive = remember(spec.engine) {
        knownDrives.firstOrNull { d -> spec.engine?.contains(d, ignoreCase = true) == true }.orEmpty()
    }
    val initialEngineBase = remember(spec.engine, initialDrive) {
        val raw = spec.engine.orEmpty()
        if (initialDrive.isNotBlank()) {
            raw.replace(Regex("\\b${Regex.escape(initialDrive)}\\b", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s+"), " ")
                .trim()
        } else {
            raw
        }
    }

    var trim by remember(spec) { mutableStateOf(spec.trim.orEmpty()) }
    var engine by remember(spec) { mutableStateOf(initialEngineBase) }
    var drivetrain by remember(spec) { mutableStateOf(initialDrive) }
    var colour by remember(spec) { mutableStateOf(spec.colour.orEmpty()) }
    var dimensions by remember(spec) { mutableStateOf(spec.dimensions.orEmpty()) }
    var tank by remember(spec) {
        mutableStateOf(spec.tankCapacityLitres?.let { formatLitres(it) }.orEmpty())
    }
    var price by remember(spec) {
        mutableStateOf(spec.energyPricePerUnit?.let { formatLitres(it) }.orEmpty())
    }

    val combinedEngine = listOf(engine.trim(), drivetrain.trim())
        .filter { it.isNotBlank() }
        .joinToString(" ")
    val liveDefaultCapacity = remember(modelName, burnsFuel, trim, combinedEngine, defaultCapacity) {
        resolveCapacity(
            model = modelName,
            ownerValue = null,
            burnsFuel = burnsFuel,
            trim = trim.ifBlank { null },
            engine = combinedEngine.ifBlank { null },
        ) ?: defaultCapacity
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = buildString {
                    append("Edit car details")
                    modelYear?.let { append(" ($it)") }
                },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "Saved locally on this phone for accurate tank/battery capacity and cost estimates.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            EditableDropdownField(
                label = "Trim",
                value = trim,
                onValueChange = { trim = it },
                options = catalog.trims,
                placeholder = "e.g. Selection, RS",
            )

            EditableDropdownField(
                label = "Engine",
                value = engine,
                onValueChange = { engine = it },
                options = catalog.engines,
                placeholder = "e.g. 2.0 TSI 195 kW",
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Drivetrain",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    catalog.drivetrains.forEachIndexed { index, drive ->
                        SegmentedButton(
                            selected = drivetrain.equals(drive, ignoreCase = true),
                            onClick = { drivetrain = drive },
                            shape = SegmentedButtonDefaults.itemShape(index, catalog.drivetrains.size),
                        ) {
                            Text(drive)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AppOutlinedTextField(
                    value = tank,
                    onValueChange = { input ->
                        tank = input.filter { it.isDigit() || it == '.' || it == ',' }
                    },
                    label = { Text(if (burnsFuel) "Tank (l)" else "Battery (kWh)") },
                    placeholder = liveDefaultCapacity?.let { cap -> { Text(cap.label) } },
                    supportingText = liveDefaultCapacity?.let { cap ->
                        { Text("Default: ${cap.label}") }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                AppOutlinedTextField(
                    value = price,
                    onValueChange = { input ->
                        price = input.filter { it.isDigit() || it == '.' || it == ',' }
                    },
                    label = { Text(if (burnsFuel) "Price / 1 l" else "Price / 1 kWh") },
                    supportingText = { Text("For cost / 100 km") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AppOutlinedTextField(
                    value = colour,
                    onValueChange = { colour = it },
                    label = { Text("Colour") },
                    placeholder = { Text(detectedColour ?: "e.g. Moon White") },
                    supportingText = detectedColour?.let { name -> { Text("From image: $name") } },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                AppOutlinedTextField(
                    value = dimensions,
                    onValueChange = { dimensions = it },
                    label = { Text("Dimensions") },
                    placeholder = { Text(catalog.dimensions ?: "L × W × H") },
                    supportingText = catalog.dimensions?.let { d -> { Text("Default: $d") } },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        onSave(
                            VehicleSpec(
                                trim = trim.ifBlank { null },
                                engine = combinedEngine.ifBlank { null },
                                colour = colour.ifBlank { null },
                                dimensions = dimensions.ifBlank { null },
                                tankCapacityLitres = tank.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 },
                                energyPricePerUnit = price.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 },
                            ),
                        )
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Save")
                }
            }
        }
    }
}

@Composable
private fun EditableDropdownField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    options: List<String>,
    placeholder: String,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        AppOutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            trailingIcon = {
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(AppIcons.ArrowDropDown, contentDescription = "Choose $label")
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.fillMaxWidth(0.88f),
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onValueChange(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

private fun formatLitres(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()
