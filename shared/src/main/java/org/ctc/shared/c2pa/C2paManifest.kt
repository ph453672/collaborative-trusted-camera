package org.ctc.shared.c2pa

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import org.ctc.shared.time.CaptureTiming
import java.time.Instant
import java.util.UUID

object C2paManifest {
    const val CLIENT_LABEL = "org.ctc.app"
    const val SERVER_LABEL = "org.ctc.api"
    const val EXIF_LABEL = "stds.exif"

    private val mapper = ObjectMapper()

    fun settings(rootCertificatePem: String): String = json(
        mapOf(
            "version" to 1,
            "trust" to mapOf("trust_anchors" to rootCertificatePem),
            "verify" to mapOf(
                "verify_trust" to true,
                "remote_manifest_fetch" to false,
                "ocsp_fetch" to false
            ),
            "builder" to mapOf("thumbnail" to mapOf("enabled" to false))
        )
    )

    fun client(
        sceneId: UUID,
        deviceId: UUID,
        latitude: Double?,
        longitude: Double?,
        timestamp: String,
        timing: CaptureTiming? = null
    ): String =
        manifest(
            "CC-App",
            CLIENT_LABEL to buildMap {
                put("scene_id", sceneId.toString())
                put("device_id", deviceId.toString())
                timing?.let { put("capture", capture(it)) }
            },
            EXIF_LABEL to mapOf(
                "@context" to mapOf("exif" to "http://ns.adobe.com/exif/1.0/"),
                "exif:GPSVersionID" to "2.3.0.0",
                "exif:GPSLatitude" to (latitude ?: 0.0).toString(),
                "exif:GPSLongitude" to (longitude ?: 0.0).toString(),
                "exif:DateTimeOriginal" to timestamp
            )
        )

    private fun capture(timing: CaptureTiming): Map<String, Any?> = mapOf(
        "requested_at" to Instant.ofEpochMilli(timing.requestedAt).toString(),
        "exposure_at" to timing.exposureAt?.let { Instant.ofEpochMilli(it).toString() },
        "exposure_ms" to timing.exposureMillis,
        "saved_at" to Instant.ofEpochMilli(timing.savedAt).toString(),
        "expected_latency_ms" to timing.expectedLatencyMillis
    ).filterValues { it != null }

    fun server(metadata: JsonNode): String = manifest(
        "CC-Server",
        SERVER_LABEL to metadata,
        "c2pa.actions.v2" to mapOf("actions" to listOf(mapOf("action" to "c2pa.published")))
    )

    private fun manifest(generator: String, vararg assertions: Pair<String, Any>): String = json(
        mapOf(
            "claim_generator_info" to listOf(mapOf("name" to generator, "version" to "2.0.0")),
            "format" to "image/jpeg",
            "assertions" to assertions.map { (label, data) ->
                val assertion = mapOf("label" to label, "data" to data)
                if (label == EXIF_LABEL) assertion + ("kind" to "Json") else assertion
            }
        )
    )

    private fun json(value: Any): String = mapper.writeValueAsString(value)
}
