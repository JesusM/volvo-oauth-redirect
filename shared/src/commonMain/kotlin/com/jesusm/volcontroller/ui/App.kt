package com.jesusm.volcontroller.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.jesusm.volcontroller.api.VehicleCommand
import com.jesusm.volcontroller.api.VehicleDetails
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
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOfNotNull(
                    vehicle.modelYear?.let { "Model year $it" },
                    vehicle.fuelType?.let { "Fuel: ${it.lowercase()}" },
                    vehicle.externalColour,
                    vehicle.vin,
                ).forEach { Text(it) }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    val status = state.status
                    Text(
                        when (status?.lockState) {
                            LockState.LOCKED -> "Locked"
                            LockState.UNLOCKED -> "Unlocked"
                            LockState.UNKNOWN -> "Lock status unknown"
                            null -> "Loading status…"
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    status?.odometer?.value?.let { Text("Odometer: $it ${status.odometer.unit ?: "km"}") }
                }
                if (state.statusLoading) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                } else {
                    TextButton(onClick = viewModel::refreshStatus) { Text("Refresh") }
                }
            }
        }
        CommandRow(state, VehicleCommand.LOCK, VehicleCommand.UNLOCK, viewModel::send)
        CommandRow(state, VehicleCommand.CLIMATE_START, VehicleCommand.CLIMATE_STOP, viewModel::send)
    }
}

@Composable
private fun CommandRow(
    state: VehiclesUiState,
    first: VehicleCommand,
    second: VehicleCommand,
    onCommand: (VehicleCommand) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(first, second).forEachIndexed { index, command ->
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

private fun vehicleName(vehicle: VehicleDetails): String =
    listOfNotNull(vehicle.descriptions?.model, vehicle.modelYear?.toString()).joinToString(" ").ifEmpty { vehicle.vin }
