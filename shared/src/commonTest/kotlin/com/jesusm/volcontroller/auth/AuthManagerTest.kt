package com.jesusm.volcontroller.auth

import com.jesusm.volcontroller.VolvoConfig
import com.jesusm.volcontroller.data.InMemoryKeyValueStore
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import io.ktor.http.parseQueryString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalTime::class)
class AuthManagerTest {
    private val config = VolvoConfig(clientId = "client", clientSecret = "secret", apiKey = "key")
    private val store = InMemoryKeyValueStore()
    private val clock = FakeClock()
    private val tokenRequests = mutableListOf<Map<String, String>>()
    private var tokenResponse: MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = {
        respondJson("""{"access_token":"access-1","refresh_token":"refresh-1","expires_in":1800}""")
    }

    private val client = HttpClient(MockEngine { request ->
        assertEquals("https://auth.volvocars.com/realms/volvocars/protocol/openid-connect/token", request.url.toString())
        assertEquals("Basic Y2xpZW50OnNlY3JldA==", request.headers[HttpHeaders.Authorization])
        val body = (request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
        tokenRequests += parseQueryString(body).entries().associate { it.key to it.value.single() }
        tokenResponse(request)
    })

    private fun manager() = AuthManager(config, store, client, clock)

    private fun appLink(state: String, extra: String = "code=the-code") =
        "com.jesusm.volcontroller://oauth2redirect?$extra&state=$state"

    @Test
    fun loginPageCarriesStateAndPkceChallenge() {
        val url = Url(manager().startSignIn())
        assertEquals("auth.volvocars.com", url.host)
        assertEquals("/realms/volvocars/protocol/openid-connect/auth", url.encodedPath)
        val params = url.parameters
        assertTrue("conve:doors_status" in params["scope"]!!.split(" "))
        assertEquals("code", params["response_type"])
        assertEquals("client", params["client_id"])
        assertEquals(VolvoConfig.DEFAULT_REDIRECT_URI, params["redirect_uri"])
        assertEquals("S256", params["code_challenge_method"])
        assertEquals(43, params["state"]!!.length)
        assertEquals(43, params["code_challenge"]!!.length)
    }

    @Test
    fun matchingStateExchangesCodeWithVerifier() = runTest {
        val auth = manager()
        val url = Url(auth.startSignIn())
        assertEquals(AuthState.SigningIn, auth.state.value)

        assertTrue(auth.completeSignIn(appLink(url.parameters["state"]!!)))

        assertEquals(AuthState.SignedIn, auth.state.value)
        val request = tokenRequests.single()
        assertEquals("authorization_code", request["grant_type"])
        assertEquals("the-code", request["code"])
        assertEquals(url.parameters["code_challenge"], codeChallenge(request["code_verifier"]!!))
        assertEquals("access-1", auth.accessToken())
    }

    @Test
    fun forgedStateIsIgnoredAndKeepsPendingSignIn() = runTest {
        val auth = manager()
        val state = Url(auth.startSignIn()).parameters["state"]!!

        assertTrue(auth.completeSignIn(appLink("x".repeat(43))))
        assertEquals(AuthState.SigningIn, auth.state.value)
        assertTrue(tokenRequests.isEmpty())

        auth.completeSignIn(appLink(state))
        assertEquals(AuthState.SignedIn, auth.state.value)
    }

    @Test
    fun stateIsUsedOnce() = runTest {
        val auth = manager()
        val state = Url(auth.startSignIn()).parameters["state"]!!
        auth.completeSignIn(appLink(state))
        auth.completeSignIn(appLink(state, "code=replayed"))
        assertEquals(1, tokenRequests.size)
    }

    @Test
    fun deniedSignInIsReported() = runTest {
        val auth = manager()
        val state = Url(auth.startSignIn()).parameters["state"]!!
        auth.completeSignIn(appLink(state, "error=access_denied&error_description=User+cancelled"))
        assertEquals(AuthState.Failed("User cancelled"), auth.state.value)
    }

    @Test
    fun tokensSurviveRestart() = runTest {
        val auth = manager()
        auth.completeSignIn(appLink(Url(auth.startSignIn()).parameters["state"]!!))
        assertEquals(AuthState.SignedIn, manager().state.value)
    }

    @Test
    fun expiringTokenIsRefreshedAndKeepsRefreshToken() = runTest {
        val auth = manager()
        auth.completeSignIn(appLink(Url(auth.startSignIn()).parameters["state"]!!))

        clock.advance(29.minutes + 30.seconds)
        tokenResponse = { respondJson("""{"access_token":"access-2","expires_in":1800}""") }
        assertEquals("access-2", auth.accessToken())
        assertEquals("refresh_token", tokenRequests.last()["grant_type"])
        assertEquals("refresh-1", tokenRequests.last()["refresh_token"])

        clock.advance(30.minutes)
        tokenResponse = { respondJson("""{"access_token":"access-3","expires_in":1800}""") }
        assertEquals("access-3", auth.accessToken())
        assertEquals("refresh-1", tokenRequests.last()["refresh_token"])
    }

    @Test
    fun rejectedRefreshSignsOut() = runTest {
        val auth = manager()
        auth.completeSignIn(appLink(Url(auth.startSignIn()).parameters["state"]!!))
        clock.advance(31.minutes)
        tokenResponse = { respond("""{"error":"invalid_grant"}""", HttpStatusCode.BadRequest) }

        assertFailsWith<NotSignedInException> { auth.accessToken() }
        assertIs<AuthState.SignedOut>(auth.state.value)
    }

    @Test
    fun tokensFromAnotherVolvoIdServiceAreDropped() = runTest {
        val auth = manager()
        auth.completeSignIn(appLink(Url(auth.startSignIn()).parameters["state"]!!))
        assertEquals(AuthState.SignedIn, auth.state.value)

        val moved = AuthManager(config.copy(authBaseUrl = "https://elsewhere.example/realm"), store, client, clock)
        assertEquals(AuthState.SignedOut, moved.state.value)
        assertFailsWith<NotSignedInException> { moved.accessToken() }
    }

    private fun MockRequestHandleScope.respondJson(body: String) =
        respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))

    private class FakeClock : Clock {
        private var now = Instant.fromEpochSeconds(1_800_000_000)
        override fun now(): Instant = now
        fun advance(by: Duration) { now += by }
    }
}
