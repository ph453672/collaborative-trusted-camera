package org.ctc.app

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import org.ctc.app.auth.AuthManager
import org.ctc.app.ble.scanner.BleScanner
import org.ctc.app.ble.scanner.BleScannerConfigurator
import org.ctc.app.location.LocationManager
import org.ctc.app.proofer.ProofScheduler
import org.ctc.app.socket.WebSocketClient
import org.ctc.app.witness.ProofRequestManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

@SuppressLint("MissingPermission")
class ForegroundService : Service() {
    private val proofRequestManager: ProofRequestManager by inject()
    private val webSocketClient: WebSocketClient by inject()
    private val proofScheduler: ProofScheduler by inject()
    private val authManager: AuthManager by inject()
    private val locationManager: LocationManager by inject()
    private val scanner: BleScanner by inject()
    private val scannerConfigurator: BleScannerConfigurator by inject()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ctc:location-proof")
            .apply { setReferenceCounted(false) }
    }
    private var started = false

    private val bluetoothState = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                BluetoothAdapter.STATE_ON -> {
                    scanner.start()
                    proofScheduler.startAutoProofing()
                }
                BluetoothAdapter.STATE_TURNING_OFF -> {
                    scanner.stop()
                    proofScheduler.stopAutoProofing()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!AppPermission.allGranted(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            startForeground(NOTIFICATION_ID, createNotification())
        } catch (e: RuntimeException) {
            Log.w(TAG, "Not allowed to run in the background: ${e.message}")
            stopSelf()
            return START_NOT_STICKY
        }
        if (!started) {
            started = true
            start()
        }
        return START_STICKY
    }

    private fun start() {
        wakeLock.acquire()
        locationManager.startUpdates()
        registerReceiver(bluetoothState, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
        scannerConfigurator.configure()
        scope.launch {
            while (authManager.getCurrentUser() == null) delay(1_000)
            webSocketClient.connect()
            proofRequestManager.start()
            proofScheduler.startAutoProofing()
            while (true) {
                scanner.stop()
                scanner.start()
                delay(SCAN_RESTART_MS)
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        if (started) {
            unregisterReceiver(bluetoothState)
            scanner.stop()
            proofScheduler.stopAutoProofing()
            proofRequestManager.stop()
            webSocketClient.disconnect()
            locationManager.stopUpdates()
            wakeLock.release()
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.service_channel), NotificationManager.IMPORTANCE_LOW)
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.service_title))
            .setContentText(getString(R.string.service_text))
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setOngoing(true)
            .build()
    }

    private companion object {
        const val TAG = "ForegroundService"
        const val CHANNEL_ID = "ProofServiceChannel"
        const val NOTIFICATION_ID = 1
        const val SCAN_RESTART_MS = 5 * 60 * 1_000L
    }
}
