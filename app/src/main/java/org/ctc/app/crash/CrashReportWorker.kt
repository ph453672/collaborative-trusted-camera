package org.ctc.app.crash

import android.content.Context
import android.util.Log
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.ctc.app.conf.ApiClientConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import org.koin.core.qualifier.named
import java.io.IOException

class CrashReportWorker(context: Context, params: WorkerParameters) : Worker(context, params), KoinComponent {
    private val client: OkHttpClient by inject(named("backendClient"))

    override fun doWork(): Result = try {
        CrashReporter.reports(applicationContext).forEach { file ->
            val request = Request.Builder()
                .url("${ApiClientConfig.apiUrl}/crash-reports")
                .post(file.asRequestBody("text/plain; charset=utf-8".toMediaType()))
                .build()
            client.newCall(request).execute().use { response ->
                when {
                    response.isSuccessful || response.code == HTTP_TOO_LARGE -> file.delete()
                    else -> throw IOException("Server response: ${response.code}")
                }
            }
        }
        Result.success()
    } catch (e: IOException) {
        Log.w("CrashReportWorker", "Crash reports not sent: ${e.message}")
        Result.retry()
    }

    private companion object {
        const val HTTP_TOO_LARGE = 413
    }
}
