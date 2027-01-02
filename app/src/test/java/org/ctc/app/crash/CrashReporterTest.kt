package org.ctc.app.crash

import androidx.work.Configuration
import androidx.work.WorkManager
import org.ctc.app.context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CrashReporterTest {
    @Before
    fun setUp() {
        runCatching { WorkManager.initialize(context, Configuration.Builder().build()) }
    }

    @Test
    fun `an error the app survives becomes a report with its place`() {
        CrashReporter.report(context, IllegalStateException("something odd"))
        val report = CrashReporter.reports(context).single().readText()
        assertTrue(report, report.contains("Kind: error") && report.contains("something odd") && report.contains("CrashReporterTest"))
    }

    @Test
    fun `keeps only the newest reports`() {
        repeat(25) {
            CrashReporter.report(context, IllegalStateException("error $it"))
            Thread.sleep(2)
        }
        val reports = CrashReporter.reports(context)
        assertEquals(20, reports.size)
        assertTrue(reports.last().readText().contains("error 24"))
    }
}
