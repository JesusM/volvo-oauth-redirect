package com.jesusm.volcontroller.auth

import kotlin.io.encoding.Base64

internal expect fun secureRandomBytes(size: Int): ByteArray

internal expect fun sha256(input: ByteArray): ByteArray

private val base64Url = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)

/** 32 random bytes as base64url: 43 characters, as RFC 7636 recommends. */
internal fun randomToken(): String = base64Url.encode(secureRandomBytes(32))

/** The S256 code challenge for [verifier] (RFC 7636, section 4.2). */
internal fun codeChallenge(verifier: String): String =
    base64Url.encode(sha256(verifier.encodeToByteArray()))
