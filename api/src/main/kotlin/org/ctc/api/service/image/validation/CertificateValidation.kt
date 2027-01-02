package org.ctc.api.service.image.validation

import org.ctc.shared.c2pa.C2paReport
import org.ctc.api.persistence.repository.DeviceRepository
import org.springframework.stereotype.Component
import java.math.BigInteger
import java.util.UUID

@Component
class CertificateValidation(
    private val deviceRepository: DeviceRepository
) : ImageValidationStrategy {
    override val name = "Certificate Validation"
    override val order = 2

    override fun validate(report: C2paReport, userId: UUID, sceneId: UUID): Boolean {
        val device = deviceRepository.findByUser_Id(userId)
        val serial = device?.certificate?.takeIf { it.isNotEmpty() }?.let(::BigInteger)
        val attested = device?.attestation?.isNotEmpty() == true

        val valid = report.signerName == userId.toString() && attested && serial != null && serial == report.signerSerial
        if (!valid) {
            println("[$name] Certificate '${report.signerName}' does not match user '$userId' (device attested: $attested)")
        }
        return valid
    }
}
