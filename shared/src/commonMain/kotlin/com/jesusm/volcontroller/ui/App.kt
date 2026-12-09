package com.jesusm.volcontroller.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jesusm.volcontroller.AppGraph
import com.jesusm.volcontroller.api.LockState
import com.jesusm.volcontroller.api.StatusValue
import com.jesusm.volcontroller.api.VehicleCommand
import com.jesusm.volcontroller.api.VehicleDetails
import com.jesusm.volcontroller.api.VehicleStatus
import com.jesusm.volcontroller.auth.AuthState

@Composable
fun App(graph: AppGraph) {
    MaterialTheme {
        val authState by graph.auth.state.collectAsStateWithLifecycle()
        when (authState) {
            AuthState.SignedIn -> {
                val viewModel = viewModel { VehicleViewModel(graph.api) }
                VehiclesScreen(viewModel, onSignOut = graph.auth::signOut)
            }
            else -> SignInScreen(
                state = authState,
                onSignIn = graph.auth::startSignIn,
                onCancel = graph.auth::cancelSignIn,
            )
        }
    }
}

@Composable
private fun SignInScreen(state: AuthState, onSignIn: () -> String, onCancel: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("VolController", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "Sign in with your Volvo ID to see and control your car.",
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        if (state == AuthState.SigningIn) {
            CircularProgressIndicator()
            Spacer(Modifier.height(8.dp))
            Text("Finish signing in in the browser.")
            TextButton(onClick = onCancel) { Text("Cancel") }
        } else {
            Button(onClick = { uriHandler.openUri(onSignIn()) }) { Text("Sign in with Volvo ID") }
        }
        if (state is AuthState.Failed) {
            Spacer(Modifier.height(16.dp))
            Text(state.message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VehiclesScreen(viewModel: VehicleViewModel, onSignOut: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.dismissMessage()
        }
    }
    LifecycleResumeEffect(Unit) {
        viewModel.refreshStatus()
        onPauseOrDispose { }
    }
    val selected = state.selected
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(selected?.let(::vehicleName) ?: "Your vehicles") },
                navigationIcon = {
                    if (selected != null && state.vehicles.size > 1) {
                        TextButton(onClick = { viewModel.select(null) }) { Text("Back") }
                    }
                },
                actions = { TextButton(onClick = onSignOut) { Text("Sign out") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                selected != null -> VehicleDetail(state, selected, viewModel)
                state.vehicles.isEmpty() -> Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("No vehicles found on this Volvo ID.")
                    TextButton(onClick = viewModel::loadVehicles) { Text("Try again") }
                }
                else -> LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.vehicles, key = { it.vin }) { vehicle ->
                        Card(Modifier.fillMaxWidth().clickable { viewModel.select(vehicle.vin) }) {
                            Column(Modifier.padding(16.dp)) {
                                Text(vehicleName(vehicle), style = MaterialTheme.typography.titleMedium)
                                Text(vehicle.vin, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VehicleDetail(state: VehiclesUiState, vehicle: VehicleDetails, viewModel: VehicleViewModel) {
    val status = state.status
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                listOfNotNull(
                    vehicle.modelYear?.let { "Model year $it" },
                    vehicle.fuelType?.lowercase(),
                    vehicle.externalColour,
                ).joinToString(" · ").ifEmpty { vehicle.vin },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            if (state.statusLoading) {
                CircularProgressIndicator(Modifier.size(24.dp))
            } else {
                TextButton(onClick = viewModel::refreshStatus) { Text("Refresh") }
            }
        }

        status?.availability?.takeIf { it.isUnavailable }?.let { availability ->
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            ) {
                Text(
                    "The car can't take commands right now: ${unavailableReason(availability.unavailableReason)}.",
                    Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }

        StatusCard("Security") {
            Text(
                when (status?.lockState) {
                    LockState.LOCKED -> "Locked"
                    LockState.UNLOCKED -> "Unlocked"
                    LockState.UNKNOWN -> "Lock status unknown"
                    null -> "Loading status…"
                },
                style = MaterialTheme.typography.titleLarge,
            )
            if (status != null) {
                val open = (status.doors?.open.orEmpty() + status.windows?.open.orEmpty())
                when {
                    status.doors == null && status.windows == null -> {}
                    open.isEmpty() -> Text("Doors and windows closed", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> Text("Open: ${open.joinToString(", ")}", color = MaterialTheme.colorScheme.error)
                }
            }
            CommandRow(state, VehicleCommand.LOCK, VehicleCommand.UNLOCK, viewModel::send)
        }

        val energyLines = status?.let(::energyLines).orEmpty()
        if (energyLines.isNotEmpty()) {
            StatusCard("Energy") {
                status?.energy?.batteryChargeLevel?.let {
                    LinearProgressIndicator(progress = { (it / 100).toFloat() }, modifier = Modifier.fillMaxWidth())
                }
                energyLines.forEach { Text(it) }
            }
        }

        StatusCard("Climate") {
            CommandRow(state, VehicleCommand.CLIMATE_START, VehicleCommand.CLIMATE_STOP, viewModel::send)
        }

        StatusCard("Find my car") {
            CommandRow(state, VehicleCommand.FLASH, VehicleCommand.HONK_FLASH, viewModel::send)
        }

        val tripLines = status?.let(::tripLines).orEmpty()
        if (tripLines.isNotEmpty()) {
            StatusCard("Trip") { tripLines.forEach { Text(it) } }
        }

        Text(vehicle.vin, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StatusCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}

@Composable
private fun CommandRow(
    state: VehiclesUiState,
    first: VehicleCommand,
    second: VehicleCommand,
    onCommand: (VehicleCommand) -> Unit,
) {
    val commands = listOf(first, second).filter { state.status?.supports(it) ?: true }
    if (commands.isEmpty()) return
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        commands.forEachIndexed { index, command ->
            val modifier = Modifier.weight(1f)
            val content: @Composable () -> Unit = {
                if (state.runningCommand == command) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(command.label)
                }
            }
            val enabled = state.runningCommand == null
            if (index == 0) {
                Button(onClick = { onCommand(command) }, modifier = modifier, enabled = enabled) { content() }
            } else {
                OutlinedButton(onClick = { onCommand(command) }, modifier = modifier, enabled = enabled) { content() }
            }
        }
    }
}

internal fun energyLines(status: VehicleStatus): List<String> {
    val energy = status.energy
    val battery = energy?.batteryChargeLevel ?: status.fuel?.batteryChargeLevel?.value
    return listOfNotNull(
        battery?.let { "Battery ${it.format()} %" + (energy?.targetBatteryChargeLevel?.let { t -> " (target ${t.format()} %)" } ?: "") },
        (energy?.electricRange ?: status.statistics?.distanceToEmptyBattery?.value)?.let {
            "Electric range ${it.format()} ${energy?.rangeUnit ?: status.statistics?.distanceToEmptyBattery?.unit ?: "km"}"
        },
        energy?.chargingStatus?.takeIf { it != "IDLE" }?.let { charging ->
            listOfNotNull(
                charging.lowercase().replaceFirstChar { it.uppercase() },
                energy.chargingType?.takeIf { it != "NONE" },
                energy.chargingPowerWatts?.takeIf { it > 0 }?.let { "${(it / 1000).format(1)} kW" },
                energy.minutesToTarget?.takeIf { it > 0 }?.let { "${it.toInt() / 60} h ${it.toInt() % 60} min left" },
            ).joinToString(" · ")
        } ?: energy?.chargerConnectionStatus?.takeIf { it == "CONNECTED" }?.let { "Plugged in" },
        status.fuel?.fuelAmount.line("Fuel", unit = "l"),
        status.statistics?.distanceToEmptyTank.line("Fuel range", unit = "km"),
    )
}

internal fun tripLines(status: VehicleStatus): List<String> {
    val stats = status.statistics
    return listOfNotNull(
        status.odometer?.let { odometer -> odometer.value?.let { "Odometer $it ${odometer.unit ?: "km"}" } },
        stats?.tripMeterAutomatic.line("Last trip", unit = "km", decimals = 1),
        stats?.averageEnergyConsumption.line("Average", unit = "kWh/100km", decimals = 1),
        stats?.averageFuelConsumption.line("Average", unit = "l/100km", decimals = 1),
        stats?.averageSpeed.line("Average speed", unit = "km/h"),
    )
}

/** "Label 12.3 unit", with Volvo's unit when it sends one; null when there is no value. */
private fun StatusValue<Double>?.line(label: String, unit: String, decimals: Int = 0): String? =
    this?.value?.let { "$label ${it.format(decimals)} ${this.unit ?: unit}" }

private fun unavailableReason(reason: String?): String = when (reason) {
    "NO_INTERNET" -> "it has no connection"
    "POWER_SAVING_MODE" -> "it is in power saving mode (drive it to wake it up)"
    "CAR_IN_USE" -> "it is in use"
    else -> "reason unknown"
}

/** Whole numbers without decimals, others rounded to [decimals]; no platform formatter in common code. */
private fun Double.format(decimals: Int = 0): String {
    // kotlin.math.round rounds half to even (6.25 to 6.2); people expect half up.
    fun roundHalfUp(x: Double) = kotlin.math.floor(x + 0.5).toLong()
    if (decimals == 0 || this == kotlin.math.floor(this)) return roundHalfUp(this).toString()
    var factor = 1.0
    repeat(decimals) { factor *= 10 }
    val scaled = roundHalfUp(this * factor)
    val whole = scaled / factor.toLong()
    val fraction = kotlin.math.abs(scaled % factor.toLong()).toString().padStart(decimals, '0')
    return "$whole.$fraction"
}

private fun vehicleName(vehicle: VehicleDetails): String =
    listOfNotNull(vehicle.descriptions?.model, vehicle.modelYear?.toString()).joinToString(" ").ifEmpty { vehicle.vin }
