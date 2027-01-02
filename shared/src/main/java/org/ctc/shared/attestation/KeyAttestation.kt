package org.ctc.shared.attestation

import org.bouncycastle.asn1.ASN1Boolean
import org.bouncycastle.asn1.ASN1Encodable
import org.bouncycastle.asn1.ASN1Enumerated
import org.bouncycastle.asn1.ASN1Integer
import org.bouncycastle.asn1.ASN1OctetString
import org.bouncycastle.asn1.ASN1Primitive
import org.bouncycastle.asn1.ASN1Sequence
import org.bouncycastle.asn1.ASN1Set
import org.bouncycastle.asn1.ASN1TaggedObject
import java.security.cert.X509Certificate
import java.time.Instant
import java.util.Date

class AttestationException(override val message: String, cause: Throwable? = null) : Exception(message, cause)

data class DeviceAttestation(
    val securityLevel: String,
    val osPatchLevel: Int?,
    val deviceLocked: Boolean,
    val verifiedBoot: Boolean
)

class KeyAttestationVerifier(
    private val roots: List<X509Certificate>,
    private val packageName: String,
    private val signatureDigest: ByteArray,
    private val allowUnlocked: Boolean = false
) {
    fun verify(
        chain: List<X509Certificate>,
        challenge: ByteArray,
        at: Instant = Instant.now(),
        isRevoked: (X509Certificate) -> Boolean = { false }
    ): DeviceAttestation {
        verifyChain(chain, at, isRevoked)

        val description = try {
            parse(chain.first())
        } catch (e: Exception) {
            throw AttestationException("Device attestation is unreadable", e)
        }

        require(description.challenge.contentEquals(challenge), "Attestation does not belong to this login")
        require(description.securityLevel >= 1, "Key is not in secure hardware")
        require(description.generatedOnDevice, "Key was not generated on the device")
        val verifiedBoot = description.verifiedBootState == 0
        if (!allowUnlocked) {
            require(description.deviceLocked, "Bootloader is unlocked")
            require(verifiedBoot, "Verified Boot is not active")
        }
        require(packageName in description.packages, "Key belongs to another app")
        require(description.digests.any { it.contentEquals(signatureDigest) }, "App is not the original build")

        return DeviceAttestation(
            if (description.securityLevel == 2) "strongbox" else "tee",
            description.osPatchLevel,
            description.deviceLocked,
            verifiedBoot
        )
    }

    private fun verifyChain(chain: List<X509Certificate>, at: Instant, isRevoked: (X509Certificate) -> Boolean) {
        require(chain.size in 2..10, "Device attestation is incomplete")

        val root = roots.firstOrNull { it.publicKey == chain.last().publicKey }
            ?: roots.firstOrNull { signedBy(chain.last(), it) }
        require(root != null, "Attestation is not from Google")
        val signed = chain.zipWithNext().all { (certificate, issuer) -> signedBy(certificate, issuer) }
        require(signed, "Device attestation is forged")

        // An attested key could sign another certificate with made-up claims, so only the leaf may carry them.
        require(chain.drop(1).none { it.getExtensionValue(OID) != null }, "Device attestation is forged")

        val issuers = chain.drop(1)
        if (issuers.any { "O=Google LLC" in it.subjectX500Principal.name }) {
            require(
                issuers.all { it.notBefore <= Date.from(at) && Date.from(at) <= it.notAfter },
                "Device attestation has expired"
            )
        }
        require(chain.none(isRevoked), "Google revoked the key of this device")
    }

    private fun signedBy(certificate: X509Certificate, issuer: X509Certificate): Boolean =
        certificate.issuerX500Principal == issuer.subjectX500Principal &&
            runCatching { certificate.verify(issuer.publicKey) }.isSuccess

    private class KeyDescription(
        val securityLevel: Int,
        val challenge: ByteArray,
        val generatedOnDevice: Boolean,
        val deviceLocked: Boolean,
        val verifiedBootState: Int,
        val osPatchLevel: Int?,
        val packages: List<String>,
        val digests: List<ByteArray>
    )

    private fun parse(leaf: X509Certificate): KeyDescription {
        val extension = leaf.getExtensionValue(OID) ?: throw AttestationException("Key is not attested")
        val fields = sequence(octets(ASN1Primitive.fromByteArray(extension)))
        val software = tags(fields.getObjectAt(6))
        val hardware = tags(fields.getObjectAt(7))
        val rootOfTrust = ASN1Sequence.getInstance(hardware.getValue(TAG_ROOT_OF_TRUST))
        val application = sequence(octets(software.getValue(TAG_APPLICATION_ID)))

        return KeyDescription(
            securityLevel = minOf(enumerated(fields.getObjectAt(1)), enumerated(fields.getObjectAt(3))),
            challenge = octets(fields.getObjectAt(4)),
            generatedOnDevice = hardware[TAG_ORIGIN]?.let(::integer) == 0,
            deviceLocked = ASN1Boolean.getInstance(rootOfTrust.getObjectAt(1)).isTrue,
            verifiedBootState = enumerated(rootOfTrust.getObjectAt(2)),
            osPatchLevel = hardware[TAG_OS_PATCH_LEVEL]?.let(::integer),
            packages = (application.getObjectAt(0) as ASN1Set).map { String(octets(ASN1Sequence.getInstance(it).getObjectAt(0))) },
            digests = (application.getObjectAt(1) as ASN1Set).map(::octets)
        )
    }

    private fun tags(value: ASN1Encodable): Map<Int, ASN1Primitive> =
        ASN1Sequence.getInstance(value).associate { (it as ASN1TaggedObject).let { tag -> tag.tagNo to tag.explicitBaseObject.toASN1Primitive() } }

    private fun sequence(bytes: ByteArray) = ASN1Sequence.getInstance(ASN1Primitive.fromByteArray(bytes))
    private fun octets(value: ASN1Encodable): ByteArray = ASN1OctetString.getInstance(value).octets
    private fun enumerated(value: ASN1Encodable): Int = ASN1Enumerated.getInstance(value).value.toInt()
    private fun integer(value: ASN1Encodable): Int = ASN1Integer.getInstance(value).value.toInt()

    private fun require(condition: Boolean, message: String) {
        if (!condition) throw AttestationException(message)
    }

    companion object {
        const val OID = "1.3.6.1.4.1.11129.2.1.17"
        private const val TAG_ORIGIN = 702
        private const val TAG_ROOT_OF_TRUST = 704
        private const val TAG_OS_PATCH_LEVEL = 706
        private const val TAG_APPLICATION_ID = 709
    }
}
