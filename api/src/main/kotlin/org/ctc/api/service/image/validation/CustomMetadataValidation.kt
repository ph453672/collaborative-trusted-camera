package org.ctc.api.service.image.validation

import org.ctc.shared.c2pa.C2paReport
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class CustomMetadataValidation : ImageValidationStrategy {
    override val name = "Custom Metadata Validation"
    override val order = 3

    override fun validate(report: C2paReport, userId: UUID, sceneId: UUID): Boolean {
        val scene = report.clientMetadata?.path("scene_id")?.asText()
        val device = report.clientMetadata?.path("device_id")?.asText()

        val valid = scene == sceneId.toString() && device == userId.toString()
        if (!valid) println("[$name] Scene '$scene' or user '$device' does not match, expected '$sceneId' and '$userId'")
        return valid
    }
}
