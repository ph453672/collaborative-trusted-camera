package org.ctc.shared.attestation

import org.ctc.shared.utils.CryptoUtils
import org.bouncycastle.asn1.ASN1Boolean
import org.bouncycastle.asn1.ASN1Encodable
import org.bouncycastle.asn1.ASN1Enumerated
import org.bouncycastle.asn1.ASN1Integer
import org.bouncycastle.asn1.ASN1ObjectIdentifier
import org.bouncycastle.asn1.DEROctetString
import org.bouncycastle.asn1.DERSequence
import org.bouncycastle.asn1.DERSet
import org.bouncycastle.asn1.DERTaggedObject
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.math.BigInteger
import java.security.PrivateKey
import java.security.PublicKey
import java.security.cert.X509Certificate
import java.util.Date

class FakeAttestation(private val rootKey: PrivateKey, val root: X509Certificate) {

    constructor(pair: Pair<PrivateKey, X509Certificate> = CryptoUtils.generateRootCA()) : this(pair.first, pair.second)

    data class Claims(
        val packageName: String,
        val signatureDigest: ByteArray,
        val securityLevel: Int = 1,
        val origin: Long = 0,
        val deviceLocked: Boolean = true,
        val bootState: Int = 0
    )

    fun chain(key: PublicKey, challenge: ByteArray, claims: Claims): List<X509Certificate> =
        listOf(certificate(key, root, rootKey, extension(challenge, claims)), root)

    fun certificate(
        key: PublicKey,
        issuer: X509Certificate,
        issuerKey: PrivateKey,
        extension: ASN1Encodable? = null
    ): X509Certificate {
        val now = System.currentTimeMillis()
        val builder = JcaX509v3CertificateBuilder(
            X500Name.getInstance(issuer.subjectX500Principal.encoded),
            BigInteger.valueOf(now), Date(now - 60_000), Date(now + 86_400_000), X500Name("CN=fake"), key
        )
        extension?.let { builder.addExtension(ASN1ObjectIdentifier(KeyAttestationVerifier.OID), false, it) }
        return JcaX509CertificateConverter()
            .getCertificate(builder.build(JcaContentSignerBuilder("SHA256withECDSA").build(issuerKey)))
    }

    fun extension(challenge: ByteArray, claims: Claims): ASN1Encodable {
        val application = sequence(
            DERSet(sequence(DEROctetString(claims.packageName.toByteArray()), ASN1Integer(1))),
            DERSet(DEROctetString(claims.signatureDigest))
        )
        val rootOfTrust = sequence(
            DEROctetString(ByteArray(32)),
            ASN1Boolean.getInstance(claims.deviceLocked),
            ASN1Enumerated(claims.bootState),
            DEROctetString(ByteArray(32))
        )
        return sequence(
            ASN1Integer(300), ASN1Enumerated(claims.securityLevel),
            ASN1Integer(300), ASN1Enumerated(claims.securityLevel),
            DEROctetString(challenge), DEROctetString(ByteArray(0)),
            sequence(tag(709, DEROctetString(application.encoded))),
            sequence(tag(702, ASN1Integer(claims.origin)), tag(704, rootOfTrust), tag(706, ASN1Integer(202612)))
        )
    }

    private fun sequence(vararg values: ASN1Encodable) = DERSequence(values)
    private fun tag(number: Int, value: ASN1Encodable) = DERTaggedObject(true, number, value)
}
