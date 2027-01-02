package org.ctc.app.proofer

import org.ctc.app.waitUntil
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
class ProofSchedulerTest {
    private val requests = AtomicInteger()
    private val started = AtomicInteger()
    private val stopped = AtomicInteger()

    @Volatile
    private var answer: () -> Boolean = { true }

    private val scheduler = ProofScheduler(mock(Proofer::class.java) { call ->
        when (call.method.name) {
            "requestNewProof" -> {
                requests.incrementAndGet()
                answer()
            }
            "start" -> started.incrementAndGet().let { null }
            "stop" -> stopped.incrementAndGet().let { null }
            else -> null
        }
    })

    @After
    fun stop() = scheduler.stopAutoProofing()

    private fun passTime(seconds: Long) {
        ShadowSystemClock.advanceBy(Duration.ofSeconds(seconds))
        Thread.sleep(600)
    }

    @Test
    fun `asks every minute, once at a time`() {
        repeat(3) { scheduler.startAutoProofing() }
        waitUntil { requests.get() == 1 }
        passTime(50)
        assertEquals(1, requests.get())
        passTime(11)
        assertEquals(2, requests.get())
        assertEquals(1, started.get())
    }

    @Test
    fun `follows the server within limits`() {
        scheduler.startAutoProofing()
        waitUntil { requests.get() == 1 }
        scheduler.nextIn(1)
        passTime(20)
        assertEquals("not more often than every 30 s", 1, requests.get())
        passTime(11)
        assertEquals(2, requests.get())
    }

    @Test
    fun `an error does not end the requests`() {
        answer = { throw IllegalStateException("Bluetooth is off") }
        scheduler.startAutoProofing()
        waitUntil { requests.get() == 1 }
        answer = { true }
        waitUntil(seconds = 15) { requests.get() == 2 }
    }

    @Test
    fun `stopping ends them`() {
        scheduler.startAutoProofing()
        waitUntil { requests.get() == 1 }
        scheduler.stopAutoProofing()
        passTime(120)
        assertEquals(1, requests.get())
        assertEquals(1, stopped.get())
    }
}
