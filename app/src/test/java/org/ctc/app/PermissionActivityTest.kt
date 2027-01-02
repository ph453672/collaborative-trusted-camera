package org.ctc.app

import android.Manifest
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
class PermissionActivityTest {
    private val app = context as Application
    private val adapter get() = shadowOf(context.getSystemService(BluetoothManager::class.java).adapter)
    private lateinit var controller: ActivityController<PermissionActivity>
    private val activity get() = controller.get()
    private val button get() = activity.findViewById<Button>(R.id.buttonGrantPermissions)

    private val location = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    private val nearby = arrayOf(
        Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE
    )

    private fun open(bluetooth: Boolean = true) {
        adapter.setEnabled(bluetooth)
        controller = Robolectric.buildActivity(PermissionActivity::class.java).setup()
    }

    private fun grantAll() = shadowOf(app).grantPermissions(Manifest.permission.CAMERA, *location, *nearby)

    @Test
    fun `lets nobody in without all permissions`() {
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA, *location)
        open()
        assertFalse(activity.isFinishing)
        assertEquals(activity.getString(R.string.grant_permissions), button.text)
        assertEquals(listOf(AppPermission.NEARBY_DEVICES), AppPermission.missing(activity))
    }

    @Test
    fun `an approximate location is not enough`() {
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA, Manifest.permission.ACCESS_COARSE_LOCATION, *nearby)
        open()
        assertFalse(activity.isFinishing)
        button.performClick()
        assertTrue(Manifest.permission.ACCESS_FINE_LOCATION in shadowOf(activity).lastRequestedPermission.requestedPermissions)
    }

    @Test
    fun `opens the app as soon as everything is there`() {
        open(bluetooth = false)
        grantAll()
        controller.pause().resume()
        assertEquals(activity.getString(R.string.bluetooth_enable), button.text)
        button.performClick()
        assertEquals(BluetoothAdapter.ACTION_REQUEST_ENABLE, shadowOf(activity).nextStartedActivity.action)

        adapter.setEnabled(true)
        controller.pause().resume()
        assertTrue(activity.isFinishing)
        assertEquals(MainActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
    }

    @Test
    fun `leads to the settings if Android no longer asks`() {
        open()
        button.performClick()
        val request = shadowOf(activity).lastRequestedPermission
        activity.onRequestPermissionsResult(
            request.requestCode, request.requestedPermissions, IntArray(request.requestedPermissions.size) { -1 }
        )
        ShadowLooper.idleMainLooper()
        assertEquals(activity.getString(R.string.permissions_open_settings), button.text)
        assertEquals(activity.getString(R.string.permissions_settings_hint), activity.findViewById<TextView>(R.id.permissionHint).text)
        while (shadowOf(activity).nextStartedActivity != null) Unit
        button.performClick()
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, shadowOf(activity).nextStartedActivity.action)
    }

    @Test
    @Config(sdk = [34])
    fun `Bluetooth going off sends an open page back here`() {
        grantAll()
        adapter.setEnabled(true)
        PermissionGate.register(app)
        val page = Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        assertNull(shadowOf(page).nextStartedActivity)

        adapter.setEnabled(false)
        app.sendBroadcast(Intent(BluetoothAdapter.ACTION_STATE_CHANGED))
        ShadowLooper.idleMainLooper()
        val next = shadowOf(page).nextStartedActivity
        assertEquals(PermissionActivity::class.java.name, next.component!!.className)
        assertTrue(next.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK != 0)
    }
}
