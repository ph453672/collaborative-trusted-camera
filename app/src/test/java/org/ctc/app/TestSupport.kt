package org.ctc.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.gson.Gson
import org.ctc.app.auth.SharedPreferencesTokenStorage
import org.ctc.app.conf.IKeycloakRest
import org.ctc.app.conf.KeycloakToken
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.Base64
import java.util.UUID

val context: Context get() = ApplicationProvider.getApplicationContext()

fun tokenStorage(name: String = "test") =
    SharedPreferencesTokenStorage(context.getSharedPreferences(name, Context.MODE_PRIVATE), Gson())

fun jwt(user: UUID = UUID.randomUUID(), claims: String = ""): String {
    val body = """{"sub":"$user"$claims}"""
    return "e30." + Base64.getUrlEncoder().withoutPadding().encodeToString(body.toByteArray()) + ".x"
}

fun validToken(access: String = jwt()) = KeycloakToken(
    accessToken = access,
    refreshToken = "refresh",
    expiresAt = System.currentTimeMillis() + 3_600_000,
    refreshExpiresAt = System.currentTimeMillis() + 86_400_000
)

fun expiredToken(access: String = jwt()) = validToken(access).copy(expiresAt = System.currentTimeMillis() - 1)

inline fun <reified T> MockWebServer.api(): T = Retrofit.Builder()
    .baseUrl(url("/"))
    .addConverterFactory(GsonConverterFactory.create())
    .build()
    .create(T::class.java)

fun MockWebServer.keycloak(): IKeycloakRest = api()

fun json(body: String, status: Int = 200): MockResponse =
    MockResponse().setResponseCode(status).setHeader("Content-Type", "application/json").setBody(body)

fun waitUntil(seconds: Long = 5, condition: () -> Boolean) {
    val deadline = System.nanoTime() + seconds * 1_000_000_000
    while (!condition()) {
        check(System.nanoTime() < deadline) { "Did not happen within $seconds s" }
        Thread.sleep(10)
    }
}
