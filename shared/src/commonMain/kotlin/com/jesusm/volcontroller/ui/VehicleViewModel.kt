package com.jesusm.volcontroller.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jesusm.volcontroller.api.VehicleCommand
import com.jesusm.volcontroller.api.VehicleDetails
import com.jesusm.volcontroller.api.VehicleStatus
import com.jesusm.volcontroller.api.VolvoApi
import com.jesusm.volcontroller.auth.NotSignedInException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VehiclesUiState(
    val loading: Boolean = false,
    val vehicles: List<VehicleDetails> = emptyList(),
    val selectedVin: String? = null,
    val status: VehicleStatus? = null,
    val statusLoading: Boolean = false,
    val runningCommand: VehicleCommand? = null,
    val message: String? = null,
) {
    val selected: VehicleDetails? get() = vehicles.firstOrNull { it.vin == selectedVin }
}

class VehicleViewModel(private val api: VolvoApi) : ViewModel() {
    private val _state = MutableStateFlow(VehiclesUiState())
    val state: StateFlow<VehiclesUiState> = _state.asStateFlow()

    init {
        loadVehicles()
    }

    fun loadVehicles() = launchCatching(onError = { copy(loading = false) }) {
        _state.update { it.copy(loading = true, message = null) }
        val vehicles = api.vehicles().map { vin -> async { api.details(vin) } }.awaitAll()
        _state.update { it.copy(loading = false, vehicles = vehicles) }
        // With a single car, go straight to it.
        vehicles.singleOrNull()?.let { select(it.vin) }
    }

    fun select(vin: String?) {
        _state.update { it.copy(selectedVin = vin, status = null, message = null) }
        if (vin != null) refreshStatus()
    }

    fun refreshStatus() {
        val vin = _state.value.selectedVin ?: return
        launchCatching(onError = { copy(statusLoading = false) }) {
            _state.update { it.copy(statusLoading = true) }
            val electrified = _state.value.vehicles.firstOrNull { it.vin == vin }?.isElectrified == true
            val status = api.status(vin, electrified)
            _state.update { if (it.selectedVin == vin) it.copy(status = status, statusLoading = false) else it }
        }
    }

    fun send(command: VehicleCommand) {
        val vin = _state.value.selectedVin ?: return
        if (_state.value.runningCommand != null) return
        launchCatching(onError = { copy(runningCommand = null) }) {
            _state.update { it.copy(runningCommand = command, message = null) }
            val result = api.send(vin, command)
            val message = if (result.succeeded) {
                "${command.label}: done"
            } else {
                "${command.label}: ${result.invokeStatus ?: "failed"}${result.message?.let { " ($it)" } ?: ""}"
            }
            _state.update { it.copy(runningCommand = null, message = message) }
            if (result.succeeded) refreshStatus()
        }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    private fun launchCatching(onError: VehiclesUiState.() -> VehiclesUiState, block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit) =
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: NotSignedInException) {
                // AuthManager has already signed out, which takes the app back to the sign-in screen.
                _state.update { it.onError() }
            } catch (e: Exception) {
                _state.update { it.onError().copy(message = e.message ?: "Something went wrong") }
            }
        }
}
