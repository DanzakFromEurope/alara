package com.bettermyskoda.feature.vehicle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import com.bettermyskoda.core.ui.components.AppOutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.bettermyskoda.core.model.VehicleCommand
import com.bettermyskoda.core.model.VehicleOperation
import com.bettermyskoda.core.model.VehicleState
import kotlin.math.roundToInt

/** Which parameter dialog is open on the vehicle screen. */
sealed interface CommandDialog {
    data object SetChargingLimit : CommandDialog
    data object SetChargingCurrent : CommandDialog
    data object SetChargeMode : CommandDialog
    data object StartAirConditioning : CommandDialog
    data object StartAuxiliaryHeating : CommandDialog
    data class SetProfileTarget(val profileId: Long, val profileName: String?) : CommandDialog
}

/**
 * Renders the dialog for [dialog], pulling default values from the cached [vehicle]
 * state and vehicle-specific requirements from its [operation] list.
 */
@Composable
fun CommandDialogHost(
    dialog: CommandDialog?,
    vehicle: VehicleState?,
    operation: (String) -> VehicleOperation?,
    outsideCelsius: Double? = null,
    onDismiss: () -> Unit,
    onCommand: (VehicleCommand) -> Unit,
) {
    when (dialog) {
        null -> {}
        is CommandDialog.SetChargingLimit -> {
            val current = vehicle?.charging?.targetSocInPercent
            SocSliderDialog(
                title = "Charge limit",
                initial = (current ?: 80).toFloat(),
                onDismiss = onDismiss,
                onConfirm = { onCommand(VehicleCommand.SetChargingLimit(it.roundToInt())) },
            )
        }
        is CommandDialog.SetChargingCurrent -> {
            val useAmpere = operation("setChargingCurrent")?.hasDependentParameter("maxChargingCurrentAmpere") == true
            if (useAmpere) {
                OptionListDialog(
                    title = "Max charging current",
                    options = listOf("5", "10", "13", "32"),
                    unit = " A",
                    initial = vehicle?.charging?.maxChargeCurrentAcAmpere?.let { "$it" },
                    onDismiss = onDismiss,
                    onConfirm = { onCommand(VehicleCommand.SetChargingCurrent(maxChargingCurrentAmpere = it.toInt())) },
                )
            } else {
                OptionListDialog(
                    title = "Charging current",
                    options = listOf("REDUCED", "MAXIMUM"),
                    unit = "",
                    initial = vehicle?.charging?.maxChargeCurrentAc,
                    onDismiss = onDismiss,
                    onConfirm = { onCommand(VehicleCommand.SetChargingCurrent(chargingCurrent = it)) },
                )
            }
        }
        is CommandDialog.SetChargeMode -> {
            val modes = vehicle?.charging?.availableChargeModes.orEmpty()
            if (modes.isEmpty()) {
                // The car reports no charge modes (e.g. the Citigo) — nothing to pick.
                AlertDialog(
                    onDismissRequest = onDismiss,
                    title = { Text("Charge mode") },
                    text = {
                        Text(
                            "This car doesn't report any charge modes " +
                                "(availableChargeModes is empty), so there is nothing to select — " +
                                "the car manages charging itself."
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = onDismiss) { Text("OK") }
                    },
                )
            } else {
                OptionListDialog(
                    title = "Charge mode",
                    options = modes,
                    unit = "",
                    initial = vehicle?.charging?.preferredChargeMode,
                    onDismiss = onDismiss,
                    onConfirm = { onCommand(VehicleCommand.SetChargeMode(it)) },
                )
            }
        }
        is CommandDialog.StartAirConditioning -> {
            AirConditioningDialog(
                vehicle = vehicle,
                outsideCelsius = outsideCelsius,
                onDismiss = onDismiss,
                onCommand = onCommand,
            )
        }
        is CommandDialog.StartAuxiliaryHeating -> {
            AuxHeatingDialog(
                vehicle = vehicle,
                operation = operation("startAuxiliaryHeating"),
                onDismiss = onDismiss,
                onCommand = onCommand,
            )
        }
        is CommandDialog.SetProfileTarget -> {
            val current = vehicle?.chargingProfiles?.profiles
                ?.find { it.id?.toLong() == dialog.profileId }?.targetSocInPercent
            SocSliderDialog(
                title = "Target SoC — ${dialog.profileName ?: "profile ${dialog.profileId}"}",
                initial = (current ?: 80).toFloat(),
                onDismiss = onDismiss,
                onConfirm = { onCommand(VehicleCommand.SetChargingProfileTargetSoc(dialog.profileId, it.roundToInt())) },
            )
        }
    }
}

@Composable
private fun SocSliderDialog(
    title: String,
    initial: Float,
    onDismiss: () -> Unit,
    onConfirm: (Float) -> Unit,
) = SliderDialog(
    title = title,
    unit = "%",
    valueRange = 50f..100f,
    steps = 4, // 10% steps
    initial = initial.coerceIn(50f, 100f),
    onDismiss = onDismiss,
    onConfirm = onConfirm,
)

@Composable
private fun SliderDialog(
    title: String,
    unit: String,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    initial: Float,
    onDismiss: () -> Unit,
    onConfirm: (Float) -> Unit,
) {
    var value by remember(title) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text(value.formatWith(unit), style = MaterialTheme.typography.titleLarge)
                Slider(
                    value = value,
                    onValueChange = { value = it },
                    valueRange = valueRange,
                    steps = steps,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value) }) { Text("Send") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun OptionListDialog(
    title: String,
    options: List<String>,
    unit: String,
    initial: String?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                options.forEach { option ->
                    val pretty = option.split('_').joinToString(" ") { it.lowercase().replaceFirstChar { c -> c.uppercaseChar() } }
                    TextButton(
                        onClick = { onConfirm(option) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("$pretty$unit" + if (option == initial) "  (current)" else "")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun AirConditioningDialog(
    vehicle: VehicleState?,
    outsideCelsius: Double?,
    onDismiss: () -> Unit,
    onCommand: (VehicleCommand) -> Unit,
) {
    var target by remember {
        mutableStateOf((vehicle?.airConditioning?.targetTemperatureCelsius ?: 22.0).coerceIn(16.0, 30.0))
    }
    var withoutExternalPower by remember {
        mutableStateOf(vehicle?.airConditioning?.withoutExternalPower == true)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Start climate control") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TemperatureDial(
                    value = target,
                    range = 16.0..30.0,
                    onValueChange = { target = it },
                    label = "Target temperature",
                    subtitle = outsideCelsius?.let { "Outside %.1f °C".format(it) },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Without external power",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = withoutExternalPower, onCheckedChange = { withoutExternalPower = it })
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onCommand(
                        VehicleCommand.StartAirConditioning(
                            targetTemperatureCelsius = target,
                            withoutExternalPower = if (withoutExternalPower) true else null,
                        ),
                    )
                },
            ) { Text("Start") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun AuxHeatingDialog(
    vehicle: VehicleState?,
    operation: VehicleOperation?,
    onDismiss: () -> Unit,
    onCommand: (VehicleCommand) -> Unit,
) {
    var temp by remember { mutableStateOf((vehicle?.auxiliaryHeating?.targetTemperatureCelsius ?: 22.0).coerceIn(16.0, 30.0)) }
    var minutes by remember { mutableStateOf(((vehicle?.auxiliaryHeating?.durationInSeconds ?: 600L) / 60).toFloat().coerceIn(5f, 60f)) }
    val needsStartMode = operation?.hasDependentParameter("startMode") == true
    var startMode by remember { mutableStateOf(if (needsStartMode) "HEATING" else null) }
    var spin by remember { mutableStateOf("") }
    val requiresSpin = operation?.requiresSpin == true
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Start auxiliary heating") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TemperatureDial(
                    value = temp,
                    range = 16.0..30.0,
                    onValueChange = { temp = it },
                    label = "Target temperature",
                )
                Text("Duration: ${minutes.roundToInt()} min")
                Slider(value = minutes, onValueChange = { minutes = it }, valueRange = 5f..60f, steps = 10)
                if (needsStartMode) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("HEATING", "VENTILATION").forEach { mode ->
                            FilterChip(
                                selected = startMode == mode,
                                onClick = { startMode = mode },
                                label = { Text(mode.lowercase().replaceFirstChar { it.uppercaseChar() }) },
                            )
                        }
                    }
                }
                if (requiresSpin) {
                    AppOutlinedTextField(
                        value = spin,
                        onValueChange = { spin = it.filter(Char::isDigit).take(6) },
                        label = { Text("S-PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                        supportingText = { Text("Set in the car; sent once, never stored") },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !requiresSpin || spin.isNotBlank(),
                onClick = {
                    onCommand(
                        VehicleCommand.StartAuxiliaryHeating(
                            targetTemperatureCelsius = temp.toDouble(),
                            durationInSeconds = minutes.roundToInt() * 60,
                            startMode = startMode,
                            spin = spin.ifBlank { null },
                        )
                    )
                },
            ) { Text("Send") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

private fun Float.formatWith(unit: String): String {
    val text = if (this == roundToInt().toFloat()) roundToInt().toString() else "%.1f".format(this)
    return "$text$unit"
}
