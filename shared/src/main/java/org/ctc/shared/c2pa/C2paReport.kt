package org.ctc.shared.c2pa

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.math.BigInteger

class C2paReport(json: String) {
    private val root: JsonNode = ObjectMapper().readTree(json)

    val isTrusted: Boolean = root.path("validation_state").asText() == "Trusted"
    val problems: List<String> = root.path("validation_status").map { it.path("code").asText() }
    val chain: List<JsonNode> = buildList {
        val seen = mutableSetOf<String>()
        var id = root.path("active_manifest").asText("")
        while (id.isNotEmpty() && seen.add(id)) {
            val manifest = root.path("manifests").get(id) ?: break
            add(manifest)
            id = manifest.path("ingredients")
                .firstOrNull { it.path("relationship").asText() == "parentOf" }
                ?.path("active_manifest")?.asText("").orEmpty()
        }
    }

    val isVerified: Boolean = isTrusted && chain.size == 2

    private val origin: JsonNode? = chain.lastOrNull()

    val clientMetadata: JsonNode? = origin?.assertion(C2paManifest.CLIENT_LABEL)
    val serverMetadata: JsonNode? = chain.firstOrNull()?.assertion(C2paManifest.SERVER_LABEL)

    private val exif: JsonNode? = origin?.assertion(C2paManifest.EXIF_LABEL)
    val latitude: Double? = exif.text("exif:GPSLatitude")?.toDoubleOrNull()
    val longitude: Double? = exif.text("exif:GPSLongitude")?.toDoubleOrNull()
    val timestamp: String? = exif.text("exif:DateTimeOriginal")

    val signerName: String? = origin?.path("signature_info").text("common_name")
    val signerSerial: BigInteger? = origin?.path("signature_info").text("cert_serial_number")?.toBigIntegerOrNull()

    private fun JsonNode.assertion(label: String): JsonNode? =
        path("assertions").firstOrNull { it.path("label").asText() == label }?.get("data")

    private fun JsonNode?.text(field: String): String? =
        this?.get(field)?.takeUnless { it.isNull }?.asText()?.takeIf { it.isNotBlank() }
}
