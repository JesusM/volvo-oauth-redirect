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
import kotlin.test.assertFalse
import kotlin.test.assertNull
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
    fun statusKeepsWhatTheCarReportsWhenSomePartsFail() = runTest {
        responses["$base/VIN1/doors"] = HttpStatusCode.OK to
            """{"data":{"centralLock":{"value":"UNLOCKED"},"tailgate":{"value":"OPEN"},"hood":{"value":"CLOSED"}}}"""
        responses["$base/VIN1/windows"] = HttpStatusCode.OK to
            """{"data":{"frontLeftWindow":{"value":"AJAR"},"sunroof":{"value":"CLOSED"}}}"""
        responses["$base/VIN1/fuel"] = HttpStatusCode.OK to
            """{"data":{"batteryChargeLevel":{"value":81.5,"unit":"percentage"}}}"""
        responses["$base/VIN1/command-accessibility"] = HttpStatusCode.OK to
            """{"data":{"availabilityStatus":{"value":"UNAVAILABLE","unavailableReason":"POWER_SAVING_MODE"}}}"""
        responses["$base/VIN1/commands"] = HttpStatusCode.OK to
            """{"data":[{"command":"LOCK","href":"$base/VIN1/commands/lock"},
                {"command":"HONK_AND_FLASH","href":"$base/VIN1/commands/honk-flash"},
                {"command":"SOMETHING_NEW","href":"$base/VIN1/commands/something-new"}]}"""
        // odometer and statistics are left unanswered (404).

        val status = api.status("VIN1")

        assertEquals(LockState.UNLOCKED, status.lockState)
        assertEquals(listOf("Tailgate"), status.doors?.open)
        assertEquals(listOf("Front left window"), status.windows?.open)
        assertEquals(81.5, status.fuel?.batteryChargeLevel?.value)
        assertTrue(status.availability!!.isUnavailable)
        assertEquals(setOf(VehicleCommand.LOCK, VehicleCommand.HONK_FLASH), status.supportedCommands)
        assertFalse(status.supports(VehicleCommand.UNLOCK))
        assertNull(status.odometer)
        assertNull(status.statistics)
        // Not electrified: the Energy API is not called.
        assertTrue(requests.none { it.second.contains("/energy/") })
    }

    @Test
    fun statusThrowsWhenNothingAnswers() = runTest {
        val e = assertFailsWith<VolvoApiException> { api.status("VIN1") }
        assertEquals(404, e.status)
    }

    @Test
    fun withoutCommandListEveryCommandIsOffered() = runTest {
        responses["$base/VIN1/odometer"] = HttpStatusCode.OK to """{"data":{"odometer":{"value":1}}}"""
        val status = api.status("VIN1")
        assertNull(status.supportedCommands)
        assertTrue(VehicleCommand.entries.all(status::supports))
    }

    @Test
    fun readsEnergyStateAndSkipsErrors() = runTest {
        responses["https://api.volvocars.com/energy/v2/vehicles/VIN1/state"] = HttpStatusCode.OK to """
            {"batteryChargeLevel":{"status":"OK","value":64.0,"unit":"percentage","updatedAt":"2026-12-01T10:00:00Z"},
             "electricRange":{"status":"OK","value":250,"unit":"km"},
             "chargingStatus":{"status":"OK","value":"CHARGING"},
             "chargingType":{"status":"OK","value":"AC"},
             "chargingPower":{"status":"OK","value":11000,"unit":"watts"},
             "estimatedChargingTimeToTargetBatteryChargeLevel":{"status":"OK","value":95,"unit":"minutes"},
             "chargingCurrentLimit":{"status":"ERROR","code":"NOT_SUPPORTED","message":"Not supported"}}
        """.trimIndent()

        val energy = api.status("VIN1", electrified = true).energy!!

        assertEquals(64.0, energy.batteryChargeLevel)
        assertEquals(250.0, energy.electricRange)
        assertEquals("km", energy.rangeUnit)
        assertEquals("CHARGING", energy.chargingStatus)
        assertEquals(11000.0, energy.chargingPowerWatts)
        assertEquals(95.0, energy.minutesToTarget)
    }

    @Test
    fun sendsCommandAsPost() = runTest {
        responses["$base/VIN1/commands/lock"] = HttpStatusCode.OK to
            """{"data":{"vin":"VIN1","invokeStatus":"COMPLETED","message":""}}"""

        assertTrue(api.send("VIN1", VehicleCommand.LOCK).succeeded)
        assertEquals("$base/VIN1/commands/lock", requests.single().second)
        assertEquals(HttpMethod.Post, requests.single().first)
    }

    @Test
    fun errorStatusThrows() = runTest {
        responses[base] = HttpStatusCode.Unauthorized to "{}"
        val e = assertFailsWith<VolvoApiException> { api.vehicles() }
        assertEquals(401, e.status)
    }
}
