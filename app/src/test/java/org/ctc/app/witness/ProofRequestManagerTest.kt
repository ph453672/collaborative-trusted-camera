package org.ctc.app.witness

import org.ctc.app.auth.AuthManager
import org.ctc.app.ble.scanner.BleScanner
import org.ctc.app.crypto.CryptoManager
import org.ctc.app.location.LocationManager
import org.ctc.app.waitUntil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
class ProofRequestManagerTest {
    private val rounds = AtomicInteger()
    private val auth = mock(AuthManager::class.java) { call ->
        if (call.method.name == "getCurrentUser") {
            rounds.incrementAndGet()
            throw IllegalStateException("key store not available")
        }
        null
    }
    private val manager = ProofRequestManager(
        auth, mock(LocationManager::class.java), mock(BleScanner::class.java), mock(CryptoManager::class.java)
    )

    @Test
    fun `an error does not end the witness and with it the app`() {
        val uncaught = CopyOnWriteArrayList<Throwable>()
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, error -> uncaught += error }
        try {
            manager.start()
            waitUntil { rounds.get() >= 3 }
            manager.stop()
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(before)
        }
        assertTrue("$uncaught", uncaught.isEmpty())
    }

    @Test
    fun `stopping ends the work, starting again continues it`() {
        manager.start()
        waitUntil { rounds.get() >= 1 }
        manager.stop()
        Thread.sleep(150)
        val stopped = rounds.get()
        Thread.sleep(300)
        assertEquals(stopped, rounds.get())
        manager.start()
        waitUntil { rounds.get() > stopped }
        manager.stop()
    }

    @Test
    fun `a request of the server for an unknown phone is answered at once`() {
        val answers = CopyOnWriteArrayList<String>()
        manager.setSender(answers::add)
        manager.assigned(42)
        assertTrue(answers.single().contains("witness_result") && answers.single().contains("failed"))
    }
}
