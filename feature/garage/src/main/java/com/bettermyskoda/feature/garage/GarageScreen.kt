package com.bettermyskoda.feature.garage

import com.bettermyskoda.core.ui.theme.AppIcons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import com.bettermyskoda.core.ui.components.AppOutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.ImageLoader
import com.bettermyskoda.core.model.Account
import com.bettermyskoda.core.model.ApiException
import com.bettermyskoda.core.model.ProblemTypes
import com.bettermyskoda.core.model.VehicleLoadResult
import com.bettermyskoda.core.ui.components.AccountCard
import com.bettermyskoda.core.ui.components.ScreenTitle
import com.bettermyskoda.core.ui.components.ScrollToTopButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GarageScreen(
    viewModel: GarageViewModel = viewModel(),
    imageLoader: ImageLoader,
    onAddAccount: () -> Unit,
    onVehicleClick: (String) -> Unit,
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
                        item(key = "account-${account.id}") {
                            AccountCard(
                                account = account,
                                vehicles = accountVehicles,
                                imageLoader = imageLoader,
                                onVehicleClick = onVehicleClick,
                                modifier = Modifier.padding(horizontal = 16.dp),
                                lastVehicleVin = viewModel.lastVehicleVin,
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
            var text by remember(account.id) { mutableStateOf(account.label) }
            AlertDialog(
                onDismissRequest = { renamingAccount = null },
                title = { Text("Rename account") },
                text = {
                    AppOutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text("Label") },
                        singleLine = true,
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.renameAccount(account.id, text)
                            renamingAccount = null
                        },
                    ) { Text("Save") }
                },
                dismissButton = {
                    TextButton(onClick = { renamingAccount = null }) { Text("Cancel") }
                },
            )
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
