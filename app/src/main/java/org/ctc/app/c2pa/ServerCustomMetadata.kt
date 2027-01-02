package org.ctc.app.c2pa

data class ServerCustomMetadata(
    val capture_time: CaptureTime?,
    val synchronisation: Synchronisation?,
    val upload_time: String?,
    val witnesses: List<Witness> = emptyList(),
    val device_attestation: DeviceAttestation? = null
) {
    data class CaptureTime(
        val scene_time: String?,
        val image_client_time: String?,
        val image_server_time: String?,
        val scene_image_delta_ms: Long?,
        val source: String? = null
    )

    data class Synchronisation(
        val measured_at: String?,
        val offset_ms: Double?,
        val delay_ms: Double?
    )

    data class DeviceAttestation(
        val verified_boot: Boolean?,
        val device_locked: Boolean?,
        val security_level: String?,
        val os_patch_level: Int?
    )

    data class Witness(
        val witness_id: String?,
        val seen_at: String?,
        val witness_lat: String?,
        val witness_lon: String?,
        val rtt: String?
    )

    val witness_count: Int
        get() = witnesses.size
}