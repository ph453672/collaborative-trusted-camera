package org.ctc.app.scene

import java.time.Instant
import java.util.UUID

data class SceneData(
    val id: UUID,
    val name: String,
    val description: String,
    val lat: Double,
    val lon: Double,
    val timestamp: Instant,
    val images: List<String>,
    val rootCertificate: String
)