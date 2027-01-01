package com.alara.feature.garage

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.alara.core.data.VehicleRepository
import com.alara.core.model.Account
import com.alara.core.model.VehicleLoadResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class GarageViewModel(
    private val repository: VehicleRepository,
) : ViewModel() {

    var state by mutableStateOf(GarageState())
        private set

    /** VIN of the car currently shown on the "Car" tab — gets a checkmark in the list. */
    var lastVehicleVin by mutableStateOf<String?>(null)
        private set

    private var refreshJob: Job? = null

    init {
        viewModelScope.launch {
            repository.accounts.collect { accounts ->
                state = state.copy(accounts = accounts)
            }
        }
        // Refresh only when the account SET changes (car added/removed) — NOT on every
        // accounts emission: every fetch also writes the quota/key-expiry onto the
        // account, so collecting the raw flow here would loop refresh -> write -> emit
        // -> refresh and burn the API quota while the garage is open.
        viewModelScope.launch {
            repository.accounts
                .map { accounts -> accounts.map { it.id to it.vehicleVins } }
                .distinctUntilChanged()
                .collect { pairs ->
                    if (pairs.isNotEmpty()) {
                        refresh()
                    } else {
                        state = state.copy(isLoading = false, isRefreshing = false, vehicles = emptyList())
                    }
                }
        }
        viewModelScope.launch {
            repository.lastVehicleVin.collect { lastVehicleVin = it }
        }
    }

    fun refresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            state = state.copy(isRefreshing = true)
            try {
                val results = repository.refreshAll()
                state = state.copy(isLoading = false, isRefreshing = false, vehicles = results)
            } finally {
                state = state.copy(isLoading = false, isRefreshing = false)
            }
        }
    }

    fun renameAccount(accountId: String, label: String) {
        viewModelScope.launch { repository.renameAccount(accountId, label) }
    }

    fun removeAccount(accountId: String) {
        viewModelScope.launch { repository.removeAccount(accountId) }
    }

    fun upgradeCloudAccount(accountId: String, apiKey: String, label: String) {
        viewModelScope.launch { repository.upgradeCloudAccount(accountId, apiKey, label) }
    }
}

data class GarageState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val accounts: List<Account> = emptyList(),
    val vehicles: List<VehicleLoadResult> = emptyList(),
) {
    val isEmpty: Boolean get() = !isLoading && accounts.isEmpty()
}

class GarageViewModelFactory(
    private val repository: VehicleRepository,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        GarageViewModel(repository) as T
}
