package org.ctc.shared.auth

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PkceTest {
    @Test
    fun `challenge matches the example of RFC 7636`() {
        assertEquals(
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            Pkce.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk")
        )
    }

    @Test
    fun `verifiers are random and long enough`() {
        val verifier = Pkce.newVerifier()
        assertTrue(Regex("[A-Za-z0-9_-]{43,128}").matches(verifier))
        assertNotEquals(verifier, Pkce.newVerifier())
    }
}
