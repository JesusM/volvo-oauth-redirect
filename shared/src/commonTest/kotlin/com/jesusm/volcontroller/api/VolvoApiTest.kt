package com.jesusm.volcontroller.api

import com.jesusm.volcontroller.VolvoConfig
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class VolvoApiTest {
    private val base = "https://api.volvocars.com/connected-vehicle/v2/vehicles"
    private val responses = mutableMapOf<String, Pair<HttpStatusCode, String>>()
    private val requests = mutableListOf<Pair<HttpMethod, String>>()

    private val api = VolvoApi(
        config = VolvoConfig(clientId = "client", clientSecret = "secret", apiKey = "the-key"),
        httpClient = HttpClient(MockEngine { request ->
            assertEquals("Bearer token", request.headers[HttpHeaders.Authorization])
            assertEquals("the-key", request.headers["vcc-api-key"])
            requests += request.method to request.url.toString()
            val (status, body) = responses[request.url.toString()] ?: (HttpStatusCode.NotFound to "{}")
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }) {
            install(ContentNegotiation) { json(VolvoApi.json) }
        },
        accessToken = { "token" },
    )

    @Test
    fun listsVehiclesAndDetails() = runTest {
        responses[base] = HttpStatusCode.OK to """{"data":[{"vin":"VIN1"}]}"""
        responses["$base/VIN1"] = HttpStatusCode.OK to
            """{"data":{"vin":"VIN1","modelYear":2024,"descriptions":{"model":"XC40"},"newField":1}}"""

        assertEquals(listOf("VIN1"), api.vehicles())
        val details = api.details("VIN1")
        assertEquals("XC40", details.descriptions?.model)
        assertEquals(2024, details.modelYear)
    }

    @Test
    fun readsLockAndOdometer() = runTest {
        responses["$base/VIN1/doors"] = HttpStatusCode.OK to
            """{"data":{"centralLock":{"value":"LOCKED","timestamp":"2026-12-01T10:00:00Z"}}}"""
        responses["$base/VIN1/odometer"] = HttpStatusCode.OK to
            """{"data":{"odometer":{"value":12345,"unit":"km"}}}"""

        val status = api.status("VIN1")
        assertEquals(LockState.LOCKED, status.lockState)
        assertEquals(12345L, status.odometer?.value)
    }

    @Test
    fun sendsCommandAsPost() = runTest {
        responses["$base/VIN1/commands/lock"] = HttpStatusCode.OK to
            """{"data":{"vin":"VIN1","invokeStatus":"COMPLETED","message":""}}"""

        assertTrue(api.send("VIN1", VehicleCommand.LOCK).succeeded)
        assertEquals(HttpMethod.Post, requests.single().first)
    }

    @Test
    fun errorStatusThrows() = runTest {
        responses[base] = HttpStatusCode.Unauthorized to "{}"
        val e = assertFailsWith<VolvoApiException> { api.vehicles() }
        assertEquals(401, e.status)
    }
}
