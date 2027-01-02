package org.ctc.api.service.image.validation

import org.ctc.shared.c2pa.C2paReport
import org.ctc.api.service.C2paService
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class TrustValidation(
    private val c2paService: C2paService
) : ImageValidationStrategy {
    override val name = "Trust Validation"
    override val order = 1

    override fun validate(report: C2paReport, userId: UUID, sceneId: UUID): Boolean =
        c2paService.isTrustedUpload(report).also { trusted ->
            if (!trusted) println("[$name] Not trusted: ${report.problems}, manifests: ${report.chain.size}")
        }
}
