package com.jesusm.volcontroller.auth

import com.jesusm.volcontroller.VolvoConfig
import com.jesusm.volcontroller.data.KeyValueStore
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.http.URLBuilder
import io.ktor.http.parameters
import kotlin.io.encoding.Base64
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

sealed interface AuthState {
    data object SignedOut : AuthState
    data object SigningIn : AuthState
    data object SignedIn : AuthState
    data class Failed(val message: String) : AuthState
}

class NotSignedInException(message: String) : Exception(message)

/**
 * Volvo ID sign-in with the authorization code flow and PKCE.
 *
 * [startSignIn] saves a fresh `state` and code verifier before the login page opens, so they
 * survive the app being stopped while the browser is in front. [completeSignIn] accepts the
 * app link only if its `state` matches, and each saved `state` is used once.
 */
@OptIn(ExperimentalTime::class)
class AuthManager(
    private val config: VolvoConfig,
    private val store: KeyValueStore,
    private val httpClient: HttpClient,
    private val clock: Clock = Clock.System,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val refreshLock = Mutex()

    private val _state = MutableStateFlow(if (loadTokens() != null) AuthState.SignedIn else AuthState.SignedOut)
    val state: StateFlow<AuthState> = _state.asStateFlow()

    /** Saves a new pending sign-in and returns the Volvo ID login page to open in the browser. */
    fun startSignIn(): String {
        val pending = PendingSignIn(state = randomToken(), codeVerifier = randomToken())
        store.put(KEY_PENDING, json.encodeToString(PendingSignIn.serializer(), pending))
        _state.value = AuthState.SigningIn
        return URLBuilder("${config.authBaseUrl}/protocol/openid-connect/auth").apply {
            parameters.append("response_type", "code")
            parameters.append("client_id", config.clientId)
            parameters.append("redirect_uri", config.redirectUri)
            parameters.append("scope", config.scopes.joinToString(" "))
            parameters.append("state", pending.state)
            parameters.append("code_challenge", codeChallenge(pending.codeVerifier))
            parameters.append("code_challenge_method", "S256")
        }.buildString()
    }

    /** Handles the app link from the redirect page. Returns false for a link that is not ours. */
    suspend fun completeSignIn(redirectUri: String): Boolean {
        val pending = store.get(KEY_PENDING)?.let {
            runCatching { json.decodeFromString(PendingSignIn.serializer(), it) }.getOrNull()
        }
        when (val result = parseRedirect(redirectUri, pending?.state)) {
            RedirectResult.Malformed -> return false
            RedirectResult.StateMismatch -> {
                // Keep a pending sign-in: a stale or forged link must not cancel the real one.
                if (pending == null) _state.value = signedInOrOut()
                return true
            }
            is RedirectResult.Denied -> {
                store.remove(KEY_PENDING)
                _state.value = AuthState.Failed(result.description ?: result.error)
            }
            is RedirectResult.Code -> {
                store.remove(KEY_PENDING)
                _state.value = try {
                    val response = requestToken {
                        append("grant_type", "authorization_code")
                        append("code", result.code)
                        append("redirect_uri", config.redirectUri)
                        append("code_verifier", pending!!.codeVerifier)
                    }
                    saveTokens(response, previousRefreshToken = null)
                    AuthState.SignedIn
                } catch (e: Exception) {
                    AuthState.Failed("Sign-in failed: ${e.message}")
                }
            }
        }
        return true
    }

    /** The user came back from the browser without finishing: stop showing the sign-in as in progress. */
    fun cancelSignIn() {
        store.remove(KEY_PENDING)
        _state.value = signedInOrOut()
    }

    /** A valid access token, refreshed first when it expires within a minute. */
    suspend fun accessToken(): String = refreshLock.withLock {
        val tokens = loadTokens() ?: throw NotSignedInException("Not signed in")
        if (clock.now() < Instant.fromEpochSeconds(tokens.expiresAtEpochSeconds) - 60.seconds) {
            return tokens.accessToken
        }
        val refreshToken = tokens.refreshToken ?: run {
            signOut()
            throw NotSignedInException("Session expired")
        }
        try {
            val response = requestToken {
                append("grant_type", "refresh_token")
                append("refresh_token", refreshToken)
            }
            saveTokens(response, previousRefreshToken = refreshToken).accessToken
        } catch (e: TokenRequestException) {
            // Volvo ID turned the refresh token down: the user has to sign in again.
            signOut()
            throw NotSignedInException("Session expired: ${e.message}")
        }
    }

    fun signOut() {
        store.remove(KEY_TOKENS)
        store.remove(KEY_PENDING)
        _state.value = AuthState.SignedOut
    }

    private fun signedInOrOut() = if (loadTokens() != null) AuthState.SignedIn else AuthState.SignedOut

    private suspend fun requestToken(form: io.ktor.http.ParametersBuilder.() -> Unit): TokenResponse {
        val credentials = Base64.encode("${config.clientId}:${config.clientSecret}".encodeToByteArray())
        val response = httpClient.submitForm(
            url = "${config.authBaseUrl}/protocol/openid-connect/token",
            formParameters = parameters(form),
        ) {
            header(HttpHeaders.Authorization, "Basic $credentials")
        }
        if (response.status.value !in 200..299) {
            throw TokenRequestException("HTTP ${response.status.value}")
        }
        return json.decodeFromString(TokenResponse.serializer(), response.body<String>())
    }

    private fun saveTokens(response: TokenResponse, previousRefreshToken: String?): StoredTokens {
        val tokens = StoredTokens(
            accessToken = response.accessToken,
            // Volvo ID may not send a new refresh token on refresh: keep the one we have.
            refreshToken = response.refreshToken ?: previousRefreshToken,
            expiresAtEpochSeconds = clock.now().epochSeconds + response.expiresIn,
            issuer = config.authBaseUrl,
            clientId = config.clientId,
        )
        store.put(KEY_TOKENS, json.encodeToString(StoredTokens.serializer(), tokens))
        return tokens
    }

    /** Tokens from another Volvo ID service or client (such as the pre-2027 one) cannot be refreshed here. */
    private fun loadTokens(): StoredTokens? = store.get(KEY_TOKENS)?.let {
        runCatching { json.decodeFromString(StoredTokens.serializer(), it) }.getOrNull()
    }?.takeIf { it.issuer == config.authBaseUrl && it.clientId == config.clientId }

    private class TokenRequestException(message: String) : Exception(message)

    @Serializable
    private data class PendingSignIn(val state: String, val codeVerifier: String)

    @Serializable
    private data class StoredTokens(
        val accessToken: String,
        val refreshToken: String?,
        val expiresAtEpochSeconds: Long,
        val issuer: String? = null,
        val clientId: String? = null,
    )

    @Serializable
    private data class TokenResponse(
        @SerialName("access_token") val accessToken: String,
        @SerialName("refresh_token") val refreshToken: String? = null,
        @SerialName("expires_in") val expiresIn: Long = 1799,
    )

    private companion object {
        const val KEY_PENDING = "auth.pending"
        const val KEY_TOKENS = "auth.tokens"
    }
}
