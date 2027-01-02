package org.ctc.app.conf

import org.ctc.shared.constants.SystemConstants.BASE_URL

object KeycloakConfig {
    const val clientId = "cc"
    const val baseUrl = "$BASE_URL/auth/realms/cc/protocol/openid-connect"
    const val authenticationCodeUrl = "$baseUrl/auth"
    const val redirectUri = "cc://keycloakresponse"
}
