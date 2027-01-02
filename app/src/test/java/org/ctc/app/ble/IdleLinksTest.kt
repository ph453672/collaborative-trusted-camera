package org.ctc.app.ble

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
class IdleLinksTest {
    private val links = IdleLinks()

    private fun pass(millis: Long) = ShadowSystemClock.advanceBy(Duration.ofMillis(millis))

    private fun assertIdle(vararg addresses: String) = assertEquals(addresses.toSet(), links.find())

    @Test
    fun `finds a link that opens after the witness gave up`() {
        links.startWitnessing("a")
        links.stopWitnessing()
        links.opened("a")
        pass(IdleLinks.IDLE_AFTER_MS - 1)
        assertIdle()
        pass(1)
        assertIdle("a")
        links.closed("a")
        assertIdle()
    }

    @Test
    fun `never reports devices that are no CTC phones`() {
        links.opened("headphones")
        pass(60_000)
        assertIdle()
    }

    @Test
    fun `leaves the link of the running attempt alone`() {
        links.startWitnessing("a")
        links.opened("a")
        pass(60_000)
        assertIdle()
        links.stopWitnessing()
        assertIdle()
        pass(IdleLinks.IDLE_AFTER_MS)
        assertIdle("a")
    }

    @Test
    fun `a witness that keeps writing is not idle`() {
        links.opened("a")
        repeat(10) {
            pass(IdleLinks.IDLE_AFTER_MS - 1)
            links.used("a")
            assertIdle()
        }
        pass(IdleLinks.IDLE_AFTER_MS)
        assertIdle("a")
    }

    @Test
    fun `a packet that arrives after the end does not bring the link back`() {
        links.opened("a")
        links.closed("a")
        links.used("a")
        pass(60_000)
        assertIdle()
    }

    @Test
    fun `remembers only the latest phones, they can change their address all the time`() {
        links.opened("first")
        links.opened("last")
        links.used("first")
        repeat(IdleLinks.MAX_PHONES - 1) { links.used("phone $it") }
        links.used("last")
        pass(IdleLinks.IDLE_AFTER_MS)
        assertIdle("last")
    }

    @Test
    fun `gives Android time to close a released link`() {
        links.opened("a")
        links.used("a")
        pass(IdleLinks.IDLE_AFTER_MS)
        assertIdle("a")
        links.released("a")
        pass(5_000)
        assertIdle()
        pass(1_000)
        assertIdle("a")
    }

    @Test
    fun `starts again after the GATT server was closed`() {
        links.opened("a")
        links.used("a")
        links.clear()
        pass(60_000)
        assertIdle()
        links.opened("a")
        pass(IdleLinks.IDLE_AFTER_MS)
        assertIdle("a")
    }
}
