package org.ctc.api.service.image.validation

import org.ctc.shared.c2pa.C2paReport
import org.ctc.api.service.TriggerService
import org.springframework.stereotype.Component
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

@Component
class LocationValidation(
    private val sceneService: TriggerService
) : ImageValidationStrategy {
    override val name = "Location Validation"
    override val order = 4

    override fun validate(report: C2paReport, userId: UUID, sceneId: UUID): Boolean {
        return try {
            val lat = report.latitude
            val lon = report.longitude

            if (lat == null || lon == null) {
                println("[$name] Invalid or missing EXIF data: lat=$lat, lon=$lon")
                return false
            }

            val trigger = sceneService.getSceneById(sceneId)
            val group = trigger?.group
            val groupLat = group?.lat
            val groupLon = group?.lon

            if (groupLat == null || groupLon == null) {
                println("[$name] Invalid group location: lat=$groupLat, lon=$groupLon")
                return false
            }

            val distance = haversine(lat, lon, groupLat, groupLon)
            if (distance > 1000) {
                println("[$name] Image too far away: ${"%.1f".format(distance)} m > 1000 m")
                return false
            }

            true
        } catch (e: Exception) {
            println("[$name] Location check failed: ${e.message}")
            false
        }
    }

    fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val R = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return R * c
    }
}