package org.ctc.app.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.annotation.WorkerThread
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.tasks.Tasks
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

@SuppressLint("MissingPermission")
class LocationManager(context: Context) {
    private val client = LocationServices.getFusedLocationProviderClient(context)

    @Volatile
    private var latest: Location? = null

    private val updates = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let { latest = it }
        }
    }

    fun startUpdates() {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, UPDATE_INTERVAL_MS).build()
        client.requestLocationUpdates(request, updates, Looper.getMainLooper())
    }

    fun stopUpdates() {
        client.removeLocationUpdates(updates)
    }

    @WorkerThread
    fun getLocation(timeoutMillis: Long = TIMEOUT_MS): Pair<Double, Double>? {
        val location = latest?.takeIf { it.isYoungerThan(FRESH_MS) }
            ?: requestLocation(timeoutMillis)?.also { latest = it }
            ?: latest?.takeIf { it.isYoungerThan(USABLE_MS) }
        return location?.let { it.latitude to it.longitude }
    }

    private fun requestLocation(timeoutMillis: Long): Location? {
        val request = CurrentLocationRequest.Builder()
            .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
            .setMaxUpdateAgeMillis(FRESH_MS)
            .setDurationMillis(timeoutMillis)
            .build()
        val cancellation = CancellationTokenSource()
        return try {
            Tasks.await(client.getCurrentLocation(request, cancellation.token), timeoutMillis, TimeUnit.MILLISECONDS)
        } catch (e: ExecutionException) {
            Log.w(TAG, "No location: ${e.cause?.message}")
            null
        } catch (e: TimeoutException) {
            Log.w(TAG, "No location within $timeoutMillis ms")
            null
        } finally {
            cancellation.cancel()
        }
    }

    private fun Location.isYoungerThan(millis: Long) =
        SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos < millis * 1_000_000

    private companion object {
        const val TAG = "LocationManager"
        const val UPDATE_INTERVAL_MS = 15_000L
        const val FRESH_MS = 60_000L
        const val USABLE_MS = 5 * 60_000L
        const val TIMEOUT_MS = 5_000L
    }
}
