package org.ctc.api

import org.ctc.api.security.ApiSecurity
import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.info.Contact
import io.swagger.v3.oas.models.info.Info
import io.swagger.v3.oas.models.security.OAuthFlow
import io.swagger.v3.oas.models.security.OAuthFlows
import io.swagger.v3.oas.models.security.SecurityScheme
import io.swagger.v3.oas.models.servers.Server
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class SpringDocConfiguration {
    @Value("\${app.api.url}")
    lateinit var apiUrl: String

    @Value("\${app.api.version}")
    lateinit var appApiVersion: String

    @Value("\${app.authUrl}")
    lateinit var authUrl: String


    @Bean
    fun apiInfo(): OpenAPI {
        return OpenAPI()
            .info(
                Info()
                    .title("Collaborative Trusted Camera API")
                    .description("API documentation of the Collaborative Trusted Camera (CTC)")
                    .contact(
                        Contact()
                            .name("CTC")
                            .email("ctc@example.org")
                    )
                    .version(appApiVersion),
            ).servers(
                listOf(
                    Server().apply {
                        url = apiUrl
                    },
                ),
            ).components(
                Components()
                    .addSecuritySchemes(
                        "cc_auth",
                        SecurityScheme()
                            .type(SecurityScheme.Type.OAUTH2)
                            .`in`(SecurityScheme.In.HEADER)
                            .bearerFormat("jwt")
                            .flows(
                                OAuthFlows().implicit(
                                    OAuthFlow().apply {
                                        authorizationUrl = "$authUrl/auth/realms/cc/protocol/openid-connect/auth"
                                        scopes = ApiSecurity.toSpringDocScopes()
                                    },
                                ),
                            ),
                    ),
            ).addSecurityItem(
                io.swagger.v3.oas.models.security.SecurityRequirement().addList("cc_auth")
            )
    }
}
