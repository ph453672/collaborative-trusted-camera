package org.ctc.app

import android.Manifest
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.ctc.shared.packets.AdvertisementPacket
import org.ctc.app.proofer.BleAdvertiser
import org.ctc.app.proofer.BleError
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class BleAdvertiserTest {
    private val advertiser = BleAdvertiser(InstrumentationRegistry.getInstrumentation().targetContext)

    @get:Rule
    val permissions: GrantPermissionRule =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) GrantPermissionRule.grant(Manifest.permission.ACCESS_FINE_LOCATION)
        else GrantPermissionRule.grant(Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT)

    @After
    fun stop() = advertiser.stop()

    private fun start(packet: AdvertisementPacket): BleError? = CompletableFuture<BleError?>().also { result ->
        advertiser.start(packet.serialize(), { _, _, _, _ -> 0 }, result::complete, { result.complete(null) })
    }.get(20, TimeUnit.SECONDS)

    @Test
    fun announcesARequestWithItsGroup() {
        assertEquals(null, start(AdvertisementPacket(1, UUID.randomUUID())))
        assertTrue(advertiser.isRunning())

        val problems = mutableListOf<BleError>()
        advertiser.updatePayload(AdvertisementPacket(2, null).serialize(), problems::add)
        advertiser.pause()
        advertiser.updatePayload(AdvertisementPacket(3, UUID.randomUUID()).serialize(), problems::add)
        assertEquals(emptyList<BleError>(), problems)

        advertiser.stop()
        assertFalse(advertiser.isRunning())
        assertEquals("starts again after a stop", null, start(AdvertisementPacket(4, null)))
    }
}
