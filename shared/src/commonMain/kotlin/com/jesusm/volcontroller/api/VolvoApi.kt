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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

class VolvoApiException(val status: Int, message: String) : Exception(message)

/** Volvo Connected Vehicle API v2: https://developer.volvocars.com/apis/connected-vehicle/v2/ */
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

    suspend fun status(vin: String): VehicleStatus {
        val doors = get<DataEnvelope<DoorsStatus>>("$base/$vin/doors").data
        val odometer = get<DataEnvelope<OdometerStatus>>("$base/$vin/odometer").data
        val lock = when (doors.centralLock?.value) {
            "LOCKED" -> LockState.LOCKED
            "UNLOCKED" -> LockState.UNLOCKED
            else -> LockState.UNKNOWN
        }
        return VehicleStatus(lockState = lock, odometer = odometer.odometer)
    }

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
