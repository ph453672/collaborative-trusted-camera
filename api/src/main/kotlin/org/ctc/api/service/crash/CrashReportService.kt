package org.ctc.api.service.crash

import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.io.path.deleteIfExists
import kotlin.io.path.extension
import kotlin.io.path.name
import kotlin.io.path.writeBytes

@Service
class CrashReportService(
    @Value("\${app.crashReports.directory}") private val directory: String,
    private val clock: Clock = Clock.systemUTC()
) {
    @Synchronized
    fun save(userId: UUID?, content: InputStream): Boolean {
        val bytes = content.readNBytes(MAX_BYTES + 1)
        if (bytes.size > MAX_BYTES) return false

        val folder = Files.createDirectories(Path.of(directory))
        val time = TIME.format(clock.instant())
        folder.resolve("${time}_${userId ?: "unknown"}_${UUID.randomUUID().toString().take(8)}.txt").writeBytes(bytes)

        val reports = Files.list(folder).use { files -> files.filter { it.extension == "txt" }.toList() }
        reports.sortedBy { it.name }.dropLast(MAX_REPORTS).forEach { it.deleteIfExists() }
        return true
    }

    companion object {
        const val MAX_BYTES = 512 * 1024
        const val MAX_REPORTS = 200
        private val TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSS").withZone(ZoneOffset.UTC)
    }
}
