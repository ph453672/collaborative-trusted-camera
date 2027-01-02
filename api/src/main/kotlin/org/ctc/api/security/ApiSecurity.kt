package org.ctc.api.security

import io.swagger.v3.oas.models.security.Scopes

object ApiScopes {
    const val ADMIN = "admin"
    const val USER = "user"
}

object ApiSecurity {
    fun toSpringDocScopes(): Scopes {
        return Scopes().apply {
            put(ApiScopes.ADMIN, ApiScopes.ADMIN)
            put(ApiScopes.USER, ApiScopes.USER)
        }
    }
}
