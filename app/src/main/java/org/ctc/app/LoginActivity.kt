package org.ctc.app

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import org.ctc.app.auth.AuthManager
import org.ctc.shared.auth.Pkce
import org.ctc.app.auth.TokenRefresher
import org.ctc.app.conf.IKeycloakRest
import org.ctc.app.conf.KeycloakConfig.authenticationCodeUrl
import org.ctc.app.conf.KeycloakConfig.clientId
import org.ctc.app.conf.KeycloakConfig.redirectUri
import org.ctc.app.crypto.CryptoManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject

class LoginActivity : AppCompatActivity() {
    private val api by inject<IKeycloakRest>()
    private val tokenRefresher by inject<TokenRefresher>()
    private val authManager by inject<AuthManager>()
    private val cryptoManager by inject<CryptoManager>()
    private val prefs by inject<SharedPreferences>()

    private lateinit var loginButton: Button
    private lateinit var loginText: TextView
    private var loggingIn = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)
        loginButton = findViewById(R.id.login_button)
        loginText = findViewById(R.id.login_text)
        loginButton.setOnClickListener { openBrowser() }
        render()
        if (savedInstanceState == null) intent.data?.let(::handleResponse)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.data?.let(::handleResponse)
    }

    private fun render() {
        loginText.isVisible = loggingIn
        loginButton.isVisible = !loggingIn
    }

    private fun openBrowser() {
        val verifier = Pkce.newVerifier()
        val state = Pkce.newVerifier()
        prefs.edit {
            putString(PREF_VERIFIER, verifier)
            putString(PREF_STATE, state)
        }
        val url = authenticationCodeUrl.toUri().buildUpon()
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("redirect_uri", redirectUri)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("state", state)
            .appendQueryParameter("code_challenge", Pkce.challenge(verifier))
            .appendQueryParameter("code_challenge_method", "S256")
            .build()
        try {
            startActivity(Intent(Intent.ACTION_VIEW, url))
        } catch (_: ActivityNotFoundException) {
            showMessage(getString(R.string.login_no_browser))
        }
    }

    private fun handleResponse(uri: Uri) {
        if (!uri.toString().startsWith(redirectUri)) return
        val verifier = prefs.getString(PREF_VERIFIER, null)
        val state = prefs.getString(PREF_STATE, null)
        val code = uri.getQueryParameter("code")
        when {
            verifier == null || state == null || uri.getQueryParameter("state") != state ->
                showMessage(getString(R.string.login_unexpected))
            code == null -> showMessage(uri.getQueryParameter("error_description") ?: getString(R.string.login_cancelled))
            else -> logIn(code, verifier)
        }
    }

    private fun logIn(code: String, verifier: String) {
        prefs.edit {
            remove(PREF_VERIFIER)
            remove(PREF_STATE)
        }
        loggingIn = true
        render()
        lifecycleScope.launch {
            try {
                val token = api.grantNewAccessToken(code, clientId, redirectUri, verifier)
                withContext(Dispatchers.IO) {
                    tokenRefresher.store(token)
                    cryptoManager.deleteKeyOfOtherUser(authManager.getCurrentUser()?.userId)
                }
                startActivity(
                    Intent(this@LoginActivity, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Login failed", e)
                loggingIn = false
                render()
                showMessage(getString(R.string.login_failed, e.message))
            }
        }
    }

    private fun showMessage(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private companion object {
        const val TAG = "LoginActivity"
        const val PREF_VERIFIER = "login_verifier"
        const val PREF_STATE = "login_state"
    }
}
