package com.bettermyskoda.feature.onboarding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bettermyskoda.core.data.VehicleRepository
import com.bettermyskoda.core.model.ApiException
import com.bettermyskoda.core.model.ProblemTypes
import com.bettermyskoda.core.model.VehicleSpec
import com.bettermyskoda.core.model.VinValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class OnboardingViewModel(
    private val repository: VehicleRepository,
) : ViewModel() {

    var state by mutableStateOf(OnboardingState())
        private set

    private var verifyJob: Job? = null

    fun onLabelChange(value: String) {
        state = state.copy(label = value)
    }

    fun onTrimChange(value: String) {
        state = state.copy(trim = value)
    }

    fun onEngineChange(value: String) {
        state = state.copy(engine = value)
    }

    fun onDrivetrainChange(value: String) {
        state = state.copy(drivetrain = value)
    }

    fun onApiKeyChange(value: String) {
        verifyJob?.cancel()
        lastKeyExpiry = null
        state = state.copy(apiKey = value, checks = emptyList(), isVerifying = false, error = null)
    }

    fun onVinsChange(value: String) {
        verifyJob?.cancel()
        lastKeyExpiry = null
        state = state.copy(vinsText = value, checks = emptyList(), isVerifying = false, error = null)
    }

    /** Verifies every entered VIN against the entered API key. Results land in [state.checks]. */
    fun verify() {
        val candidates = VinValidator.parseCandidates(state.vinsText)
        if (state.apiKey.isBlank() || candidates.isEmpty()) return
        verifyJob?.cancel()
        verifyJob = viewModelScope.launch {
            state = state.copy(
                isVerifying = true,
                error = null,
                checks = candidates.map { VinCheck(it, VinCheckStatus.CHECKING) },
            )
            val results = candidates.map { vin ->
                if (!VinValidator.isValid(vin)) {
                    VinCheck(vin, VinCheckStatus.FAILED, error = "Invalid VIN format (17 chars, no I/O/Q)")
                } else {
                    try {
                        val result = repository.verifyVehicle(state.apiKey, vin)
                        lastKeyExpiry = result.keyExpiresAtEpochMs
                        VinCheck(
                            vin,
                            VinCheckStatus.OK,
                            name = result.info.name ?: result.info.licensePlate,
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: ApiException) {
                        VinCheck(vin, VinCheckStatus.FAILED, error = friendlyError(e))
                    } catch (e: Exception) {
                        VinCheck(vin, VinCheckStatus.FAILED, error = e.message ?: "Network error")
                    }
                }
            }
            state = state.copy(isVerifying = false, checks = results)
        }
    }

    /** Persists the account with the API key (encrypted) and the VINs that verified OK. */
    fun save() {
        val okVins = state.checks.filter { it.status == VinCheckStatus.OK }.map { it.vin }
        if (state.apiKey.isBlank() || okVins.isEmpty()) return
        viewModelScope.launch {
            state = state.copy(isSaving = true, error = null)
            try {
                repository.addAccount(state.label, state.apiKey, okVins, lastKeyExpiry)
                val combinedEngine = listOf(state.engine.trim(), state.drivetrain.trim())
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                val spec = VehicleSpec(
                    trim = state.trim.trim().takeIf { it.isNotBlank() },
                    engine = combinedEngine.takeIf { it.isNotBlank() },
                )
                okVins.forEach { vin -> repository.updateSpec(vin, spec) }
                state = state.copy(isSaving = false, saved = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state = state.copy(isSaving = false, error = e.message ?: "Could not save account")
            }
        }
    }

    private var lastKeyExpiry: Long? = null

    private fun friendlyError(e: ApiException): String = when {
        e.hasProblemType(ProblemTypes.API_KEY_EXPIRED) ->
            "API key expired — create a new one in the MySkoda app"
        e.hasProblemType(ProblemTypes.API_KEY_NOT_AUTHORIZED) ->
            "Key is not authorized for this VIN — select the vehicle when creating the key in the MySkoda app"
        e.status == 401 -> "API key rejected (401)"
        e.status == 403 -> "API key not authorized (403)"
        e.status == 404 -> "Vehicle not found (404)"
        e.status == 429 -> "Rate limit exceeded — wait a while and try again"
        e.status > 0 -> "HTTP ${e.status}: ${e.message}"
        else -> e.message ?: "Network error"
    }
}

data class OnboardingState(
    val label: String = "",
    val apiKey: String = "",
    val vinsText: String = "",
    val checks: List<VinCheck> = emptyList(),
    val trim: String = "",
    val engine: String = "",
    val drivetrain: String = "",
    val isVerifying: Boolean = false,
    val isSaving: Boolean = false,
    val saved: Boolean = false,
    val error: String? = null,
) {
    val parsedVins: List<String> get() = VinValidator.parseCandidates(vinsText)
    val isVerified: Boolean get() = checks.any { it.status == VinCheckStatus.OK }
    val canVerify: Boolean get() = apiKey.isNotBlank() && parsedVins.isNotEmpty() && !isVerifying
    val canSave: Boolean
        get() = isVerified &&
            trim.isNotBlank() &&
            engine.isNotBlank() &&
            drivetrain.isNotBlank() &&
            !isSaving &&
            !saved
}

data class VinCheck(
    val vin: String,
    val status: VinCheckStatus,
    val name: String? = null,
    val error: String? = null,
)

enum class VinCheckStatus { CHECKING, OK, FAILED }

class OnboardingViewModelFactory(
    private val repository: VehicleRepository,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        OnboardingViewModel(repository) as T
}
