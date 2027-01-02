package org.ctc.app.auth

import android.content.SharedPreferences
import androidx.core.content.edit
import com.google.gson.Gson
import org.ctc.app.conf.KeycloakToken

interface ITokenStorage {
    fun getStoredAccessToken(): KeycloakToken?
    fun storeAccessToken(token: KeycloakToken)
    fun removeAccessToken()
}

class SharedPreferencesTokenStorage(private val prefs: SharedPreferences, private val gson: Gson) : ITokenStorage {
    private var loaded = false
    private var token: KeycloakToken? = null

    @Synchronized
    override fun getStoredAccessToken(): KeycloakToken? {
        if (!loaded) {
            token = prefs.getString(KEY, null)?.let { gson.fromJson(it, KeycloakToken::class.java) }
            loaded = true
        }
        return token
    }

    @Synchronized
    override fun storeAccessToken(token: KeycloakToken) {
        this.token = token
        loaded = true
        prefs.edit { putString(KEY, gson.toJson(token)) }
    }

    @Synchronized
    override fun removeAccessToken() {
        token = null
        loaded = true
        prefs.edit { remove(KEY) }
    }

    private companion object {
        const val KEY = "cc_access_token"
    }
}
