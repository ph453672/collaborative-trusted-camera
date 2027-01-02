package org.ctc.app.auth

import com.google.gson.Gson
import com.google.gson.JsonObject
import org.ctc.app.conf.KeycloakToken
import java.util.Base64
import java.util.UUID

object TokenHelper {
    private const val MARGIN_MS = 30_000L

    fun received(token: KeycloakToken, now: Long = System.currentTimeMillis()): KeycloakToken = token.copy(
        expiresAt = token.expiresIn?.let { now + it * 1_000 },
        refreshExpiresAt = token.refreshExpiresIn?.let { now + it * 1_000 }
    )

    fun isUsable(token: KeycloakToken, now: Long = System.currentTimeMillis()): Boolean =
        !token.accessToken.isNullOrBlank() && token.expiresAt != null && now < token.expiresAt - MARGIN_MS

    fun isRenewable(token: KeycloakToken, now: Long = System.currentTimeMillis()): Boolean =
        !token.refreshToken.isNullOrBlank() && (token.refreshExpiresAt == null || now < token.refreshExpiresAt)

    fun parseJwtToken(jwtToken: String): Principal {
        val body = String(Base64.getUrlDecoder().decode(jwtToken.split(".")[1]))
        val json = Gson().fromJson(body, JsonObject::class.java)
        return Principal(
            userId = json.get("sub")?.asString?.let { runCatching { UUID.fromString(it) }.getOrNull() },
            email = json.get("email")?.asString,
            name = json.get("given_name")?.asString,
            surname = json.get("family_name")?.asString
        )
    }
}

data class Principal(
    val userId: UUID? = null,
    val email: String? = null,
    val name: String? = null,
    val surname: String? = null
)
