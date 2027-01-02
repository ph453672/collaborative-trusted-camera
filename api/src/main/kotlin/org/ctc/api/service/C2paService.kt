package org.ctc.api.service

import com.fasterxml.jackson.databind.JsonNode
import org.ctc.c2pa.C2pa
import org.ctc.shared.c2pa.C2paManifest
import org.ctc.shared.c2pa.C2paReport
import org.ctc.shared.utils.CryptoUtils.convertCertificateToPem
import org.ctc.shared.utils.CryptoUtils.convertPrivateKeyToPem
import org.springframework.stereotype.Service

@Service
class C2paService(
    private val cryptoService: CryptoService
) {
    private val c2pa by lazy { C2pa(cryptoService.getCaCertificatePem()) }

    fun read(image: ByteArray): C2paReport? = try {
        c2pa.read(image)
    } catch (e: Exception) {
        println("Could not read the C2PA manifest: ${e.message}")
        null
    }

    fun isTrustedUpload(report: C2paReport?): Boolean =
        report != null && report.isTrusted && report.chain.size == 1 && report.clientMetadata != null

    /**
     * Appends the server manifest. Signing would hide earlier manipulation of the app's manifest,
     * so the image is verified right before and after.
     */
    fun addManifest(image: ByteArray, metadata: JsonNode): ByteArray? = try {
        check(isTrustedUpload(c2pa.read(image))) { "Manifest of the app is not trusted" }

        val signed = c2pa.sign(
            image = image,
            manifest = C2paManifest.server(metadata),
            intent = C2pa.Intent.UPDATE,
            certificatePem = convertCertificateToPem(cryptoService.serverCertificate),
            keyPem = convertPrivateKeyToPem(cryptoService.serverPrivateKey)
        )

        val report = c2pa.read(signed)
        check(report.isVerified && report.clientMetadata != null && report.serverMetadata != null) {
            "Result is invalid: ${report.problems}"
        }
        signed
    } catch (e: Exception) {
        println("Could not add the update manifest: ${e.message}")
        null
    }
}
