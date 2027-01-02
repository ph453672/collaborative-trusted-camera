package org.ctc.api.service.attestation

import org.ctc.shared.attestation.DeviceAttestation
import org.ctc.shared.attestation.KeyAttestationVerifier
import org.springframework.beans.factory.annotation.Value
import org.springframework.core.io.ClassPathResource
import org.springframework.stereotype.Service
import java.io.File
import java.io.InputStream
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.HexFormat

@Service
class AttestationService(
    private val revocationList: RevocationList,
    @Value("\${app.attestation.packageName}") packageName: String,
    @Value("\${app.attestation.signatureDigest}") signatureDigest: String,
    @Value("\${app.attestation.testRoot}") testRoot: String,
    @Value("\${app.attestation.allowUnlocked}") allowUnlocked: Boolean,
    @Value("\${app.attestation.allowUnattested}") private val allowUnattested: Boolean
) {
    private val verifier = KeyAttestationVerifier(
        roots = ClassPathResource("attestation/google-roots.pem").inputStream.use(::certificates) + testRoots(testRoot),
        packageName = packageName,
        signatureDigest = HexFormat.of().parseHex(signatureDigest),
        allowUnlocked = allowUnlocked
    )

    init {
        if (allowUnlocked) println("WARNING: Phones with an unlocked bootloader are accepted")
        if (allowUnattested) println("WARNING: Phones without key attestation are accepted")
    }

    fun verify(chain: List<X509Certificate>, challenge: ByteArray): DeviceAttestation =
        if (allowUnattested && chain.size == 1) DeviceAttestation("none", null, deviceLocked = false, verifiedBoot = false)
        else verifier.verify(chain, challenge, isRevoked = revocationList::contains)

    private fun testRoots(path: String): List<X509Certificate> {
        if (path.isBlank()) return emptyList()
        println("WARNING: Extra root for simulated phones active: $path")
        return File(path).inputStream().use(::certificates)
    }

    private fun certificates(input: InputStream): List<X509Certificate> =
        CertificateFactory.getInstance("X.509").generateCertificates(input).map { it as X509Certificate }
}
