package org.ctc.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat

enum class AppPermission(
    @StringRes val title: Int,
    @StringRes val reason: Int,
    val permissions: List<String>
) {
    CAMERA(
        R.string.permission_camera,
        R.string.permission_camera_reason,
        listOf(Manifest.permission.CAMERA)
    ),
    LOCATION(
        R.string.permission_location,
        R.string.permission_location_reason,
        listOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    ),
    NEARBY_DEVICES(
        R.string.permission_nearby,
        R.string.permission_nearby_reason,
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) emptyList() else listOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_ADVERTISE
        )
    );

    fun isGranted(context: Context): Boolean = permissions.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    companion object {
        val required: List<AppPermission> = entries

        fun missing(context: Context): List<AppPermission> = required.filterNot { it.isGranted(context) }

        fun allGranted(context: Context): Boolean = missing(context).isEmpty()
    }
}
