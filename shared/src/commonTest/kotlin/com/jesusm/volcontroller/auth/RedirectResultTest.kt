package com.jesusm.volcontroller.auth

import kotlin.test.Test
import kotlin.test.assertEquals

class RedirectResultTest {
    private val state = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"
    private val base = "com.jesusm.volcontroller://oauth2redirect"

    @Test
    fun codeWithMatchingState() {
        assertEquals(RedirectResult.Code("abc"), parseRedirect("$base?code=abc&state=$state", state))
    }

    @Test
    fun differentStateIsRejected() {
        assertEquals(RedirectResult.StateMismatch, parseRedirect("$base?code=abc&state=${state.dropLast(1)}B", state))
    }

    @Test
    fun anyStateIsRejectedWithoutPendingSignIn() {
        assertEquals(RedirectResult.StateMismatch, parseRedirect("$base?code=abc&state=$state", null))
    }

    @Test
    fun missingStateIsRejected() {
        assertEquals(RedirectResult.StateMismatch, parseRedirect("$base?code=abc", state))
    }

    @Test
    fun errorIsReportedOnlyWithMatchingState() {
        assertEquals(
            RedirectResult.Denied("access_denied", "User cancelled"),
            parseRedirect("$base?state=$state&error=access_denied&error_description=User+cancelled", state),
        )
        assertEquals(
            RedirectResult.StateMismatch,
            parseRedirect("$base?state=other&error=access_denied", state),
        )
    }

    @Test
    fun otherLinksAreNotOurs() {
        assertEquals(RedirectResult.Malformed, parseRedirect("https://example.com/?code=abc&state=$state", state))
        assertEquals(RedirectResult.Malformed, parseRedirect("com.jesusm.volcontroller://other?code=abc&state=$state", state))
        assertEquals(RedirectResult.Malformed, parseRedirect("$base?state=$state", state))
    }
}
