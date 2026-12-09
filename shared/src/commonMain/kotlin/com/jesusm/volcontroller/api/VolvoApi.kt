package com.jesusm.volcontroller.api

import com.jesusm.volcontroller.VolvoConfig
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.accept
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import com.jesusm.volcontroller.auth.NotSignedInException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject

class VolvoApiException(val status: Int, message: String) : Exception(message)

/**
 * Volvo Connected Vehicle API v2 (https://developer.volvocars.com/apis/connected-vehicle/v2/)
 * and Energy API v2 (https://developer.volvocars.com/apis/energy/v2/).
 */
class VolvoApi(
    private val config: VolvoConfig,
    private val httpClient: HttpClient,
    private val accessToken: suspend () -> String,
) {
    private val base get() = "${config.apiBaseUrl}/connected-vehicle/v2/vehicles"

    suspend fun vehicles(): List<String> =
        get<DataEnvelope<List<VehicleRef>>>(base).data.map { it.vin }

    suspend fun details(vin: String): VehicleDetails =
        get<DataEnvelope<VehicleDetails>>("$base/$vin").data

    /**
     * Reads every status the screen shows, in parallel. A part the car does not support (or that
     * fails) is left null; only when every part fails is the first error thrown.
     * [electrified] adds the Energy API, which only answers for electric and plug-in hybrid cars.
     */
    suspend fun status(vin: String, electrified: Boolean = false): VehicleStatus = coroutineScope {
        val doors = async { optional { get<DataEnvelope<DoorsStatus>>("$base/$vin/doors").data } }
        val windows = async { optional { get<DataEnvelope<WindowsStatus>>("$base/$vin/windows").data } }
        val odometer = async { optional { get<DataEnvelope<OdometerStatus>>("$base/$vin/odometer").data.odometer } }
        val fuel = async { optional { get<DataEnvelope<FuelStatus>>("$base/$vin/fuel").data } }
        val statistics = async { optional { get<DataEnvelope<TripStatistics>>("$base/$vin/statistics").data } }
        val availability = async {
            optional { get<DataEnvelope<CommandAccessibility>>("$base/$vin/command-accessibility").data.availabilityStatus }
        }
        val commands = async { optional { supportedCommands(vin) } }
        val energy = async { if (electrified) optional { energy(vin) } else Result.success(null) }

        val results = listOf(doors, windows, odometer, fuel, statistics, availability, commands, energy).map { it.await() }
        if (results.all { it.getOrNull() == null }) results.firstNotNullOfOrNull { it.exceptionOrNull() }?.let { throw it }

        val doorsStatus = doors.await().getOrNull()
        VehicleStatus(
            lockState = when (doorsStatus?.centralLock?.value) {
                "LOCKED" -> LockState.LOCKED
                "UNLOCKED" -> LockState.UNLOCKED
                else -> LockState.UNKNOWN
            },
            odometer = odometer.await().getOrNull(),
            doors = doorsStatus,
            windows = windows.await().getOrNull(),
            fuel = fuel.await().getOrNull(),
            statistics = statistics.await().getOrNull(),
            energy = energy.await().getOrNull(),
            availability = availability.await().getOrNull(),
            supportedCommands = commands.await().getOrNull(),
        )
    }

    /** Runs one status read; a sign-out or cancellation still stops the whole refresh. */
    private suspend fun <T> optional(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: NotSignedInException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    /** The commands the car lists that the app knows, matched on the last part of their address. */
    suspend fun supportedCommands(vin: String): Set<VehicleCommand> =
        get<DataEnvelope<List<AvailableCommand>>>("$base/$vin/commands").data
            .mapNotNull { it.href?.substringAfterLast('/')?.let(VehicleCommand::fromPath) }
            .toSet()

    /** Energy API v2 state: a map of data points, each OK with a value or ERROR when not reported. */
    suspend fun energy(vin: String): EnergyState {
        val body = get<JsonObject>("${config.apiBaseUrl}/energy/v2/vehicles/$vin/state")
        // Read the map whether or not Volvo wraps it in "data".
        val map = (body["data"] as? JsonObject) ?: body
        val resources = map.mapValues { (_, element) -> resource(element) }
        fun number(key: String) = resources[key]?.value?.doubleOrNull
        fun text(key: String) = resources[key]?.value?.contentOrNull
        return EnergyState(
            batteryChargeLevel = number("batteryChargeLevel"),
            electricRange = number("electricRange"),
            rangeUnit = resources["electricRange"]?.unit,
            chargerConnectionStatus = text("chargerConnectionStatus"),
            chargingStatus = text("chargingStatus"),
            chargingType = text("chargingType"),
            chargingPowerWatts = number("chargingPower"),
            minutesToTarget = number("estimatedChargingTimeToTargetBatteryChargeLevel"),
            targetBatteryChargeLevel = number("targetBatteryChargeLevel"),
        )
    }

    private fun resource(element: JsonElement): EnergyResource? =
        runCatching { json.decodeFromJsonElement<EnergyResource>(element.jsonObject) }.getOrNull()
            ?.takeIf { it.status == null || it.status == "OK" }

    suspend fun send(vin: String, command: VehicleCommand): CommandResult =
        request<DataEnvelope<CommandResult>>("$base/$vin/commands/${command.path}") { url ->
            httpClient.post(url) {
                authorize()
                contentType(ContentType.Application.Json)
                setBody(JsonObject(emptyMap()))
            }
        }.data

    private suspend inline fun <reified T> get(url: String): T =
        request(url) { httpClient.get(it) { authorize() } }

    private suspend inline fun <reified T> request(url: String, call: (String) -> HttpResponse): T {
        val response = call(url)
        if (response.status.value !in 200..299) {
            throw VolvoApiException(response.status.value, "Volvo API returned HTTP ${response.status.value}")
        }
        return response.body()
    }

    private suspend fun HttpRequestBuilder.authorize() {
        bearerAuth(accessToken())
        header("vcc-api-key", config.apiKey)
        accept(ContentType.Application.Json)
    }

    companion object {
        val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

        fun createHttpClient(): HttpClient = HttpClient {
            install(ContentNegotiation) { json(json) }
        }
    }
}
