package com.alara.app.navigation

import com.alara.core.ui.theme.AppIcons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Garage
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.alara.app.AlaraApplication
import com.alara.app.data.DemoModeManager
import com.alara.app.data.UpdateChecker
import com.alara.app.sync.SmartAlertManager
import com.alara.app.sync.SmartAlertSettings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alara.app.BuildConfig
import com.alara.core.data.VehicleRepository
import com.alara.core.model.AppCurrency
import com.alara.core.model.DistanceUnit
import com.alara.core.model.ThemeMode
import com.alara.core.storage.SettingsStore
import com.alara.core.ui.components.CardNote
import com.alara.core.ui.components.Hairline
import com.alara.core.ui.components.MicroLabel
import com.alara.core.ui.components.ScreenTitle
import com.alara.core.ui.components.ScrollToTopButton
import com.alara.feature.garage.DeveloperCard
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = viewModel(),
    isDebug: Boolean = false,
    onOpenGarage: () -> Unit = {},
) {
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var showHelpScreen by remember { mutableStateOf(false) }
    var showDeveloperCard by remember { mutableStateOf(false) }
    var versionTapCount by remember { mutableStateOf(0) }
    val context = LocalContext.current
    val githubUpdate by UpdateChecker.visibleGithubRelease.collectAsState()
    LaunchedEffect(viewModel.snackbar) {
        viewModel.snackbar?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }
    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        topBar = { ScreenTitle("Settings", caption = "App & accounts") },
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = 84.dp),
            )
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 6.dp, bottom = 160.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val updateRelease = githubUpdate
                if (updateRelease != null) {
                    item(key = "update-banner") {
                        val scheme = MaterialTheme.colorScheme
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clickable {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(updateRelease.url)),
                                        )
                                    }
                                },
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
                            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    AppIcons.OpenInNew,
                                    contentDescription = null,
                                    tint = scheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "Alara ${updateRelease.tag} is available",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        "Tap to view the GitHub release",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                                androidx.compose.material3.IconButton(
                                    onClick = {
                                        UpdateChecker.dismissGithubRelease(context, updateRelease.tag)
                                    },
                                ) {
                                    Icon(
                                        AppIcons.Close,
                                        contentDescription = "Dismiss update banner",
                                        tint = scheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                item {
                    val scheme = MaterialTheme.colorScheme
                    Card(
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null,
                            ) {
                                versionTapCount += 1
                                if (versionTapCount >= 7) {
                                    versionTapCount = 0
                                    showDeveloperCard = !showDeveloperCard
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            if (showDeveloperCard) "Developer options enabled"
                                            else "Developer options hidden",
                                        )
                                    }
                                }
                            },
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
                    ) {
                        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                            Text("Alara", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(3.dp))
                            MicroLabel("Version ${BuildConfig.VERSION_NAME}")
                            Spacer(Modifier.height(12.dp))
                            Hairline()
                            Spacer(Modifier.height(10.dp))
                            CardNote(
                                "Family garage for the MySkoda public API. API keys are stored " +
                                    "encrypted on this device, one per car.",
                            )
                        }
                    }
                }
                item {
                    Card(
                        onClick = onOpenGarage,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        AppIcons.Garage,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text("Garage", style = MaterialTheme.typography.titleLarge)
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "Manage your cars, API keys, and add vehicles",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                AppIcons.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                item {
                    val widgetContext = LocalContext.current
                    AppearanceCard(
                        mode = viewModel.themeMode,
                        onSelect = {
                            viewModel.applyThemeMode(it)
                            com.alara.app.widget.VehicleWidgetProvider.requestUpdate(widgetContext)
                        },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                item {
                    UnitsCard(
                        unit = viewModel.distanceUnit,
                        onSelect = viewModel::applyDistanceUnit,
                        currency = viewModel.homeCurrency,
                        onSelectCurrency = viewModel::applyHomeCurrency,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                item {
                    WidgetSettingsCard(
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                item {
                    SmartAlertsCard(
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                item {
                    CloudSyncCard(
                        onSnackbar = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                if (showDeveloperCard) {
                    item {
                        val container = remember(context) {
                            (context.applicationContext as AlaraApplication).container
                        }
                        var demoModeActive by remember {
                            mutableStateOf(DemoModeManager.isActive(context))
                        }
                        DeveloperCard(
                            apiBaseUrl = viewModel.apiBaseUrl,
                            onApply = viewModel::applyApiBaseUrl,
                            showEndpointOverride = isDebug,
                            demoModeActive = demoModeActive,
                            onLoadDemoGarage = {
                                scope.launch {
                                    runCatching {
                                        DemoModeManager.loadDemoGarage(context, container)
                                    }.onSuccess {
                                        demoModeActive = true
                                        snackbarHostState.showSnackbar(
                                            "Demo garage loaded — 3 offline cars",
                                        )
                                    }.onFailure { e ->
                                        snackbarHostState.showSnackbar(
                                            "Could not load demo garage: ${e.message}",
                                        )
                                    }
                                }
                            },
                            onExitDemoMode = {
                                scope.launch {
                                    runCatching {
                                        DemoModeManager.exitDemoMode(context, container)
                                    }.onSuccess {
                                        demoModeActive = false
                                        snackbarHostState.showSnackbar(
                                            "Demo mode off — demo cars removed",
                                        )
                                    }.onFailure { e ->
                                        snackbarHostState.showSnackbar(
                                            "Could not exit demo mode: ${e.message}",
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
                item {
                    val scheme = MaterialTheme.colorScheme
                    Card(
                        onClick = { showHelpScreen = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                AppIcons.Info,
                                contentDescription = null,
                                tint = scheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Help & guides",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "Cloud sync, family sharing, battery & smart charging",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                AppIcons.ChevronRight,
                                contentDescription = null,
                                tint = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            if (showHelpScreen) {
                HelpScreenDialog(onDismiss = { showHelpScreen = false })
            }
            ScrollToTopButton(
                listState = listState,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/** App theme selector (System, MB Light, MB Dark, Mamba Lime, Italy Blue). */
@Composable
private fun WidgetSettingsCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var climateTemp by remember { mutableStateOf(com.alara.app.widget.WidgetPrefs.loadClimateTemp(context)) }

    fun updateTemp(next: Double) {
        val clamped = next.coerceIn(16.0, 28.0)
        climateTemp = clamped
        com.alara.app.widget.WidgetPrefs.saveClimateTemp(context, clamped)
        com.alara.app.widget.VehicleWidgetProvider.requestUpdate(context)
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    AppIcons.Thermostat,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    "Home screen widgets",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Quick climate target",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "Used by the one-tap Climate button on widgets",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    androidx.compose.material3.IconButton(
                        onClick = { updateTemp(climateTemp - 0.5) },
                        enabled = climateTemp > 16.0,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(AppIcons.Remove, "Decrease temperature", Modifier.size(18.dp))
                    }
                    Text(
                        String.format(java.util.Locale.ROOT, "%.1f°C", climateTemp),
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.primary,
                    )
                    androidx.compose.material3.IconButton(
                        onClick = { updateTemp(climateTemp + 0.5) },
                        enabled = climateTemp < 28.0,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(AppIcons.Add, "Increase temperature", Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun AppearanceCard(
    mode: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    AppIcons.DarkMode,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = scheme.primary,
                )
                Spacer(Modifier.width(10.dp))
                Text("Appearance", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.height(12.dp))
            Hairline()
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { entry ->
                    val selected = mode == entry
                    androidx.compose.material3.Surface(
                        onClick = { onSelect(entry) },
                        shape = MaterialTheme.shapes.medium,
                        color = if (selected) scheme.primaryContainer else Color.Transparent,
                        border = BorderStroke(
                            1.dp,
                            if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.8f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            // Dual-tone theme swatch (canvas + hero accent)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                androidx.compose.foundation.layout.Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .background(entry.swatchBg, androidx.compose.foundation.shape.CircleShape)
                                        .border(1.dp, scheme.outlineVariant, androidx.compose.foundation.shape.CircleShape),
                                )
                                androidx.compose.foundation.layout.Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .background(entry.swatchAccent, androidx.compose.foundation.shape.CircleShape),
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    entry.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                                )
                                Text(
                                    entry.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selected) scheme.onPrimaryContainer.copy(alpha = 0.8f) else scheme.onSurfaceVariant,
                                )
                            }
                            if (selected) {
                                Text(
                                    "Active",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private val ThemeMode.label: String
    get() = when (this) {
        ThemeMode.System -> "System"
        ThemeMode.ItalyBlue -> "RS Light"
        ThemeMode.MambaLime -> "RS Dark"
        ThemeMode.Light -> "MB Light"
        ThemeMode.Dark -> "MB Dark"
    }

private val ThemeMode.subtitle: String
    get() = when (this) {
        ThemeMode.System -> "Follows device light / dark (RS)"
        ThemeMode.ItalyBlue -> "Light · Race Blue & Moon White"
        ThemeMode.MambaLime -> "Dark · Mamba Green & Black Magic"
        ThemeMode.Light -> "Light · Electric Green & Moon White"
        ThemeMode.Dark -> "Dark · Electric Green & Emerald Green"
    }

private val ThemeMode.swatchBg: Color
    get() = when (this) {
        ThemeMode.System -> Color(0xFF6CC4F0)
        ThemeMode.Light -> Color(0xFFF6F9F7)
        ThemeMode.Dark -> Color(0xFF0E1A16)
        ThemeMode.MambaLime -> Color(0xFF121417)
        ThemeMode.ItalyBlue -> Color(0xFFF5F7F9)
    }

private val ThemeMode.swatchAccent: Color
    get() = when (this) {
        ThemeMode.System -> Color(0xFFA3E635)
        ThemeMode.Light -> Color(0xFF78FAAE)
        ThemeMode.Dark -> Color(0xFF78FAAE)
        ThemeMode.MambaLime -> Color(0xFFA3E635)
        ThemeMode.ItalyBlue -> Color(0xFF6CC4F0)
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnitsCard(
    unit: DistanceUnit,
    onSelect: (DistanceUnit) -> Unit,
    currency: AppCurrency,
    onSelectCurrency: (AppCurrency) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    var currencyExpanded by androidx.compose.runtime.remember { mutableStateOf(false) }
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    AppIcons.Straighten,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = scheme.primary,
                )
                Spacer(Modifier.width(10.dp))
                Text("Units & currency", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.height(12.dp))
            Hairline()
            Spacer(Modifier.height(14.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                DistanceUnit.entries.forEachIndexed { index, entry ->
                    SegmentedButton(
                        selected = unit == entry,
                        onClick = { onSelect(entry) },
                        shape = SegmentedButtonDefaults.itemShape(index, DistanceUnit.entries.size),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = scheme.primaryContainer,
                            activeContentColor = scheme.onPrimaryContainer,
                            activeBorderColor = Color.Transparent,
                            inactiveContainerColor = Color.Transparent,
                            inactiveContentColor = scheme.onSurface,
                            inactiveBorderColor = scheme.outlineVariant,
                        ),
                        label = { Text(entry.label) },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            CardNote(
                if (unit == DistanceUnit.Metric) {
                    "Distances and speeds in km and km/h."
                } else {
                    "Distances and speeds in miles and mph (UK)."
                },
            )
            Spacer(Modifier.height(14.dp))
            Hairline()
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Home currency", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Travel charges convert via ECB rates",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                androidx.compose.foundation.layout.Box {
                    OutlinedButton(
                        onClick = { currencyExpanded = true },
                        contentPadding = PaddingValues(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    ) {
                        Text("${currency.code} (${currency.symbol})")
                        Icon(AppIcons.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = currencyExpanded,
                        onDismissRequest = { currencyExpanded = false },
                    ) {
                        AppCurrency.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text("${option.code} · ${option.displayName} (${option.symbol})") },
                                onClick = {
                                    currencyExpanded = false
                                    onSelectCurrency(option)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

class SettingsViewModel(
    private val repository: VehicleRepository,
) : ViewModel() {

    var apiBaseUrl by mutableStateOf(SettingsStore.DEFAULT_API_BASE_URL)
        private set

    var themeMode by mutableStateOf(ThemeMode.System)
        private set

    var distanceUnit by mutableStateOf(DistanceUnit.Metric)
        private set

    var homeCurrency by mutableStateOf(AppCurrency.EUR)
        private set

    var snackbar by mutableStateOf<String?>(null)
        private set

    fun consumeSnackbar() {
        snackbar = null
    }

    init {
        viewModelScope.launch {
            repository.apiBaseUrl.collectLatest { apiBaseUrl = it }
        }
        viewModelScope.launch {
            repository.themeMode.collectLatest { themeMode = it }
        }
        viewModelScope.launch {
            repository.distanceUnit.collectLatest { distanceUnit = it }
        }
        viewModelScope.launch {
            repository.homeCurrency.collectLatest { homeCurrency = it }
        }
    }

    fun applyApiBaseUrl(url: String) {
        viewModelScope.launch {
            repository.setApiBaseUrl(url)
            val isReal = url.isBlank() || url.trimEnd('/') == SettingsStore.DEFAULT_API_BASE_URL.trimEnd('/')
            snackbar = if (isReal) {
                "Switched to real MySkoda API — refreshing…"
            } else {
                "Switched to mock API — refreshing…"
            }
            repository.refreshAll()
        }
    }

    fun applyThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun applyDistanceUnit(unit: DistanceUnit) {
        viewModelScope.launch { repository.setDistanceUnit(unit) }
    }

    fun applyHomeCurrency(currency: AppCurrency) {
        viewModelScope.launch { repository.setHomeCurrency(currency) }
    }
}

class SettingsViewModelFactory(
    private val repository: VehicleRepository,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        SettingsViewModel(repository) as T
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SmartAlertsCard(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var settings by remember { mutableStateOf(SmartAlertManager.loadSettings(context)) }
    var showBatteryOptDialog by remember { mutableStateOf(false) }
    var notificationsAllowed by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationsAllowed = granted || NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun update(next: SmartAlertSettings, enabling: Boolean) {
        if (enabling && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        notificationsAllowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        settings = next
        SmartAlertManager.saveSettings(context, next)
        if (enabling) {
            val pm = context.getSystemService(android.os.PowerManager::class.java)
            if (pm != null && !pm.isIgnoringBatteryOptimizations(context.packageName)) {
                showBatteryOptDialog = true
            }
        }
    }

    if (showBatteryOptDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showBatteryOptDialog = false },
            containerColor = scheme.surface,
            titleContentColor = scheme.onSurface,
            textContentColor = scheme.onSurfaceVariant,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Allow unrestricted background sync?") },
            text = {
                Text(
                    "Android and Samsung battery optimization can delay smart alerts, off-peak charging, and cloud sync while your phone is asleep. Setting Alara to Unrestricted in Battery settings keeps alerts timely.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBatteryOptDialog = false
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    android.net.Uri.parse("package:${context.packageName}"),
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    },
                ) {
                    Text("Open battery settings")
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showBatteryOptDialog = false }) {
                    Text("Not now")
                }
            },
        )
    }

    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    AppIcons.Notifications,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = scheme.primary,
                )
                Spacer(Modifier.width(10.dp))
                Text("Smart alerts", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.height(12.dp))
            Hairline()
            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 16.dp)) {
                    Text("Unlocked car reminder", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Notify if left unlocked after parking",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = settings.unlockedEnabled,
                    onCheckedChange = { checked ->
                        update(settings.copy(unlockedEnabled = checked), enabling = checked)
                    },
                )
            }

            if (settings.unlockedEnabled) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Notify after",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                val delays = listOf(5, 10, 15, 30, 60)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    delays.forEachIndexed { index, mins ->
                        SegmentedButton(
                            selected = settings.unlockedDelayMinutes == mins,
                            onClick = {
                                update(settings.copy(unlockedDelayMinutes = mins), enabling = false)
                            },
                            shape = SegmentedButtonDefaults.itemShape(index, delays.size),
                        ) {
                            Text(if (mins == 60) "1h" else "${mins}m")
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Hairline()
            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 16.dp)) {
                    Text("Battery & charging alerts", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Notify when charging finishes or energy drops below ${settings.lowEnergyThresholdPercent}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = settings.energyEnabled,
                    onCheckedChange = { checked ->
                        update(settings.copy(energyEnabled = checked), enabling = checked)
                    },
                )
            }

            if (settings.energyEnabled) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Low battery / fuel threshold",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                val thresholds = listOf(10, 15, 20, 25, 30)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    thresholds.forEachIndexed { index, pct ->
                        SegmentedButton(
                            selected = settings.lowEnergyThresholdPercent == pct,
                            onClick = {
                                update(settings.copy(lowEnergyThresholdPercent = pct), enabling = false)
                            },
                            shape = SegmentedButtonDefaults.itemShape(index, thresholds.size),
                        ) {
                            Text("$pct%")
                        }
                    }
                }
            }

            if ((settings.unlockedEnabled || settings.energyEnabled) && !notificationsAllowed) {
                Spacer(Modifier.height(12.dp))
                androidx.compose.material3.Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = scheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            "Notifications are blocked for Alara — smart alerts won't appear until you allow them in Android settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onErrorContainer,
                        )
                        androidx.compose.material3.TextButton(
                            onClick = {
                                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                }
                                runCatching { context.startActivity(intent) }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        ) {
                            Text("Open notification settings")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CloudSyncCard(
    onSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val manager = remember(context) {
        (context.applicationContext as AlaraApplication).container.cloudSyncManager
    }
    val status by manager.status.collectAsState()
    val linkedSources by manager.linkedSources.collectAsState()
    val outgoingShares by manager.outgoingShares.collectAsState()
    var showExportPassDialog by remember { mutableStateOf(false) }
    var showImportPassDialog by remember { mutableStateOf(false) }
    var showFilePassDialog by remember { mutableStateOf(false) }
    var showUnlockFileDialog by remember { mutableStateOf(false) }
    var showWebDavDialog by remember { mutableStateOf(false) }
    var showSharedDriveDialog by remember { mutableStateOf(false) }
    var showAddLinkedSheet by remember { mutableStateOf(false) }
    var showCreateShareSheet by remember { mutableStateOf(false) }
    var unlockLinkedId by remember { mutableStateOf<String?>(null) }
    var importKeysLinkedId by remember { mutableStateOf<String?>(null) }

    val createLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            val name = manager.connectUri(uri)
            scope.launch {
                val res = manager.syncNow()
                onSnackbar(if (res.success) "Connected $name · ${res.message}" else res.message)
            }
        }
    }

    val openLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val name = manager.connectUri(uri)
            scope.launch {
                val res = manager.syncNow()
                onSnackbar(if (res.success) "Connected $name · ${res.message}" else res.message)
                if (res.needsFilePassphrase) {
                    showUnlockFileDialog = true
                } else if (res.needsPassphraseToImportKeys) {
                    showImportPassDialog = true
                }
            }
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    AppIcons.CloudSync,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = scheme.primary,
                )
                Spacer(Modifier.width(10.dp))
                Text("Cloud sync", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Sync history, charging costs, calibration & latest car state via Google Drive, OneDrive, or any cloud folder. Checks cloud first (< 2 min) to save API quota.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))

            if (!status.isConnected) {
                if (manager.isGoogleDriveConfigured) {
                    androidx.compose.material3.Button(
                        onClick = {
                            val res = manager.startGoogleDriveSignIn(context)
                            if (res.isFailure) {
                                onSnackbar(res.exceptionOrNull()?.message ?: "Could not open Google sign-in")
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Connect Google Drive", maxLines = 1, softWrap = false)
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (manager.isOneDriveConfigured) {
                    androidx.compose.material3.Button(
                        onClick = {
                            val res = manager.startOneDriveSignIn(context)
                            if (res.isFailure) {
                                onSnackbar(res.exceptionOrNull()?.message ?: "Could not open OneDrive sign-in")
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Connect OneDrive", maxLines = 1, softWrap = false)
                    }
                    Spacer(Modifier.height(8.dp))
                }
                androidx.compose.material3.OutlinedButton(
                    onClick = { showWebDavDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Connect WebDAV (NAS)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    androidx.compose.material3.OutlinedButton(
                        onClick = { createLauncher.launch("alara-sync.json") },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Create file", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    androidx.compose.material3.OutlinedButton(
                        onClick = { openLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Open file", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        status.displayName ?: "alara-sync.json",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = scheme.surfaceContainerHigh,
                    ) {
                        Text(
                            status.providerType?.label ?: "Local file",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    if (status.isFileEncrypted) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = scheme.primaryContainer,
                        ) {
                            Text(
                                "Encrypted",
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                status.locationDetail?.let { loc ->
                    Spacer(Modifier.height(2.dp))
                    Text(
                        loc,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                if (status.isLocalOnly) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = scheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, scheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            "Saved to local phone storage — changes won't sync to Google Drive automatically. Native Google Drive & OneDrive sync is coming next.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
                if (!status.lastError.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = scheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            status.lastError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                } else {
                    status.lastMessage?.let { msg ->
                        Spacer(Modifier.height(4.dp))
                        Text(
                            msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
                val pullLabel = status.lastPullEpochMs?.let { com.alara.core.common.formatEpochMs(it, "d MMM HH:mm") }
                val pushLabel = status.lastPushEpochMs?.let { com.alara.core.common.formatEpochMs(it, "d MMM HH:mm") }
                if (pullLabel != null || pushLabel != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        buildString {
                            if (pullLabel != null) append("Last pull: $pullLabel")
                            if (pullLabel != null && pushLabel != null) append("  ·  ")
                            if (pushLabel != null) append("Last push: $pushLabel")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Auto-sync", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Check cloud before API calls and push updates automatically",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    androidx.compose.material3.Switch(
                        checked = status.autoSync,
                        onCheckedChange = { manager.setAutoSync(it) },
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    androidx.compose.material3.Button(
                        onClick = {
                            scope.launch {
                                val res = manager.syncNow()
                                onSnackbar(res.message)
                                if (res.needsFilePassphrase) showUnlockFileDialog = true
                                else if (res.needsPassphraseToImportKeys) showImportPassDialog = true
                            }
                        },
                        enabled = !status.isSyncing,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (status.isSyncing) "Syncing…" else "Sync now")
                    }
                    androidx.compose.material3.OutlinedButton(
                        onClick = {
                            manager.disconnect()
                            onSnackbar("Cloud sync disconnected")
                        },
                        enabled = !status.isSyncing,
                    ) {
                        Text("Disconnect")
                    }
                }
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    androidx.compose.material3.TextButton(
                        onClick = { showFilePassDialog = true },
                        enabled = !status.isSyncing,
                    ) {
                        Text(if (status.isFileEncrypted) "File password ✓" else "Password-protect file")
                    }
                    androidx.compose.material3.TextButton(
                        onClick = { showExportPassDialog = true },
                        enabled = !status.isSyncing,
                    ) {
                        Text("Backup keys")
                    }
                    if (status.hasEncryptedKeysInFile) {
                        androidx.compose.material3.TextButton(
                            onClick = { showImportPassDialog = true },
                            enabled = !status.isSyncing,
                        ) {
                            Text("Import keys")
                        }
                    }
                }
                if (status.providerType == com.alara.app.sync.SyncProviderType.GOOGLE_DRIVE) {
                    androidx.compose.material3.TextButton(
                        onClick = { showSharedDriveDialog = true },
                        enabled = !status.isSyncing,
                    ) {
                        Text("Use shared Drive link")
                    }
                }
            }

            // Owner-created selective car shares (Alara/alara-share-<name>.json)
            if (status.isConnected && status.providerType != com.alara.app.sync.SyncProviderType.LOCAL_SAF) {
                Spacer(Modifier.height(14.dp))
                Hairline()
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Share selected cars",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "Publish specific cars as View-only or Full-control files in your cloud",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    androidx.compose.material3.TextButton(onClick = { showCreateShareSheet = true }) {
                        Text("+ Share")
                    }
                }
                if (outgoingShares.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        outgoingShares.forEach { share ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = scheme.surfaceContainerHigh.copy(alpha = 0.7f),
                                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            share.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (share.readOnly) scheme.secondaryContainer else scheme.primaryContainer,
                                        ) {
                                            Text(
                                                if (share.readOnly) "View only" else "Full control",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (share.readOnly) scheme.onSecondaryContainer else scheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        "Alara/${share.fileName} · ${share.vins.size} car(s)" +
                                            (share.lastSyncEpochMs?.let {
                                                " · ${com.alara.core.common.formatEpochMs(it, "d MMM HH:mm")}"
                                            } ?: ""),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                    if (!share.lastError.isNullOrBlank()) {
                                        Text(
                                            share.lastError,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = scheme.error,
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                    ) {
                                        share.shareUrl?.takeIf { it.isNotBlank() }?.let { url ->
                                            androidx.compose.material3.TextButton(
                                                onClick = {
                                                    runCatching {
                                                        context.startActivity(
                                                            Intent(Intent.ACTION_VIEW, Uri.parse(url)),
                                                        )
                                                    }.onFailure { onSnackbar("Could not open share link") }
                                                },
                                            ) {
                                                Text("Open link")
                                            }
                                            androidx.compose.material3.TextButton(
                                                onClick = {
                                                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                                                    clipboard?.setPrimaryClip(
                                                        ClipData.newPlainText(share.label, url),
                                                    )
                                                    onSnackbar("Share link copied to clipboard")
                                                },
                                            ) {
                                                Text("Copy link")
                                            }
                                        }
                                        androidx.compose.material3.TextButton(
                                            onClick = {
                                                scope.launch {
                                                    val res = manager.syncOutgoingShare(share.id)
                                                    onSnackbar(res.message)
                                                }
                                            },
                                        ) {
                                            Text("Update")
                                        }
                                        androidx.compose.material3.TextButton(
                                            onClick = {
                                                manager.removeOutgoingShare(share.id)
                                                onSnackbar("Stopped updating ${share.fileName}")
                                            },
                                        ) {
                                            Text("Remove", color = scheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Linked / Shared car files from other owners (multi-cloud, owner-enforced read-only)
            Spacer(Modifier.height(14.dp))
            Hairline()
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Shared cars from others",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "Link extra files across Google Drive, OneDrive, or WebDAV",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                androidx.compose.material3.TextButton(onClick = { showAddLinkedSheet = true }) {
                    Text("+ Add")
                }
            }
            if (linkedSources.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    linkedSources.forEach { src ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = scheme.surfaceContainerHigh.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        src.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = scheme.surface,
                                    ) {
                                        Text(
                                            src.providerType.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = scheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                    if (src.isReadOnly) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = scheme.secondaryContainer,
                                        ) {
                                            Text(
                                                "View only",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = scheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                                val metaLine = buildString {
                                    if (src.syncedVins.isNotEmpty()) append("${src.syncedVins.size} car(s)")
                                    src.lastSyncEpochMs?.let {
                                        if (isNotEmpty()) append(" · ")
                                        append(com.alara.core.common.formatEpochMs(it, "d MMM HH:mm"))
                                    }
                                }
                                if (metaLine.isNotEmpty()) {
                                    Text(
                                        metaLine,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                                if (!src.lastError.isNullOrBlank()) {
                                    Text(
                                        src.lastError,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.error,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    androidx.compose.material3.TextButton(
                                        onClick = {
                                            scope.launch {
                                                val res = manager.syncLinkedSource(src.id)
                                                onSnackbar(res.message)
                                                if (res.needsFilePassphrase) unlockLinkedId = src.id
                                                else if (res.needsPassphraseToImportKeys) importKeysLinkedId = src.id
                                            }
                                        },
                                    ) {
                                        Text("Sync")
                                    }
                                    androidx.compose.material3.TextButton(
                                        onClick = {
                                            manager.removeLinkedSource(src.id)
                                            onSnackbar("Removed ${src.label}")
                                        },
                                    ) {
                                        Text("Remove", color = scheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateShareSheet) {
        CreateOutgoingShareSheet(
            manager = manager,
            onDismiss = { showCreateShareSheet = false },
            onCreated = { msg ->
                showCreateShareSheet = false
                onSnackbar(msg)
            },
        )
    }

    if (showAddLinkedSheet) {
        AddLinkedSourceSheet(
            manager = manager,
            onDismiss = { showAddLinkedSheet = false },
            onAdded = { res, sourceId ->
                showAddLinkedSheet = false
                onSnackbar(res.message)
                if (res.needsFilePassphrase && sourceId != null) unlockLinkedId = sourceId
                else if (res.needsPassphraseToImportKeys && sourceId != null) importKeysLinkedId = sourceId
            },
            onSignInGoogle = {
                val res = manager.startGoogleDriveSignIn(context)
                if (res.isFailure) onSnackbar(res.exceptionOrNull()?.message ?: "Could not open Google sign-in")
            },
            onSignInOneDrive = {
                val res = manager.startOneDriveSignIn(context)
                if (res.isFailure) onSnackbar(res.exceptionOrNull()?.message ?: "Could not open OneDrive sign-in")
            },
        )
    }

    unlockLinkedId?.let { linkedId ->
        PassphraseDialog(
            title = "Unlock shared file",
            description = "This shared car file is password-protected by its owner. Enter the file password to decrypt.",
            confirmLabel = "Unlock & sync",
            onDismiss = { unlockLinkedId = null },
            onConfirm = { pass ->
                unlockLinkedId = null
                scope.launch {
                    val res = manager.syncLinkedSource(linkedId, unlockFilePassphrase = pass)
                    onSnackbar(res.message)
                    if (res.needsFilePassphrase) unlockLinkedId = linkedId
                    else if (res.needsPassphraseToImportKeys) importKeysLinkedId = linkedId
                }
            },
        )
    }

    importKeysLinkedId?.let { linkedId ->
        PassphraseDialog(
            title = "Import shared car keys",
            description = "The owner included encrypted API keys in this share. Enter the passphrase for full control, or cancel to keep View-only mode.",
            confirmLabel = "Import keys",
            onDismiss = { importKeysLinkedId = null },
            onConfirm = { pass ->
                importKeysLinkedId = null
                scope.launch {
                    val res = manager.syncLinkedSource(linkedId, importKeysPassphrase = pass)
                    onSnackbar(res.message)
                }
            },
        )
    }

    if (showSharedDriveDialog) {
        SharedDriveLinkSheet(
            onDismiss = { showSharedDriveDialog = false },
            onConnect = { link ->
                showSharedDriveDialog = false
                scope.launch {
                    val res = manager.connectSharedGoogleDriveFile(link)
                    onSnackbar(res.message)
                    if (res.needsFilePassphrase) showUnlockFileDialog = true
                    else if (res.needsPassphraseToImportKeys) showImportPassDialog = true
                }
            },
        )
    }

    if (showWebDavDialog) {
        WebDavConfigSheet(
            onDismiss = { showWebDavDialog = false },
            onConnect = { url, user, pass ->
                showWebDavDialog = false
                scope.launch {
                    val res = manager.connectWebDav(url, user, pass)
                    onSnackbar(res.message)
                    if (res.needsFilePassphrase) showUnlockFileDialog = true
                    else if (res.needsPassphraseToImportKeys) showImportPassDialog = true
                }
            },
        )
    }

    if (showFilePassDialog) {
        PassphraseDialog(
            title = if (status.isFileEncrypted) "Change file password" else "Password-protect sync file",
            description = "Encrypts the entire alara-sync.json file with AES-256-GCM before uploading. Anyone sharing this file will need the same password in Alara.",
            confirmLabel = "Save & sync",
            requireConfirmation = true,
            secondaryLabel = if (status.isFileEncrypted) "Remove password" else null,
            onSecondary = if (status.isFileEncrypted) {
                {
                    showFilePassDialog = false
                    manager.setFilePassphrase(null)
                    scope.launch {
                        val res = manager.syncNow()
                        onSnackbar(res.message)
                    }
                }
            } else null,
            onDismiss = { showFilePassDialog = false },
            onConfirm = { pass ->
                showFilePassDialog = false
                manager.setFilePassphrase(pass)
                scope.launch {
                    val res = manager.syncNow()
                    onSnackbar(res.message)
                }
            },
        )
    }

    if (showUnlockFileDialog) {
        PassphraseDialog(
            title = "Unlock sync file",
            description = "This alara-sync.json file is password-protected. Enter the password to decrypt and sync.",
            confirmLabel = "Unlock & sync",
            onDismiss = { showUnlockFileDialog = false },
            onConfirm = { pass ->
                showUnlockFileDialog = false
                scope.launch {
                    val res = manager.syncNow(unlockFilePassphrase = pass)
                    onSnackbar(res.message)
                    if (res.needsFilePassphrase) showUnlockFileDialog = true
                    else if (res.needsPassphraseToImportKeys) showImportPassDialog = true
                }
            },
        )
    }

    if (showExportPassDialog) {
        PassphraseDialog(
            title = "Encrypt API keys in sync file",
            description = "Choose a passphrase to encrypt your Škoda API keys with AES-256-GCM before saving them to the cloud file. Keys are never stored in plaintext.",
            confirmLabel = "Encrypt & sync",
            requireConfirmation = true,
            onDismiss = { showExportPassDialog = false },
            onConfirm = { pass ->
                showExportPassDialog = false
                scope.launch {
                    val res = manager.syncNow(exportPassphrase = pass)
                    onSnackbar(res.message)
                }
            },
        )
    }

    if (showImportPassDialog) {
        PassphraseDialog(
            title = "Import encrypted API keys",
            description = "This sync file contains encrypted Škoda API keys. Enter the passphrase to import them, or cancel to stay in read-only cloud viewer mode.",
            confirmLabel = "Decrypt & import",
            onDismiss = { showImportPassDialog = false },
            onConfirm = { pass ->
                showImportPassDialog = false
                scope.launch {
                    val res = manager.syncNow(importPassphrase = pass)
                    onSnackbar(res.message)
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CreateOutgoingShareSheet(
    manager: com.alara.app.sync.CloudSyncManager,
    onDismiss: () -> Unit,
    onCreated: (String) -> Unit,
    initialSelectedVins: Set<String> = emptySet(),
    initialLabel: String = "",
) {
    val scheme = MaterialTheme.colorScheme
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var cars by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var selectedVins by remember { mutableStateOf(initialSelectedVins) }
    var label by remember { mutableStateOf(initialLabel) }
    var readOnly by remember { mutableStateOf(true) }
    var keyPassphrase by remember { mutableStateOf("") }
    var keyPassphraseConfirm by remember { mutableStateOf("") }
    var filePassphrase by remember { mutableStateOf("") }
    var filePassphraseConfirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val keyPassMismatch = keyPassphraseConfirm.isNotEmpty() && keyPassphraseConfirm != keyPassphrase
    val filePassMismatch = filePassphraseConfirm.isNotEmpty() && filePassphraseConfirm != filePassphrase

    LaunchedEffect(Unit) {
        cars = manager.availableCarsForSharing()
        val allowed = cars.map { it.first }.toSet()
        selectedVins = selectedVins.intersect(allowed)
        if (selectedVins.isEmpty() && cars.size == 1) {
            selectedVins = setOf(cars.first().first)
            if (label.isBlank()) label = cars.first().second
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surface,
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
                "Share selected cars",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Hairline()
            Text(
                "Creates a dedicated file inside Alara/ on your connected cloud and keeps it updated automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Text(
                "OneDrive: open the file in OneDrive → Share → invite the recipient by email (it appears automatically under their Settings → Shared cars from others → + Add).",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Text(
                "Google Drive: open the file in Google Drive → Share → copy the link and send it to the recipient to paste in + Add.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )

            Text("Select cars to include", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            cars.forEach { (vin, name) ->
                val checked = vin in selectedVins
                Surface(
                    onClick = {
                        selectedVins = if (checked) selectedVins - vin else selectedVins + vin
                        if (label.isBlank() && !checked) label = name
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = if (checked) scheme.primaryContainer else scheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, if (checked) scheme.primary else scheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (checked) "✓  $name" else name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = if (checked) scheme.onPrimaryContainer else scheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            com.alara.core.ui.components.AppOutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("Share name (e.g. Octavia for Mom)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Recipient permissions (owner-enforced)", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    onClick = { readOnly = true },
                    shape = RoundedCornerShape(10.dp),
                    color = if (readOnly) scheme.primaryContainer else scheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        "View only",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (readOnly) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(vertical = 10.dp),
                    )
                }
                Surface(
                    onClick = { readOnly = false },
                    shape = RoundedCornerShape(10.dp),
                    color = if (!readOnly) scheme.primaryContainer else scheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        "Full control",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (!readOnly) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(vertical = 10.dp),
                    )
                }
            }
            Text(
                if (readOnly) {
                    "No API keys are included — recipient can view status, location, trips & metrics only."
                } else {
                    "Selected car API keys will be AES-256-GCM encrypted with the passphrase below."
                },
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )

            if (!readOnly) {
                PasswordField(
                    value = keyPassphrase,
                    onValueChange = { keyPassphrase = it },
                    label = "API keys passphrase (min 4 chars)",
                    modifier = Modifier.fillMaxWidth(),
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PasswordField(
                        value = keyPassphraseConfirm,
                        onValueChange = { keyPassphraseConfirm = it },
                        label = "Confirm API keys passphrase",
                        isError = keyPassMismatch,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (keyPassMismatch) {
                        Text(
                            "Passphrases don't match",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.error,
                        )
                    }
                }
            }

            PasswordField(
                value = filePassphrase,
                onValueChange = { filePassphrase = it },
                label = "Optional file password (encrypt whole file)",
                modifier = Modifier.fillMaxWidth(),
            )
            if (filePassphrase.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PasswordField(
                        value = filePassphraseConfirm,
                        onValueChange = { filePassphraseConfirm = it },
                        label = "Confirm file password",
                        isError = filePassMismatch,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (filePassMismatch) {
                        Text(
                            "Passwords don't match",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.error,
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        busy = true
                        scope.launch {
                            val res = manager.createOutgoingShare(
                                label = label,
                                vins = selectedVins.toList(),
                                readOnly = readOnly,
                                keyPassphrase = keyPassphrase,
                                filePassphrase = filePassphrase,
                            )
                            busy = false
                            onCreated(res.message)
                        }
                    },
                    enabled = !busy && selectedVins.isNotEmpty() &&
                        (readOnly || (keyPassphrase.length >= 4 && keyPassphrase == keyPassphraseConfirm)) &&
                        (filePassphrase.isEmpty() || filePassphrase == filePassphraseConfirm),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (busy) "Publishing…" else "Create & publish")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddLinkedSourceSheet(
    manager: com.alara.app.sync.CloudSyncManager,
    onDismiss: () -> Unit,
    onAdded: (com.alara.app.sync.CloudSyncManager.SyncResult, String?) -> Unit,
    onSignInGoogle: () -> Unit,
    onSignInOneDrive: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var provider by remember { mutableStateOf(com.alara.app.sync.SyncProviderType.ONEDRIVE) }
    var label by remember { mutableStateOf("") }
    var remoteRef by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var oneDriveShared by remember { mutableStateOf<List<com.alara.app.sync.OneDriveSyncBackend.SharedDriveItem>>(emptyList()) }
    var loadingShared by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(provider, manager.isOneDriveSignedIn) {
        if (provider == com.alara.app.sync.SyncProviderType.ONEDRIVE && manager.isOneDriveSignedIn) {
            loadingShared = true
            oneDriveShared = manager.listOneDriveSharedFiles().getOrDefault(emptyList())
            loadingShared = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surface,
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
                "Add shared car file",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Hairline()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    com.alara.app.sync.SyncProviderType.ONEDRIVE,
                    com.alara.app.sync.SyncProviderType.GOOGLE_DRIVE,
                    com.alara.app.sync.SyncProviderType.WEBDAV,
                ).forEach { p ->
                    val selected = provider == p
                    Surface(
                        onClick = {
                            provider = p
                            remoteRef = ""
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) scheme.primaryContainer else scheme.surfaceContainerHigh,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            p.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(vertical = 10.dp),
                        )
                    }
                }
            }

            com.alara.core.ui.components.AppOutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("Source name (e.g. Dad's garage)") },
                supportingText = { Text("Only labels this shared source — each car keeps its own name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            when (provider) {
                com.alara.app.sync.SyncProviderType.ONEDRIVE -> {
                    if (!manager.isOneDriveSignedIn) {
                        Text(
                            "Sign in to OneDrive first to access files shared with your account.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                        Button(onClick = onSignInOneDrive, modifier = Modifier.fillMaxWidth()) {
                            Text("Sign in to OneDrive")
                        }
                    } else {
                        if (loadingShared) {
                            Text("Checking OneDrive shared files…", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        } else if (oneDriveShared.isNotEmpty()) {
                            Text("Shared with you on OneDrive:", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                            oneDriveShared.forEach { item ->
                                val picked = remoteRef == item.remoteRef
                                Surface(
                                    onClick = {
                                        remoteRef = item.remoteRef
                                        if (label.isBlank()) label = item.name.removeSuffix(".json")
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (picked) scheme.primaryContainer else scheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, if (picked) scheme.primary else scheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                        Text(item.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        item.ownerName?.let {
                                            Text("Shared by $it", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                        com.alara.core.ui.components.AppOutlinedTextField(
                            value = remoteRef,
                            onValueChange = { remoteRef = it },
                            label = { Text("Or OneDrive path (e.g. Alara/alara-sync.json)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                com.alara.app.sync.SyncProviderType.GOOGLE_DRIVE -> {
                    if (!manager.isGoogleDriveSignedIn) {
                        Text(
                            "Sign in to Google Drive first to read a shared file link.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                        Button(onClick = onSignInGoogle, modifier = Modifier.fillMaxWidth()) {
                            Text("Sign in to Google Drive")
                        }
                    } else {
                        com.alara.core.ui.components.AppOutlinedTextField(
                            value = remoteRef,
                            onValueChange = { remoteRef = it },
                            label = { Text("Google Drive share link or file ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                com.alara.app.sync.SyncProviderType.WEBDAV -> {
                    com.alara.core.ui.components.AppOutlinedTextField(
                        value = remoteRef,
                        onValueChange = { remoteRef = it },
                        label = { Text("WebDAV file or folder URL (https://…)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    com.alara.core.ui.components.AppOutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Username (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    PasswordField(
                        value = password,
                        onValueChange = { password = it },
                        label = "Password (optional)",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                com.alara.app.sync.SyncProviderType.LOCAL_SAF -> Unit
            }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        busy = true
                        scope.launch {
                            val res = manager.addLinkedSource(
                                label = label,
                                providerType = provider,
                                rawRef = remoteRef,
                                username = username,
                                password = password,
                            )
                            val addedId = manager.linkedSources.value.lastOrNull()?.id
                            busy = false
                            onAdded(res, addedId)
                        }
                    },
                    enabled = !busy && remoteRef.trim().isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (busy) "Connecting…" else "Add & sync")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SharedDriveLinkSheet(
    onDismiss: () -> Unit,
    onConnect: (String) -> Unit,
) {
    var link by remember { mutableStateOf("") }
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surface,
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
                "Use shared Google Drive file",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Hairline()
            Text(
                "Paste the Google Drive share link (or file ID) of a family member's alara-sync.json file shared with your Google account.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            com.alara.core.ui.components.AppOutlinedTextField(
                value = link,
                onValueChange = { link = it },
                label = { Text("Google Drive link or file ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Button(
                    onClick = { onConnect(link) },
                    enabled = link.trim().length >= 15,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Connect & sync")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WebDavConfigSheet(
    onDismiss: () -> Unit,
    onConnect: (url: String, username: String, password: String) -> Unit,
) {
    var url by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surface,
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    AppIcons.CloudSync,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    "Connect WebDAV",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
            }
            Hairline()
            Text(
                "Enter your Nextcloud, OwnCloud, or NAS WebDAV folder or file URL. If you enter a folder URL, Alara will sync alara-sync.json inside it.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            com.alara.core.ui.components.AppOutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("WebDAV URL (https://…)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            com.alara.core.ui.components.AppOutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            com.alara.core.ui.components.AppOutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password / App password") },
                singleLine = true,
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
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
                    onClick = { onConnect(url, username, password) },
                    enabled = url.trim().startsWith("http://") || url.trim().startsWith("https://"),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Connect & sync")
                }
            }
        }
    }
}

/** AppOutlinedTextField with a show/hide eye toggle for passphrase & password inputs. */
@Composable
private fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
) {
    var visible by remember { mutableStateOf(false) }
    com.alara.core.ui.components.AppOutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = isError,
        visualTransformation = if (visible) {
            androidx.compose.ui.text.input.VisualTransformation.None
        } else {
            androidx.compose.ui.text.input.PasswordVisualTransformation()
        },
        trailingIcon = {
            androidx.compose.material3.IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) AppIcons.VisibilityOff else AppIcons.Visibility,
                    contentDescription = if (visible) "Hide password" else "Show password",
                )
            }
        },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PassphraseDialog(
    title: String,
    description: String,
    confirmLabel: String,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    requireConfirmation: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var pass by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val passMismatch = requireConfirmation && confirmPass.isNotEmpty() && confirmPass != pass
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    AppIcons.Key,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
            }
            Hairline()

            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            PasswordField(
                value = pass,
                onValueChange = { pass = it },
                label = "Passphrase",
                modifier = Modifier.fillMaxWidth(),
            )
            if (requireConfirmation) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PasswordField(
                        value = confirmPass,
                        onValueChange = { confirmPass = it },
                        label = "Confirm passphrase",
                        isError = passMismatch,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (passMismatch) {
                        Text(
                            "Passphrases don't match",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.error,
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            if (secondaryLabel != null && onSecondary != null) {
                androidx.compose.material3.TextButton(
                    onClick = onSecondary,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(secondaryLabel, color = scheme.error)
                }
            }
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
                    onClick = { onConfirm(pass) },
                    enabled = if (requireConfirmation) {
                        pass.length >= 4 && pass == confirmPass
                    } else {
                        pass.length >= 4
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(confirmLabel)
                }
            }
        }
    }
}
