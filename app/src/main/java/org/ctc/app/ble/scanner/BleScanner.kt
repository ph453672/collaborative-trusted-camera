package org.ctc.app.ble.scanner

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.annotation.RequiresPermission
import org.ctc.app.ble.listener.BleScanListener
import org.ctc.shared.packets.AdvertisementPacket.Companion.VERSION

class BleScanner(
    private val context: Context
) {
    private val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter = manager.adapter
    private val scanner: BluetoothLeScanner? get() = adapter?.bluetoothLeScanner
    private var scanning = false
    private var paused = false

    private var wanted = false
    private val handler = Handler(Looper.getMainLooper())
    private val retry = Runnable { retryScan() }
    private val starts = ArrayDeque<Long>()
    private val createdAt = SystemClock.elapsedRealtime()
    private val listeners = mutableSetOf<BleScanListener>()

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            result.scanRecord
                ?.getManufacturerSpecificData(MANUFACTURER_ID)
                ?.let { data ->
                    listeners.forEach { listener ->
                        try {
                            listener(data, result.device)
                        } catch (e: Exception) {
                            Log.e(TAG, "Listener error: ${e.message}", e)
                        }
                    }
                }
        }

        override fun onScanFailed(errorCode: Int) {
            val message = when (errorCode) {
                SCAN_FAILED_ALREADY_STARTED -> "Scan already started"
                SCAN_FAILED_APPLICATION_REGISTRATION_FAILED -> "App registration failed"
                SCAN_FAILED_INTERNAL_ERROR -> "Internal error"
                SCAN_FAILED_FEATURE_UNSUPPORTED -> "Feature unsupported"
                SCAN_FAILED_OUT_OF_HARDWARE_RESOURCES -> "Out of hardware resources"
                SCAN_FAILED_SCANNING_TOO_FREQUENTLY -> "Scanning too frequently"
                else -> "Unknown error"
            }
            Log.e(TAG, "BLE scan failed: $message (code $errorCode)")
            if (errorCode != SCAN_FAILED_ALREADY_STARTED) failed()
        }
    }

    fun addListener(listener: BleScanListener) {
        listeners += listener
    }

    @Synchronized
    @RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
    fun start() {
        wanted = true
        if (scanning) {
            return
        }

        val scanner = scanner?.takeIf { adapter?.isEnabled == true } ?: run {
            Log.w(TAG, "Bluetooth is off, not scanning")
            return
        }

        // Without a real filter Android stops the scan as soon as the screen is off. It also names the first
        // byte, so that other devices with the same manufacturer ID do not wake the app.
        val filter = ScanFilter.Builder()
            .setManufacturerData(MANUFACTURER_ID, byteArrayOf(VERSION))
            .build()

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        try {
            scanner.startScan(listOf(filter), settings, scanCallback)
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Scan not started: ${e.message}")
            return
        }
        scanning = true
        starts.addLast(SystemClock.elapsedRealtime())
    }

    @Synchronized
    private fun failed() {
        scanning = false
        handler.removeCallbacks(retry)
        handler.postDelayed(retry, START_WINDOW_MS)
    }

    @Synchronized
    @SuppressLint("MissingPermission")
    private fun retryScan() {
        if (wanted && !paused) start()
    }

    @Synchronized
    @RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
    fun stop() {
        wanted = false
        handler.removeCallbacks(retry)
        halt()
    }

    @SuppressLint("MissingPermission")
    private fun halt() {
        if (!scanning) {
            return
        }

        runCatching { scanner?.stopScan(scanCallback) }
        scanning = false
    }

    @Synchronized
    @SuppressLint("MissingPermission")
    fun pause(): Boolean {
        if (!scanning) return false
        val now = SystemClock.elapsedRealtime()
        while (starts.isNotEmpty() && now - starts.first() > START_WINDOW_MS) starts.removeFirst()
        // Android drops the scan of an app that starts more than 5 in 30 s without telling it, the witness would
        // then see no request until the next restart of the scan. It also counts the scans of the process before
        // a restart of the app, so there is no pause in the first 30 s.
        if (starts.size >= MAX_STARTS_IN_WINDOW || now - createdAt < START_WINDOW_MS) return false
        halt()
        paused = true
        return true
    }

    @Synchronized
    @SuppressLint("MissingPermission")
    fun resume() {
        if (!paused) return
        paused = false
        if (wanted) start()
    }

    private companion object {
        private const val TAG = "BleScanner"
        private const val MANUFACTURER_ID = 0xFFFF
        private const val START_WINDOW_MS = 30_000L
        private const val MAX_STARTS_IN_WINDOW = 3
    }
}