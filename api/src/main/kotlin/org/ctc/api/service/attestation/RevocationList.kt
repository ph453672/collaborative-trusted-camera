package org.ctc.api.service.attestation

import com.fasterxml.jackson.databind.ObjectMapper
import org.ctc.shared.attestation.AttestationException
import org.springframework.stereotype.Component
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse.BodyHandlers
import java.security.cert.X509Certificate
import java.time.Duration
import java.time.Instant

@Component
class RevocationList {
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
    private var serials: Set<String> = emptySet()
    private var loadedAt: Instant = Instant.EPOCH

    @Synchronized
    fun contains(certificate: X509Certificate): Boolean {
        if (loadedAt.isBefore(Instant.now().minus(Duration.ofDays(1)))) load()
        return certificate.serialNumber.toString(16) in serials
    }

    private fun load() {
        try {
            val request = HttpRequest.newBuilder(URI(URL)).timeout(Duration.ofSeconds(20)).build()
            val response = http.send(request, BodyHandlers.ofString())
            check(response.statusCode() == 200) { "HTTP ${response.statusCode()}" }
            serials = ObjectMapper().readTree(response.body()).get("entries").fieldNames().asSequence().toSet()
            loadedAt = Instant.now()
        } catch (e: Exception) {
            if (serials.isEmpty()) throw AttestationException("Google's revocation list is not reachable", e)
            println("Revocation list not updated, using the one from $loadedAt: ${e.message}")
        }
    }

    private companion object {
        const val URL = "https://android.googleapis.com/attestation/status"
    }
}
