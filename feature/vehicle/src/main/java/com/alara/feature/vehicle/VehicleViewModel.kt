package com.alara.feature.vehicle

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.alara.core.data.VehicleRepository
import com.alara.core.model.CachedVehicle
import com.alara.core.model.CommandOutcome
import com.alara.core.model.RateLimitInfo
import com.alara.core.model.VehicleSnapshot
import com.alara.core.model.VehicleSpec
import com.alara.core.model.VehicleCommand
import com.alara.core.model.toUserMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class VehicleViewModel(
    private val repository: VehicleRepository,
    private val vin: String,
    private val refreshOnlyIfStale: Boolean = false,
) : ViewModel() {

    var state by mutableStateOf(DetailState(isLoading = true))
        private set

    private var refreshJob: Job? = null
    private var commandJob: Job? = null
    private var lastWeatherCoords: Pair<Double, Double>? = null

    init {
        viewModelScope.launch {
            repository.cachedVehicle(vin).collectLatest { cached ->
                state = state.copy(cached = cached, isLoading = cached == null && state.isLoading)
            }
        }
        viewModelScope.launch {
            repository.accountFor(vin).collectLatest { account ->
                state = state.copy(
                    quota = account?.quota,
                    accountLabel = account?.label,
                    isReadOnly = account != null && !repository.hasFullControl(account.id),
                )
            }
        }
        viewModelScope.launch {
            repository.historyFor(vin).collectLatest { history ->
                state = state.copy(history = history)
            }
        }
        viewModelScope.launch {
            repository.specFor(vin).collectLatest { spec ->
                state = state.copy(spec = spec)
            }
        }
        viewModelScope.launch {
            val cached = repository.cachedVehicle(vin).first()
            val ageMs = cached?.let { System.currentTimeMillis() - it.state.fetchedAtEpochMs }
            if (ageMs != null && ageMs < SWIPE_STALE_MS) {
                state = state.copy(isLoading = false)
                loadOutsideTemperature()
                return@launch
            }
            refresh()
        }
    }

    private var lastRefreshRequestMs: Long = 0L

    /**
     * Quota-aware refresh; on rate limit the cached state stays and [DetailState.rateLimited] is set.
     * Pulling to refresh twice within 10 seconds forces a live API fetch ([forceApi] = true),
     * bypassing the 2-minute cloud cache.
     */
    fun refresh(forceApi: Boolean = false) {
        if (refreshJob?.isActive == true) return
        val now = System.currentTimeMillis()
        val effectiveForceApi = forceApi || (now - lastRefreshRequestMs in 1..10_000L)
        lastRefreshRequestMs = now
        refreshJob = viewModelScope.launch {
            state = state.copy(isRefreshing = true, error = null, rateLimited = false)
            try {
                val account = repository.accountFor(vin).first()
                if (account == null) {
                    state = state.copy(isLoading = false, isRefreshing = false, error = "Vehicle's account not found")
                    return@launch
                }
                when (val outcome = repository.refreshVehicle(account, vin, forceApi = effectiveForceApi)) {
                    is VehicleRepository.RefreshOutcome.Fresh -> {
                        state = state.copy(isLoading = false, isRefreshing = false)
                        loadOutsideTemperature()
                    }
                    is VehicleRepository.RefreshOutcome.RateLimited ->
                        state = state.copy(isLoading = false, isRefreshing = false, rateLimited = true)
                    is VehicleRepository.RefreshOutcome.Error ->
                        state = state.copy(
                            isLoading = false,
                            isRefreshing = false,
                            error = outcome.error.message ?: "Error",
                        )
                }
            } finally {
                state = state.copy(isLoading = false, isRefreshing = false)
            }
        }
    }

    /**
     * Sends a remote command to the car. On success a delayed refresh picks up the new
     * state once the car has applied the command (it takes a few seconds).
     */
    fun sendCommand(command: VehicleCommand) {
        if (commandJob?.isActive == true) return
        commandJob = viewModelScope.launch {
            val account = repository.accountFor(vin).first()
            if (account == null) {
                state = state.copy(snackbar = "Vehicle's account not found")
                return@launch
            }
            state = state.copy(pendingCommand = command, snackbar = null)
            try {
                when (val outcome = repository.sendCommand(account, vin, command)) {
                    is CommandOutcome.Accepted -> {
                        state = state.copy(snackbar = "${command.label()} — sent")
                        delay(COMMAND_SETTLE_DELAY_MS)
                        refresh(forceApi = true)
                    }
                    is CommandOutcome.Rejected ->
                        state = state.copy(pendingCommand = null, snackbar = outcome.error.toUserMessage())
                }
            } finally {
                if (state.pendingCommand == command) {
                    state = state.copy(pendingCommand = null)
                }
            }
        }
    }

    /** Outside temperature at the car's parking position (Open-Meteo) for the climate cards. */
    private fun loadOutsideTemperature() {
        viewModelScope.launch {
            val parking = repository.cachedVehicle(vin).first()?.state?.parkingPosition
            val lat = parking?.latitude ?: return@launch
            val lon = parking.longitude ?: return@launch
            val coords = lat to lon
            if (lastWeatherCoords == coords && state.outsideTemperatureCelsius != null) return@launch
            val temp = repository.outsideTemperatureCelsius(lat, lon)
            if (temp != null) {
                lastWeatherCoords = coords
                state = state.copy(outsideTemperatureCelsius = temp)
            }
        }
    }

    fun saveSpec(spec: VehicleSpec) {
        viewModelScope.launch {
            repository.updateSpec(vin, spec)
            state = state.copy(snackbar = "Car details saved")
        }
    }

    fun consumeSnackbar() {
        state = state.copy(snackbar = null)
    }

    fun showMessage(message: String) {
        state = state.copy(snackbar = message)
    }

    private companion object {
        const val COMMAND_SETTLE_DELAY_MS = 10_000L
        const val SWIPE_STALE_MS = 10 * 60 * 1000L
    }
}

data class DetailState(
    val cached: CachedVehicle? = null,
    val quota: RateLimitInfo? = null,
    /** The name we gave this car in Alara (account label); shown as the big title. */
    val accountLabel: String? = null,
    /** True when this car came from a read-only cloud share (no local API key, not a demo car). */
    val isReadOnly: Boolean = false,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val rateLimited: Boolean = false,
    val error: String? = null,
    /** Command currently being sent (drives the chip spinner). */
    val pendingCommand: VehicleCommand? = null,
    /** One-shot message for the snackbar; cleared via [VehicleViewModel.consumeSnackbar]. */
    val snackbar: String? = null,
    /** Locally recorded snapshots — drives "driving data" (no API for trip stats). */
    val history: List<VehicleSnapshot> = emptyList(),
    /** Outside temperature at the parking position (weather service, not the Skoda API). */
    val outsideTemperatureCelsius: Double? = null,
    /** Owner-entered details the API does not expose. */
    val spec: VehicleSpec = VehicleSpec(),
)

class VehicleViewModelFactory(
    private val repository: VehicleRepository,
    private val vin: String,
    private val refreshOnlyIfStale: Boolean = false,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        VehicleViewModel(repository, vin, refreshOnlyIfStale) as T
}
