package org.ctc.app.ble

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
class ExchangeLockTest {
    private val lock = ExchangeLock.prover

    @After
    fun release() {
        lock.onChange = null
        listOf("a", "b").forEach(lock::release)
    }

    @Test
    fun `one exchange at a time, the same one can go on`() {
        assertTrue(lock.tryAcquire("a", 1_000))
        assertTrue(lock.tryAcquire("a", 1_000))
        assertFalse(lock.tryAcquire("b", 1_000))
        lock.release("b")
        assertTrue(lock.isBusy())
        lock.release("a")
        assertTrue(lock.tryAcquire("b", 1_000))
    }

    @Test
    fun `a witness that disappears does not block the others for ever`() {
        lock.tryAcquire("a", 1_000)
        ShadowSystemClock.advanceBy(Duration.ofMillis(1_001))
        assertFalse(lock.isBusy())
        assertTrue(lock.tryAcquire("b", 1_000))
        lock.release("a")
        assertTrue(lock.isBusy())
    }

    @Test
    fun `reports only real changes`() {
        var changes = 0
        lock.onChange = { changes++ }
        repeat(3) { lock.tryAcquire("a", 1_000) }
        lock.tryAcquire("b", 1_000)
        repeat(2) { lock.release("a") }
        assertEquals(2, changes)
    }

    @Test
    fun `both roles work at once`() {
        assertTrue(ExchangeLock.prover.tryAcquire("a", 1_000))
        assertTrue(ExchangeLock.witness.tryAcquire("b", 1_000))
        ExchangeLock.witness.release("b")
    }
}
