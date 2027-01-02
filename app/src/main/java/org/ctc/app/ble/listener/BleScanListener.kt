package org.ctc.app.ble.listener

import android.bluetooth.BluetoothDevice

interface BleScanListener : (ByteArray, BluetoothDevice) -> Unit