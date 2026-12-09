package com.jesusm.volcontroller.auth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PkceTest {
    @Test
    fun codeChallengeIsBase64UrlSha256() {
        // Checked with: printf %s VERIFIER | openssl dgst -sha256 -binary | base64 (then base64url, no padding).
        assertEquals(
            "bwWFMyPfdG9qreDhH2lmftFx_dFeLDalzcT1gb_j68g",
            codeChallenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r7wW1gFWFOEjXk"),
        )
    }

    @Test
    fun randomTokenIsBase64UrlOf32Bytes() {
        val token = randomToken()
        assertEquals(43, token.length)
        assertTrue(token.all { it.isLetterOrDigit() || it == '-' || it == '_' }, token)
        assertNotEquals(token, randomToken())
    }
}
