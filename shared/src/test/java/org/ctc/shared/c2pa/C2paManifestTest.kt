package org.ctc.shared.c2pa

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import org.ctc.shared.time.CaptureTiming
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

class C2paManifestTest {
    private val mapper = ObjectMapper()
    private val scene = UUID.randomUUID()
    private val device = UUID.randomUUID()

    private fun assertion(manifest: String, label: String): JsonNode =
        mapper.readTree(manifest)["assertions"].single { it["label"].asText() == label }["data"]

    private fun client(timing: CaptureTiming? = null, latitude: Double? = 52.1, longitude: Double? = 7.6) =
        C2paManifest.client(scene, device, latitude, longitude, "2027-01-01T10:00:00Z", timing)

    @Test
    fun `the app signs scene, device, place and time`() {
        val own = assertion(client(), C2paManifest.CLIENT_LABEL)
        assertEquals(scene.toString(), own["scene_id"].asText())
        assertEquals(device.toString(), own["device_id"].asText())
        assertFalse(own.has("capture"))

        val exif = assertion(client(), C2paManifest.EXIF_LABEL)
        assertEquals("52.1", exif["exif:GPSLatitude"].asText())
        assertEquals("7.6", exif["exif:GPSLongitude"].asText())
        assertEquals("2027-01-01T10:00:00Z", exif["exif:DateTimeOriginal"].asText())
    }

    @Test
    fun `a time the camera did not report is missing instead of being invented`() {
        val timing = CaptureTiming(requestedAt = 1_000, exposureAt = null, exposureMillis = null, savedAt = 1_500, expectedLatencyMillis = 200)
        val capture = assertion(client(timing), C2paManifest.CLIENT_LABEL)["capture"]
        assertEquals("1970-01-01T00:00:01Z", capture["requested_at"].asText())
        assertEquals("1970-01-01T00:00:01.500Z", capture["saved_at"].asText())
        assertEquals(200, capture["expected_latency_ms"].asInt())
        assertFalse(capture.has("exposure_at") || capture.has("exposure_ms"))
    }

    @Test
    fun `the server adds its data and the publication`() {
        val manifest = C2paManifest.server(mapper.readTree("""{"witnesses":2}"""))
        assertEquals(2, assertion(manifest, C2paManifest.SERVER_LABEL)["witnesses"].asInt())
        assertEquals("c2pa.published", assertion(manifest, "c2pa.actions.v2")["actions"][0]["action"].asText())
    }

    @Test
    fun `trusts only the given certificate and never loads anything from the network`() {
        val settings = mapper.readTree(C2paManifest.settings("PEM"))
        assertEquals("PEM", settings["trust"]["trust_anchors"].asText())
        assertTrue(settings["verify"]["verify_trust"].asBoolean())
        assertFalse(settings["verify"]["remote_manifest_fetch"].asBoolean())
    }
}
