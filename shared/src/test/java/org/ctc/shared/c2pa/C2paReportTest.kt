package org.ctc.shared.c2pa

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class C2paReportTest {
    private val phone = """"phone": {}"""
    private val server =
        """"server": {"ingredients": [{"relationship": "parentOf", "active_manifest": "phone"}]}"""

    private fun report(state: String, active: String, vararg manifests: String) = C2paReport(
        """{"validation_state": "$state", "active_manifest": "$active", "manifests": {${manifests.joinToString()}}}"""
    )

    @Test
    fun `photo signed by phone and server is verified`() {
        assertTrue(report("Trusted", "server", phone, server).isVerified)
    }

    @Test
    fun `photo without the server manifest is not verified`() {
        assertFalse(report("Trusted", "phone", phone).isVerified)
    }

    @Test
    fun `changed or unknown signature is not verified`() {
        assertFalse(report("Invalid", "server", phone, server).isVerified)
        assertFalse(report("Valid", "server", phone, server).isVerified)
    }

    @Test
    fun `photo without manifest is not verified`() {
        assertFalse(C2paReport("{}").isVerified)
    }
}
