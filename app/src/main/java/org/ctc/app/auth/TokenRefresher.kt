package org.ctc.app.auth

import android.os.SystemClock
import android.util.Log
import androidx.annotation.WorkerThread
import org.ctc.app.conf.IKeycloakRest
import org.ctc.app.conf.KeycloakConfig.clientId
import org.ctc.app.conf.KeycloakToken
import org.json.JSONObject
import retrofit2.Response
import java.io.IOException

@WorkerThread
class TokenRefresher(
    private val storage: ITokenStorage,
    private val api: IKeycloakRest
) {
    private var failedAt: Long? = null

    fun store(token: KeycloakToken) = storage.storeAccessToken(TokenHelper.received(token))

    @Synchronized
    fun forget() = storage.removeAccessToken()

    @Synchronized
    fun usableToken(): String? {
        val token = storage.getStoredAccessToken() ?: return null
        return if (TokenHelper.isUsable(token)) token.accessToken else renew(token)
    }

    @Synchronized
    fun replacementFor(rejected: String): String? {
        val token = storage.getStoredAccessToken() ?: return null
        return if (token.accessToken != rejected) token.accessToken else renew(token)
    }

    @Synchronized
    fun keepAlive() {
        storage.getStoredAccessToken()?.let(::renew)
    }

    private fun renew(token: KeycloakToken): String? {
        val refreshToken = token.refreshToken ?: return end("no refresh token")
        failedAt?.let { if (SystemClock.elapsedRealtime() - it < RETRY_MS) throw IOException("Login server not reachable") }
        failedAt = null
        try {
            val response = api.refreshAccessToken(refreshToken, clientId).execute()
            val renewed = response.body()
            if (renewed?.accessToken != null) {
                store(renewed)
                return renewed.accessToken
            }
            if (response.isLoginOver()) return end("rejected by the login server")
            throw IOException("Login server response: ${response.code()}")
        } catch (e: IOException) {
            failedAt = SystemClock.elapsedRealtime()
            throw e
        }
    }

    private fun Response<*>.isLoginOver(): Boolean =
        runCatching { JSONObject(errorBody()!!.string()).getString("error") }.getOrNull() == "invalid_grant"

    private fun end(reason: String): String? {
        Log.w(TAG, "Login is over: $reason")
        storage.removeAccessToken()
        return null
    }

    private companion object {
        const val TAG = "TokenRefresher"
        const val RETRY_MS = 5_000L
    }
}
