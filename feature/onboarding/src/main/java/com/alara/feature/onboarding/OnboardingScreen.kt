package com.alara.feature.onboarding

import com.alara.core.ui.theme.AppIcons

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import com.alara.core.ui.components.AppOutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alara.core.model.SkodaCatalog
import com.alara.core.model.VinValidator

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    viewModel: OnboardingViewModel = viewModel(),
    onNavigateUp: () -> Unit,
    onDone: () -> Unit,
) {
    val state = viewModel.state
    val context = LocalContext.current

    LaunchedEffect(state.saved) {
        if (state.saved) onDone()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Add car") },
                navigationIcon = {
                    IconButton(onClick = onNavigateUp) {
                        Icon(AppIcons.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                // Ahead of the scroll so the viewport shrinks with the keyboard and the
                // focused field can be scrolled above it.
                .imePadding()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Add a car. In the official MySkoda app, create a Public API key for this " +
                    "vehicle (Profile → Smart home → API keys — one key per vehicle), paste it here " +
                    "with the VIN, and verify. The key is stored encrypted on this device only. " +
                    "Repeat for every car, across all your MySkoda accounts.",
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, API_DOCS_URL.toUri())
                    runCatching { context.startActivity(intent) }
                },
                modifier = Modifier.align(Alignment.Start),
            ) {
                Text("API documentation")
                Spacer(Modifier.width(4.dp))
                Icon(AppIcons.OpenInNew, contentDescription = null, Modifier.size(16.dp))
            }

            AppOutlinedTextField(
                value = state.label,
                onValueChange = viewModel::onLabelChange,
                label = { Text("Car label (optional)") },
                placeholder = { Text("e.g. Enyaq — dad") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            var showApiKey by remember { mutableStateOf(false) }
            AppOutlinedTextField(
                value = state.apiKey,
                onValueChange = viewModel::onApiKeyChange,
                label = { Text("API key") },
                singleLine = true,
                visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    autoCorrectEnabled = false,
                ),
                trailingIcon = {
                    IconButton(onClick = { showApiKey = !showApiKey }) {
                        Icon(
                            if (showApiKey) AppIcons.VisibilityOff else AppIcons.Visibility,
                            contentDescription = if (showApiKey) "Hide API key" else "Show API key",
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            val vinDetails = state.parsedVins.singleOrNull()?.let { VinValidator.decode(it) }
            val vinLooksWrong = vinDetails == null &&
                state.parsedVins.any { it.length >= 17 } &&
                state.parsedVins.any { !VinValidator.isValid(it) }
            AppOutlinedTextField(
                value = state.vinsText,
                onValueChange = { viewModel.onVinsChange(it.uppercase()) },
                label = { Text("Vehicle VIN") },
                placeholder = { Text("17-character VIN") },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Characters,
                ),
                isError = vinLooksWrong,
                supportingText = {
                    Text(
                        when {
                            vinDetails != null -> vinDetails.summary
                            vinLooksWrong -> "Not a VIN — 17 characters, no I, O or Q"
                            else -> "17 characters, e.g. TMBJJ9NY0P6012345 — shown in the MySkoda app under the car's details"
                        },
                    )
                },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = viewModel::verify,
                    enabled = state.canVerify,
                ) {
                    if (state.isVerifying) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Verify vehicles")
                }
            }

            if (state.error != null) {
                Text(
                    text = state.error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            state.checks.forEach { check ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    when (check.status) {
                        VinCheckStatus.CHECKING -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        VinCheckStatus.OK -> Icon(
                            AppIcons.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        VinCheckStatus.FAILED -> Icon(
                            AppIcons.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(check.vin, style = MaterialTheme.typography.bodyMedium)
                        val subtitle = check.name ?: check.error
                        if (subtitle != null) {
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (check.status == VinCheckStatus.OK) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                            )
                        }
                    }
                }
            }

            if (state.isVerified) {
                val firstOk = state.checks.firstOrNull { it.status == VinCheckStatus.OK }
                val decodedYear = firstOk?.vin?.let { VinValidator.decode(it)?.modelYear }
                val catalog = remember(firstOk?.name, decodedYear) {
                    SkodaCatalog.optionsFor(firstOk?.name, decodedYear)
                }
                LaunchedEffect(catalog) {
                    if (catalog.drivetrains.size == 1 && state.drivetrain.isBlank()) {
                        viewModel.onDrivetrainChange(catalog.drivetrains.first())
                    }
                    if (catalog.engines.size == 1 && state.engine.isBlank()) {
                        viewModel.onEngineChange(catalog.engines.first())
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text(
                    buildString {
                        append("Vehicle specification")
                        decodedYear?.let { append(" ($it)") }
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "Škoda's API doesn't expose trim or drivetrain — pick yours so tank/battery size and estimates are accurate.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Text("1. Trim", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    catalog.trims.forEach { preset ->
                        FilterChip(
                            selected = state.trim.equals(preset, ignoreCase = true),
                            onClick = { viewModel.onTrimChange(preset) },
                            label = { Text(preset) },
                        )
                    }
                }
                AppOutlinedTextField(
                    value = state.trim,
                    onValueChange = viewModel::onTrimChange,
                    label = { Text("Trim (or type custom)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (state.trim.isNotBlank()) {
                    Text("2. Engine", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        catalog.engines.forEach { preset ->
                            FilterChip(
                                selected = state.engine.equals(preset, ignoreCase = true),
                                onClick = { viewModel.onEngineChange(preset) },
                                label = { Text(preset) },
                            )
                        }
                    }
                    AppOutlinedTextField(
                        value = state.engine,
                        onValueChange = viewModel::onEngineChange,
                        label = { Text("Engine (or type custom)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (state.trim.isNotBlank() && state.engine.isNotBlank()) {
                    Text("3. Drivetrain", style = MaterialTheme.typography.labelLarge)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        catalog.drivetrains.forEachIndexed { index, drive ->
                            SegmentedButton(
                                selected = state.drivetrain == drive,
                                onClick = { viewModel.onDrivetrainChange(drive) },
                                shape = SegmentedButtonDefaults.itemShape(index, catalog.drivetrains.size),
                            ) {
                                Text(drive)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = viewModel::save,
                    enabled = state.canSave,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (state.isSaving) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Add car")
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

private const val API_DOCS_URL = "https://public.api.connect.skoda-auto.cz/docs"
