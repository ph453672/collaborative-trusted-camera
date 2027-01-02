package org.ctc.app.auth

import org.ctc.app.conf.KeycloakToken
import org.ctc.app.jwt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class TokenHelperTest {
    private val received = TokenHelper.received(
        KeycloakToken(accessToken = "a", refreshToken = "r", expiresIn = 3_600, refreshExpiresIn = 7_200), now = 1_000_000
    )

    @Test
    fun `remembers until when a token is valid`() {
        assertEquals(4_600_000L, received.expiresAt)
        assertEquals(8_200_000L, received.refreshExpiresAt)
    }

    @Test
    fun `renews shortly before the end`() {
        assertTrue(TokenHelper.isUsable(received, now = 4_569_999))
        assertFalse(TokenHelper.isUsable(received, now = 4_570_000))
    }

    @Test
    fun `a login lasts as long as its refresh token`() {
        assertTrue(TokenHelper.isRenewable(received, now = 8_199_999))
        assertFalse(TokenHelper.isRenewable(received, now = 8_200_000))
        assertFalse(TokenHelper.isRenewable(received.copy(refreshToken = null), now = 0))
    }

    @Test
    fun `a token of an older version of the app is renewed instead of logging out`() {
        val old = KeycloakToken(accessToken = "a", refreshToken = "r", expiresIn = 3_600)
        assertFalse(TokenHelper.isUsable(old))
        assertTrue(TokenHelper.isRenewable(old))
    }

    @Test
    fun `reads the user from the token`() {
        val user = UUID.randomUUID()
        val principal = TokenHelper.parseJwtToken(jwt(user, ""","email":"a@example.org","given_name":"Zoë","family_name":"Test""""))
        assertEquals(Principal(user, "a@example.org", "Zoë", "Test"), principal)
        assertNull(TokenHelper.parseJwtToken(jwt(user)).name)
    }
}
