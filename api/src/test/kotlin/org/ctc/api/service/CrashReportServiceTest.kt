package org.ctc.api.service

import org.ctc.api.service.crash.CrashReportService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class CrashReportServiceTest {
    @TempDir
    lateinit var directory: File

    private val user = UUID.randomUUID()

    private fun save(content: ByteArray, second: Long = 0) = CrashReportService(
        directory.path,
        Clock.fixed(Instant.parse("2026-12-28T07:00:00Z").plusSeconds(second), ZoneOffset.UTC)
    ).save(user, content.inputStream())

    @Test
    fun `stores the report with time and user`() {
        assertTrue(save("Kind: crash".toByteArray()))
        val file = directory.listFiles()!!.single()
        assertTrue(file.name.startsWith("2026-12-28_07-00-00-000_$user"), file.name)
        assertEquals("Kind: crash", file.readText())
    }

    @Test
    fun `rejects a report that is too large`() {
        assertFalse(save(ByteArray(CrashReportService.MAX_BYTES + 1)))
        assertEquals(0, directory.listFiles()!!.size)
    }

    @Test
    fun `keeps only the newest reports`() {
        repeat(CrashReportService.MAX_REPORTS + 3) { save("$it".toByteArray(), it.toLong()) }
        val contents = directory.listFiles()!!.map { it.readText().toInt() }
        assertEquals(CrashReportService.MAX_REPORTS, contents.size)
        assertEquals(3, contents.min())
    }
}
