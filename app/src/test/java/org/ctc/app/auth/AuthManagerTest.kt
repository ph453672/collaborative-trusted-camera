package org.ctc.app.auth

import org.ctc.app.json
import org.ctc.app.jwt
import org.ctc.app.keycloak
import org.ctc.app.tokenStorage
import org.ctc.app.validToken
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class AuthManagerTest {
    private val server = MockWebServer()
    private val storage = tokenStorage()
    private val auth = AuthManager(storage, server.keycloak(), TokenRefresher(storage, server.keycloak()))

    @After
    fun stop() = server.shutdown()

    @Test
    fun `the user belongs to the current token`() {
        val (first, second) = List(2) { UUID.randomUUID() }
        storage.storeAccessToken(validToken(jwt(first)))
        assertEquals(first, auth.getCurrentUser()?.userId)
        storage.storeAccessToken(validToken(jwt(second)))
        assertEquals(second, auth.getCurrentUser()?.userId)
        storage.removeAccessToken()
        assertNull(auth.getCurrentUser())
    }

    @Test
    fun `a logout tells the server`() {
        storage.storeAccessToken(validToken())
        server.enqueue(MockResponse().setResponseCode(204))
        runBlocking { auth.logout() }
        assertTrue(server.takeRequest().body.readUtf8().contains("refresh_token=refresh"))
        assertFalse(auth.isLoggedIn())
    }

    @Test
    fun `a logout also works while the server is off`() {
        storage.storeAccessToken(validToken())
        server.enqueue(json("{}", 502))
        assertTrue(runCatching { runBlocking { auth.logout() } }.isFailure)
        assertFalse(auth.isLoggedIn())
    }
}
