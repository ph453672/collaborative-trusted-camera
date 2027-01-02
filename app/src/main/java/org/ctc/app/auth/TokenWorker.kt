package org.ctc.app.auth

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy.UPDATE
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.io.IOException
import java.util.concurrent.TimeUnit.MINUTES

class TokenWorker(context: Context, params: WorkerParameters) : Worker(context, params), KoinComponent {
    private val tokenRefresher: TokenRefresher by inject()

    override fun doWork(): Result = try {
        tokenRefresher.keepAlive()
        Result.success()
    } catch (e: IOException) {
        Log.w(TAG, "Token not renewed: ${e.message}")
        Result.retry()
    }

    companion object {
        private const val TAG = "TokenWorker"

        fun startPeriodicRefreshTokenTask(context: Context) {
            val request = PeriodicWorkRequest.Builder(TokenWorker::class.java, 15, MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("keycloak_refresh_token_worker", UPDATE, request)
        }
    }
}
