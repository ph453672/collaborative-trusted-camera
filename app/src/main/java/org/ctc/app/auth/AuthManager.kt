package org.ctc.app.auth

import org.ctc.app.conf.IKeycloakRest
import org.ctc.app.conf.KeycloakConfig.clientId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AuthManager(
    private val tokenStorage: ITokenStorage,
    private val keycloakApi: IKeycloakRest,
    private val tokenRefresher: TokenRefresher
) {
    @Volatile
    private var parsed: Pair<String, Principal>? = null

    fun isLoggedIn(): Boolean =
        tokenStorage.getStoredAccessToken()?.let { TokenHelper.isUsable(it) || TokenHelper.isRenewable(it) } == true

    fun getCurrentUser(): Principal? {
        val accessToken = tokenStorage.getStoredAccessToken()?.accessToken?.takeIf { it.isNotBlank() } ?: return null
        parsed?.let { (token, principal) -> if (token == accessToken) return principal }
        return TokenHelper.parseJwtToken(accessToken).also { parsed = accessToken to it }
    }

    suspend fun logout() {
        try {
            tokenStorage.getStoredAccessToken()?.refreshToken?.let { keycloakApi.logout(clientId, it) }
        } finally {
            withContext(Dispatchers.IO) { tokenRefresher.forget() }
        }
    }
}
