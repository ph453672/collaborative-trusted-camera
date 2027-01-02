package org.ctc.api.error.exceptions

open class DomainException(val code: Int, override val message: String) : RuntimeException(message)

class NotAuthenticatedException : DomainException(1,"Not authenticated")
class NotAuthorizedException : DomainException(2, "Not allowed to do this")