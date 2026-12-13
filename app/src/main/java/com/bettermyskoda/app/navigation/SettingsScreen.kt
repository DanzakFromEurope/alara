package com.bettermyskoda.app.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.bettermyskoda.app.BuildConfig
import com.bettermyskoda.core.data.VehicleRepository
import com.bettermyskoda.core.model.ThemeMode
import com.bettermyskoda.core.storage.SettingsStore
import com.bettermyskoda.core.ui.components.CardNote
import com.bettermyskoda.core.ui.components.Hairline
import com.bettermyskoda.core.ui.components.MicroLabel
import com.bettermyskoda.core.ui.components.ScreenTitle
import com.bettermyskoda.core.ui.components.ScrollToTopButton
import com.bettermyskoda.feature.garage.DeveloperCard
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = viewModel(),
    isDebug: Boolean = false,
) {
    val listState = rememberLazyListState()
    Scaffold(
        topBar = { ScreenTitle("Settings", caption = "App & accounts") },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 6.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    val scheme = MaterialTheme.colorScheme
                    Card(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
                    ) {
                        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                            Text("OurSkoda", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(3.dp))
                            MicroLabel("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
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
                    AppearanceCard(
                        mode = viewModel.themeMode,
                        onSelect = viewModel::applyThemeMode,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                if (isDebug) {
                    item {
                        DeveloperCard(
                            apiBaseUrl = viewModel.apiBaseUrl,
                            onApply = viewModel::applyApiBaseUrl,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
            }
            ScrollToTopButton(
                listState = listState,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/** System / light / dark switch. Applied app-wide the moment it is tapped. */
@OptIn(ExperimentalMaterial3Api::class)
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
                    Icons.Default.DarkMode,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = scheme.primary,
                )
                Spacer(Modifier.width(10.dp))
                Text("Appearance", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.height(12.dp))
            Hairline()
            Spacer(Modifier.height(14.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { index, entry ->
                    SegmentedButton(
                        selected = mode == entry,
                        onClick = { onSelect(entry) },
                        shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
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
            Spacer(Modifier.height(12.dp))
            CardNote(
                if (mode == ThemeMode.System) {
                    "Following the device setting."
                } else {
                    "Always ${mode.label.lowercase()}, even when the device switches."
                },
            )
        }
    }
}

private val ThemeMode.label: String
    get() = when (this) {
        ThemeMode.System -> "System"
        ThemeMode.Light -> "Light"
        ThemeMode.Dark -> "Dark"
    }

class SettingsViewModel(
    private val repository: VehicleRepository,
) : ViewModel() {

    var apiBaseUrl by mutableStateOf(SettingsStore.DEFAULT_API_BASE_URL)
        private set

    var themeMode by mutableStateOf(ThemeMode.System)
        private set

    init {
        viewModelScope.launch {
            repository.apiBaseUrl.collectLatest { apiBaseUrl = it }
        }
        viewModelScope.launch {
            repository.themeMode.collectLatest { themeMode = it }
        }
    }

    fun applyApiBaseUrl(url: String) {
        viewModelScope.launch { repository.setApiBaseUrl(url) }
    }

    fun applyThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }
}

class SettingsViewModelFactory(
    private val repository: VehicleRepository,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        SettingsViewModel(repository) as T
}
