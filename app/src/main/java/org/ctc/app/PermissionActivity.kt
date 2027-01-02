package org.ctc.app

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import org.ctc.app.databinding.ActivityPermissionBinding
import org.ctc.app.databinding.ItemPermissionBinding

class PermissionActivity : AppCompatActivity() {
    private lateinit var binding: ActivityPermissionBinding
    private var needsSettings = false

    private val permissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            needsSettings = AppPermission.missing(this).any(::isBlocked)
            render()
        }

    private val bluetoothRequest =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { render() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        needsSettings = savedInstanceState?.getBoolean(STATE_NEEDS_SETTINGS) ?: false
        binding = ActivityPermissionBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.buttonGrantPermissions.setOnClickListener {
            when {
                needsSettings -> openSettings()
                !AppPermission.allGranted(this) -> requestPermissions()
                else -> enableBluetooth()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_NEEDS_SETTINGS, needsSettings)
    }

    fun render() {
        if (isFinishing || !::binding.isInitialized) return
        val permissionsGranted = AppPermission.allGranted(this)
        if (permissionsGranted && PermissionGate.isBluetoothOn(this)) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }

        binding.permissionList.removeAllViews()
        AppPermission.required.forEach { permission ->
            val granted = permission.isGranted(this)
            addItem(
                permission.title, permission.reason, granted,
                if (granted) R.string.permission_granted else R.string.permission_missing
            )
        }
        val bluetoothOn = PermissionGate.isBluetoothOn(this)
        addItem(
            R.string.bluetooth_title, R.string.bluetooth_reason, bluetoothOn,
            if (bluetoothOn) R.string.bluetooth_on else R.string.bluetooth_off
        )
        binding.permissionHint.setText(
            if (needsSettings) R.string.permissions_settings_hint else R.string.permissions_rationale_app
        )
        binding.buttonGrantPermissions.setText(
            when {
                needsSettings -> R.string.permissions_open_settings
                !permissionsGranted -> R.string.grant_permissions
                else -> R.string.bluetooth_enable
            }
        )
    }

    private fun addItem(title: Int, reason: Int, ok: Boolean, state: Int) {
        val item = ItemPermissionBinding.inflate(layoutInflater, binding.permissionList, true)
        item.permissionTitle.setText(title)
        item.permissionReason.setText(reason)
        item.permissionState.setText(state)
        item.permissionState.setTextColor(
            ContextCompat.getColor(this, if (ok) R.color.permission_granted else R.color.permission_missing)
        )
    }

    @SuppressLint("MissingPermission")
    private fun enableBluetooth() {
        bluetoothRequest.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
    }

    // Android only shows the precise location dialog when fine and coarse are requested together.
    private fun requestPermissions() {
        permissionRequest.launch(
            AppPermission.missing(this).flatMap { it.permissions }.toTypedArray()
        )
    }

    private fun isBlocked(permission: AppPermission): Boolean = permission.permissions.any {
        ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED &&
            !shouldShowRequestPermissionRationale(it)
    }

    private fun openSettings() {
        startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null)
            )
        )
    }

    private companion object {
        const val STATE_NEEDS_SETTINGS = "needsSettings"
    }
}
