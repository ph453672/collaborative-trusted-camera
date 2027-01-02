package org.ctc.api.error.exceptions

open class PublicKeyException(code: Int, message: String) : DomainException(code, message)

class InvalidPublicKeyException : PublicKeyException(201, "Invalid public key")
class ChallengeNotFoundException : PublicKeyException(202, "Challenge not found")
class ChallengeExpiredException : PublicKeyException(203, "Challenge expired")
class SignatureInvalidException : PublicKeyException(204, "Invalid signature")
class DeviceNotTrustedException(reason: String) : PublicKeyException(206, reason)
class PublicKeyNotFoundException : PublicKeyException(205, "No public key registered")
