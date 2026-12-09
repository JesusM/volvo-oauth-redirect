package com.jesusm.volcontroller.auth

import com.jesusm.volcontroller.VolvoConfig
import io.ktor.http.Url

/** What the app link from the redirect page carried, after checking it against the pending sign-in. */
sealed interface RedirectResult {
    data class Code(val code: String) : RedirectResult

    /** Volvo ID refused or the user cancelled; [error] is the OAuth2 error code. */
    data class Denied(val error: String, val description: String?) : RedirectResult

    /** The state is missing or differs from the one this app stored: never exchange that code. */
    data object StateMismatch : RedirectResult

    /** Not a well-formed `com.jesusm.volcontroller://oauth2redirect` link. */
    data object Malformed : RedirectResult
}

/**
 * Parses the app link the redirect page opens and checks its `state` against [expectedState],
 * the value saved when the login page was opened. Without a pending sign-in, every link is a
 * [RedirectResult.StateMismatch], so a link opened by someone else is never acted on.
 */
fun parseRedirect(uri: String, expectedState: String?): RedirectResult {
    val expected = Url(VolvoConfig.APP_REDIRECT_URI)
    val url = runCatching { Url(uri) }.getOrNull() ?: return RedirectResult.Malformed
    if (url.protocol.name != expected.protocol.name || url.host != expected.host) {
        return RedirectResult.Malformed
    }
    val params = url.parameters
    val state = params["state"]
    if (expectedState == null || state == null || !constantTimeEquals(state, expectedState)) {
        return RedirectResult.StateMismatch
    }
    params["error"]?.let { return RedirectResult.Denied(it, params["error_description"]) }
    val code = params["code"]?.takeIf { it.isNotBlank() } ?: return RedirectResult.Malformed
    return RedirectResult.Code(code)
}

private fun constantTimeEquals(a: String, b: String): Boolean {
    if (a.length != b.length) return false
    var diff = 0
    for (i in a.indices) diff = diff or (a[i].code xor b[i].code)
    return diff == 0
}
