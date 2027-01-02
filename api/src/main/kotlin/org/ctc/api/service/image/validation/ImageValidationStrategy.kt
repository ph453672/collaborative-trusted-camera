package org.ctc.api.service.image.validation

import org.ctc.shared.c2pa.C2paReport
import java.util.UUID

interface ImageValidationStrategy {
    fun validate(report: C2paReport, userId: UUID, sceneId: UUID): Boolean
    val name: String
    val order: Int
}
