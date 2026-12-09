package com.jesusm.volcontroller

/**
 * Credentials and addresses of the app registered in the Volvo Cars developer portal.
 *
 * The client secret and API key are build-time values (see the README); never commit them.
 */
data class VolvoConfig(
    val clientId: String,
    val clientSecret: String,
    /** The `vcc-api-key` header value from the developer portal. */
    val apiKey: String,
    /** The https redirect registered with Volvo: the GitHub Pages page in this repository. */
    val redirectUri: String = DEFAULT_REDIRECT_URI,
    val scopes: List<String> = DEFAULT_SCOPES,
    val authBaseUrl: String = "https://volvoid.eu.volvocars.com",
    val apiBaseUrl: String = "https://api.volvocars.com",
) {
    companion object {
        const val DEFAULT_REDIRECT_URI = "https://jesusm.github.io/volvo-oauth-redirect/"

        /** Where the redirect page sends the result: see index.html. */
        const val APP_REDIRECT_URI = "com.jesusm.volcontroller://oauth2redirect"

        val DEFAULT_SCOPES = listOf(
            "openid",
            "conve:vehicle_relation",
            "conve:lock_status",
            "conve:lock",
            "conve:unlock",
            "conve:climatization_start_stop",
            "conve:odometer_status",
        )
    }
}
