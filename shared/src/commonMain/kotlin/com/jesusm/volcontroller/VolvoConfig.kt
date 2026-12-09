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
    /** The Volvo ID realm (Keycloak). The old volvoid.eu.volvocars.com service stops on 31 January 2027. */
    val authBaseUrl: String = "https://auth.volvocars.com/realms/volvocars",
    val apiBaseUrl: String = "https://api.volvocars.com",
) {
    companion object {
        const val DEFAULT_REDIRECT_URI = "https://jesusm.github.io/volvo-oauth-redirect/"

        /** Where the redirect page sends the result: see index.html. */
        const val APP_REDIRECT_URI = "com.jesusm.volcontroller://oauth2redirect"

        val DEFAULT_SCOPES = listOf(
            "openid",
            "conve:vehicle_relation",
            "conve:commands",
            "conve:command_accessibility",
            "conve:doors_status",
            "conve:lock_status",
            "conve:windows_status",
            "conve:odometer_status",
            "conve:fuel_status",
            "conve:battery_charge_level",
            "conve:trip_statistics",
            "conve:lock",
            "conve:unlock",
            "conve:climatization_start_stop",
            "conve:honk_flash",
            "energy:state:read",
            "energy:capability:read",
        )
    }
}
