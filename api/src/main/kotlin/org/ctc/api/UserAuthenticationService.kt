package org.ctc.api

import org.ctc.api.persistence.entity.UserEntity
import org.ctc.api.persistence.repository.UserRepository
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.stereotype.Service
import java.util.*

@Service
class UserAuthenticationService(
    private val userRepository: UserRepository
) {

    fun getUserId(): UUID? {
        val authentication = SecurityContextHolder.getContext().authentication
        val jwt = authentication?.principal as? Jwt
        return jwt?.getClaimAsString("sub")?.let { UUID.fromString(it) }
    }
}
