package org.ctc.app

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.view.View
import android.widget.Button
import com.google.gson.Gson
import org.ctc.app.api.CAApi
import org.ctc.app.auth.AuthManager
import org.ctc.app.auth.ITokenStorage
import org.ctc.shared.auth.Pkce
import org.ctc.app.auth.SharedPreferencesTokenStorage
import org.ctc.app.auth.TokenRefresher
import org.ctc.app.crypto.CryptoManager
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast
import java.net.URLDecoder

@RunWith(RobolectricTestRunner::class)
class LoginActivityTest {
    private val server = MockWebServer()
    private val storage by lazy { SharedPreferencesTokenStorage(prefs, Gson()) }
    private val prefs: SharedPreferences by lazy { context.getSharedPreferences("login", Context.MODE_PRIVATE) }
    private lateinit var login: ActivityController<LoginActivity>

    @Before
    fun open() {
        val keycloak = server.keycloak()
        startKoin {
            androidContext(context)
            modules(module {
                single { prefs }
                single<ITokenStorage> { storage }
                single { keycloak }
                single { TokenRefresher(get(), get()) }
                single { AuthManager(get(), get(), get()) }
                single { CryptoManager(get(), get(), server.api<CAApi>()) }
            })
        }
        login = Robolectric.buildActivity(LoginActivity::class.java).setup()
    }

    @After
    fun stop() {
        stopKoin()
        server.shutdown()
    }

    private val activity get() = login.get()
    private val button get() = activity.findViewById<Button>(R.id.login_button)

    private fun openBrowser(): Uri {
        button.performClick()
        return shadowOf(activity).nextStartedActivity.data!!
    }

    private fun answer(query: String) {
        login.newIntent(Intent(Intent.ACTION_VIEW, Uri.parse("cc://keycloakresponse?$query"))).resume()
    }

    private fun waitForToast() = waitUntil {
        ShadowLooper.idleMainLooper()
        ShadowToast.getTextOfLatestToast() != null
    }

    @Test
    fun `the login page gets a challenge, only the app knows the verifier`() {
        val url = openBrowser()
        assertEquals("S256", url.getQueryParameter("code_challenge_method"))
        val state = url.getQueryParameter("state")

        server.enqueue(json("""{"access_token":"${jwt()}","refresh_token":"r","expires_in":3600,"refresh_expires_in":7200}"""))
        answer("state=$state&code=abc")
        waitUntil {
            ShadowLooper.idleMainLooper()
            storage.getStoredAccessToken() != null
        }
        val form = server.takeRequest().body.readUtf8().split('&').associate {
            val (name, value) = it.split('=')
            name to URLDecoder.decode(value, "UTF-8")
        }
        assertEquals("abc", form["code"])
        assertEquals(url.getQueryParameter("code_challenge"), Pkce.challenge(form.getValue("code_verifier")))
        waitUntil {
            ShadowLooper.idleMainLooper()
            shadowOf(activity).peekNextStartedActivity() != null
        }
        assertEquals(MainActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
    }

    @Test
    fun `without a browser there is a message instead of a crash`() {
        shadowOf(activity.application).checkActivities(true)
        button.performClick()
        assertEquals(activity.getString(R.string.login_no_browser), ShadowToast.getTextOfLatestToast())
        assertEquals(View.VISIBLE, button.visibility)
    }

    @Test
    fun `coming back without a login offers the button again`() {
        openBrowser()
        login.pause().stop().restart().start().resume()
        assertEquals(View.VISIBLE, button.visibility)
    }

    @Test
    fun `an answer to a login nobody started is ignored`() {
        answer("state=forged&code=evil")
        openBrowser()
        answer("state=forged&code=evil")
        answer("code=evil")
        ShadowLooper.idleMainLooper()
        assertEquals(0, server.requestCount)
        assertNull(storage.getStoredAccessToken())
        assertEquals(activity.getString(R.string.login_unexpected), ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `a rejected login shows the reason and can be repeated`() {
        val state = openBrowser().getQueryParameter("state")
        answer("state=$state&error=access_denied&error_description=Not%20today")
        assertEquals("Not today", ShadowToast.getTextOfLatestToast())
        assertEquals(View.VISIBLE, button.visibility)
        assertNotNull(openBrowser())
    }

    @Test
    fun `a failed exchange keeps the page open`() {
        val state = openBrowser().getQueryParameter("state")
        server.enqueue(json("""{"error":"invalid_grant"}""", 400))
        answer("state=$state&code=old")
        waitForToast()
        assertFalse(activity.isFinishing)
        assertEquals(View.VISIBLE, button.visibility)
        assertTrue(ShadowToast.getTextOfLatestToast().contains("400"))
    }

    @Test
    fun `a code is used once, also if the page is created again`() {
        val state = openBrowser().getQueryParameter("state")
        server.enqueue(json("{}", 503))
        answer("state=$state&code=abc")
        waitForToast()
        login.recreate()
        answer("state=$state&code=abc")
        ShadowLooper.idleMainLooper()
        assertEquals(1, server.requestCount)
    }
}
