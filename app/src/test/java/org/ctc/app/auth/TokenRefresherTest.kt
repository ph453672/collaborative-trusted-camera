package org.ctc.app.auth

import com.google.gson.Gson
import org.ctc.app.context
import org.ctc.app.expiredToken
import org.ctc.app.json
import org.ctc.app.jwt
import org.ctc.app.keycloak
import org.ctc.app.tokenStorage
import org.ctc.app.validToken
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowSystemClock
import java.io.IOException
import java.time.Duration
import java.util.concurrent.Callable
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
class TokenRefresherTest {
    private val server = MockWebServer()
    private val storage = tokenStorage()
    private val refresher = TokenRefresher(storage, server.keycloak())
    private val auth = AuthManager(storage, server.keycloak(), refresher)
    private val renewed = jwt()

    @After
    fun stop() = server.shutdown()

    private fun answer() = json("""{"access_token":"$renewed","refresh_token":"next","expires_in":3600,"refresh_expires_in":7200}""")

    @Test
    fun `a valid token is used without a request`() {
        val token = validToken()
        storage.storeAccessToken(token)
        assertEquals(token.accessToken, refresher.usableToken())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `an expired token is renewed and stored`() {
        storage.storeAccessToken(expiredToken())
        server.enqueue(answer())
        assertEquals(renewed, refresher.usableToken())
        assertEquals("next", storage.getStoredAccessToken()!!.refreshToken)
        assertTrue(server.takeRequest().body.readUtf8().contains("grant_type=refresh_token"))
    }

    @Test
    fun `many requests at once lead to one renewal`() {
        storage.storeAccessToken(expiredToken())
        server.enqueue(answer().setBodyDelay(200, java.util.concurrent.TimeUnit.MILLISECONDS))
        val pool = Executors.newFixedThreadPool(8)
        val tokens = pool.invokeAll(List(8) { Callable { refresher.usableToken() } }).map { it.get() }
        pool.shutdown()
        assertEquals(setOf(renewed), tokens.toSet())
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `nobody is logged out because the server is off`() {
        storage.storeAccessToken(expiredToken())
        server.enqueue(json("<html>Bad Gateway</html>", 502))
        assertThrows(IOException::class.java) { refresher.usableToken() }
        assertTrue(auth.isLoggedIn())
    }

    @Test
    fun `nobody is logged out because the connection breaks`() {
        storage.storeAccessToken(expiredToken())
        repeat(3) { server.enqueue(answer().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START)) }
        assertThrows(IOException::class.java) { refresher.usableToken() }
        assertTrue(auth.isLoggedIn())
    }

    @Test
    fun `after a failure the login server gets a break`() {
        ShadowSystemClock.advanceBy(Duration.ofMinutes(1))
        storage.storeAccessToken(expiredToken())
        server.enqueue(json("{}", 503))
        repeat(5) { assertThrows(IOException::class.java) { refresher.usableToken() } }
        assertEquals(1, server.requestCount)

        ShadowSystemClock.advanceBy(Duration.ofSeconds(6))
        server.enqueue(answer())
        assertEquals(renewed, refresher.usableToken())
    }

    @Test
    fun `a login that is over ends`() {
        storage.storeAccessToken(expiredToken())
        server.enqueue(json("""{"error":"invalid_grant"}""", 400))
        assertNull(refresher.usableToken())
        assertFalse(auth.isLoggedIn())
        assertNull(auth.getCurrentUser())
    }

    @Test
    fun `a rejected token is only renewed if nobody else did`() {
        val current = validToken()
        storage.storeAccessToken(current)
        assertEquals(current.accessToken, refresher.replacementFor("older"))
        assertEquals(0, server.requestCount)

        server.enqueue(answer())
        assertEquals(renewed, refresher.replacementFor(current.accessToken!!))
    }

    @Test
    fun `a renewal does not bring back somebody who logged out`() {
        assertNull(refresher.usableToken())
        assertNull(refresher.replacementFor("old"))
        refresher.keepAlive()
        assertEquals(0, server.requestCount)
        assertNull(storage.getStoredAccessToken())
    }

    @Test
    fun `the token survives a restart of the app`() {
        val token = validToken()
        storage.storeAccessToken(token)
        val prefs = context.getSharedPreferences("test", android.content.Context.MODE_PRIVATE)
        assertEquals(token, SharedPreferencesTokenStorage(prefs, Gson()).getStoredAccessToken())
        storage.removeAccessToken()
        assertNull(SharedPreferencesTokenStorage(prefs, Gson()).getStoredAccessToken())
    }
}
