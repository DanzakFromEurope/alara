package com.alara.feature.garage

import com.alara.core.ui.theme.AppIcons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import com.alara.core.ui.components.AppOutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.ImageLoader
import com.alara.core.model.Account
import com.alara.core.model.ApiException
import com.alara.core.model.ProblemTypes
import com.alara.core.model.VehicleLoadResult
import com.alara.core.ui.components.AccountCard
import com.alara.core.ui.components.Hairline
import com.alara.core.ui.components.ScreenTitle
import com.alara.core.ui.components.ScrollToTopButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GarageScreen(
    viewModel: GarageViewModel = viewModel(),
    imageLoader: ImageLoader,
    onAddAccount: () -> Unit,
    onVehicleClick: (String) -> Unit,
    linkedSharedVins: Set<String> = emptySet(),
    onShareAccount: ((Account) -> Unit)? = null,
) {
    val state = viewModel.state
    val listState = rememberLazyListState()
    var renamingAccount by remember { mutableStateOf<Account?>(null) }

    val carCount = state.vehicles.size
    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            ScreenTitle(
                title = "Garage",
                caption = when (carCount) {
                    0 -> null
                    1 -> "1 car"
                    else -> "$carCount cars"
                },
                trailing = {
                    FilledTonalIconButton(onClick = onAddAccount) {
                        Icon(AppIcons.Add, contentDescription = "Add car")
                    }
                },
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing && state.vehicles.isNotEmpty(),
            onRefresh = viewModel::refresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                state.isEmpty -> EmptyGarage(onAddAccount)
                state.isLoading && state.vehicles.isEmpty() -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.imePadding(),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 110.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    state.accounts.forEach { account ->
                        val accountVehicles = state.vehicles
                            .filter { it.accountId == account.id }
                            .map { it.withCachedFallback() }
                        val isCloudViewOnly = account.id.startsWith("cloud_") || account.label.endsWith(" (Cloud)")
                        val isLinkedShared = account.vehicleVins.any { it in linkedSharedVins }
                        val canShare = !isCloudViewOnly && !isLinkedShared && account.vehicleVins.isNotEmpty() && onShareAccount != null
                        item(key = "account-${account.id}") {
                            AccountCard(
                                account = account,
                                vehicles = accountVehicles,
                                imageLoader = imageLoader,
                                onVehicleClick = onVehicleClick,
                                modifier = Modifier.padding(horizontal = 16.dp),
                                lastVehicleVin = viewModel.lastVehicleVin,
                                isSharedFullControl = !isCloudViewOnly && isLinkedShared,
                                onShare = if (canShare) {
                                    { onShareAccount?.invoke(account) }
                                } else null,
                                onEditLabel = { renamingAccount = account },
                            )
                        }
                    }
                }
            }
            ScrollToTopButton(
                listState = listState,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        renamingAccount?.let { account ->
            val isCloudViewOnly = account.id.startsWith("cloud_") || account.label.endsWith(" (Cloud)")
            val isLinkedShared = account.vehicleVins.any { it in linkedSharedVins }
            val canUpgradeKey = isCloudViewOnly && !isLinkedShared
            var text by remember(account.id) { mutableStateOf(account.label) }
            var apiKeyText by remember(account.id) { mutableStateOf("") }
            var confirmRemove by remember(account.id) { mutableStateOf(false) }
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { renamingAccount = null },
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
                            AppIcons.Edit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            "Edit car",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Hairline()

                    AppOutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text("Label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (canUpgradeKey) {
                        AppOutlinedTextField(
                            value = apiKeyText,
                            onValueChange = { apiKeyText = it },
                            label = { Text("Add API key (optional)") },
                            placeholder = { Text("Paste Škoda Connect API key for full control") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { renamingAccount = null },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                if (canUpgradeKey && apiKeyText.isNotBlank()) {
                                    viewModel.upgradeCloudAccount(account.id, apiKeyText, text)
                                } else {
                                    viewModel.renameAccount(account.id, text)
                                }
                                renamingAccount = null
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Save")
                        }
                    }

                    TextButton(
                        onClick = { confirmRemove = true },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text("Remove car")
                    }
                }
            }

            if (confirmRemove) {
                AlertDialog(
                    onDismissRequest = { confirmRemove = false },
                    shape = RoundedCornerShape(24.dp),
                    title = { Text("Remove car?") },
                    text = {
                        Text(
                            "Remove \"${account.label}\" from this device? Your synced trip history, " +
                                "service logbook, and costs remain safe in your cloud backup.",
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                confirmRemove = false
                                renamingAccount = null
                                viewModel.removeAccount(account.id)
                            },
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                        ) {
                            Text("Remove")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmRemove = false }) {
                            Text("Cancel")
                        }
                    },
                )
            }
        }
    }
}

/** Shows a rate-limited car as its cached data, or as a failure when nothing was cached. */
private fun VehicleLoadResult.withCachedFallback(): VehicleLoadResult = when (this) {
    is VehicleLoadResult.RateLimited -> when (val cached = info) {
        null -> VehicleLoadResult.Failure(
            vin,
            accountId,
            ApiException(
                429,
                ProblemTypes.RATE_LIMIT_EXCEEDED,
                "API quota exhausted — cached data shown",
            ),
        )
        else -> VehicleLoadResult.Success(vin, accountId, cached)
    }
    else -> this
}

@Composable
private fun EmptyGarage(onAddAccount: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "No cars yet",
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Add your first car to see it here. Create one API key per vehicle in the " +
                "MySkoda app and add it below — cars from all your accounts show up in this one garage.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onAddAccount) {
            Icon(AppIcons.Add, contentDescription = null)
            Spacer(Modifier.height(4.dp))
            Text("Add car")
        }
    }
}
