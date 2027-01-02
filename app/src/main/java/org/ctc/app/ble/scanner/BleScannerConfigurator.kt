package org.ctc.app.ble.scanner

import org.ctc.app.ble.listener.BleScanListener

class BleScannerConfigurator(
    private val scanner: BleScanner,
    private val listeners: List<BleScanListener>
) {
    fun configure() {
        listeners.forEach { scanner.addListener(it) }
    }
}