package org.ctc.app.witness

import android.bluetooth.BluetoothDevice

class ProofRequestEntry(val requestTag: Long, var device: BluetoothDevice) {
    var lastSeen = 0L
    var attempts = 0
    var nextAttempt = 0L
    var repeated = false
    var assignedAt: Long? = null
    var refused = 0
}
