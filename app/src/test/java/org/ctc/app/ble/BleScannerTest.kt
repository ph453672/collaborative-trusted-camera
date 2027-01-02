package org.ctc.app.ble

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.content.Context
import android.os.Looper
import org.ctc.app.ble.scanner.BleScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
class BleScannerTest {
    private var starts = 0
    private var stops = 0
    private var bluetoothBreaks = false
    private lateinit var callback: ScanCallback

    private val scanner = mock(BluetoothLeScanner::class.java) { call ->
        when (call.method.name) {
            "startScan" -> {
                check(!bluetoothBreaks) { "BT Adapter is not turned ON" }
                callback = call.arguments.last() as ScanCallback
                starts++
            }
            "stopScan" -> stops++
        }
        null
    }
    private val adapter = mock(BluetoothAdapter::class.java).also {
        `when`(it.isEnabled).thenReturn(true)
        `when`(it.bluetoothLeScanner).thenReturn(scanner)
    }
    private val manager = mock(BluetoothManager::class.java).also { `when`(it.adapter).thenReturn(adapter) }
    private val context = mock(Context::class.java).also { `when`(it.getSystemService(Context.BLUETOOTH_SERVICE)).thenReturn(manager) }
    private val subject = BleScanner(context)

    private fun passTime(seconds: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))

    @Test
    fun `scans once until it is stopped`() {
        repeat(3) { subject.start() }
        repeat(3) { subject.stop() }
        assertEquals(1 to 1, starts to stops)
    }

    @Test
    fun `Bluetooth going off while starting is no crash`() {
        bluetoothBreaks = true
        subject.start()
        bluetoothBreaks = false
        subject.start()
        assertEquals(1, starts)
    }

    @Test
    fun `a failed scan starts again after a break`() {
        subject.start()
        callback.onScanFailed(ScanCallback.SCAN_FAILED_SCANNING_TOO_FREQUENTLY)
        passTime(20)
        assertEquals("Android would drop it again", 1, starts)
        passTime(11)
        assertEquals(2, starts)
    }

    @Test
    fun `after a logout nothing scans any more`() {
        subject.start()
        callback.onScanFailed(ScanCallback.SCAN_FAILED_INTERNAL_ERROR)
        subject.stop()
        passTime(120)
        assertEquals(1, starts)
    }

    @Test
    fun `a pause during a proof is not ended by a retry or a logout`() {
        ShadowSystemClock.advanceBy(Duration.ofSeconds(31))
        subject.start()
        assertTrue(subject.pause())
        passTime(60)
        assertEquals(1, starts)
        subject.resume()
        assertEquals(2, starts)

        assertTrue(subject.pause())
        subject.stop()
        subject.resume()
        assertEquals(2, starts)
    }
}
