package org.ctc.app.crash

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.Process
import android.util.Log
import androidx.core.content.edit
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import org.ctc.app.BuildConfig
import java.io.File
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

object CrashReporter {
    private const val TAG = "CrashReporter"
    private const val PREFS = "crash_reporter"
    private const val LAST_EXIT = "last_exit"
    private const val MAX_REPORTS = 20
    private const val MAX_EXITS = 16
    private const val MAX_TRACE_CHARS = 60_000
    private const val LOG_LINES = 200
    private const val LOG_TIMEOUT_MS = 2_000L

    fun install(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { save(context, "crash", "Thread: ${thread.name}\n\n${Log.getStackTraceString(error).ifEmpty { "$error" }}") }
            previous?.uncaughtException(thread, error)
        }
        thread(name = "CrashReporter") {
            runCatching {
                collectSystemExits(context)
                if (reports(context).isNotEmpty()) scheduleUpload(context)
            }.onFailure { Log.w(TAG, "Could not collect crash reports", it) }
        }
    }

    fun report(context: Context, error: Throwable) {
        Log.e(TAG, "Unexpected error", error)
        runCatching {
            save(context, "error", Log.getStackTraceString(error).ifEmpty { "$error" })
            scheduleUpload(context)
        }
    }

    fun reports(context: Context): List<File> =
        directory(context).listFiles { file -> file.extension == "txt" }.orEmpty().sortedBy { it.name }

    private fun directory(context: Context) = File(context.filesDir, "crash-reports").apply { mkdirs() }

    private fun save(context: Context, kind: String, details: String, at: Instant = Instant.now(), pid: Int = Process.myPid()) {
        val header = """
            Kind: $kind
            Time: $at
            App: ${BuildConfig.VERSION_NAME}
            Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})
        """.trimIndent()
        val file = File(directory(context), "${at.toEpochMilli()}-$kind.txt")
        file.writeText("$header\n$details\n")
        file.appendText("\nLog:\n${log(pid)}\n")
        reports(context).dropLast(MAX_REPORTS).forEach { it.delete() }
    }

    private fun log(pid: Int): String = runCatching {
        val process = ProcessBuilder("logcat", "-d", "-t", "$LOG_LINES", "--pid", "$pid").redirectErrorStream(true).start()
        thread {
            if (!process.waitFor(LOG_TIMEOUT_MS, TimeUnit.MILLISECONDS)) process.destroyForcibly()
        }
        process.inputStream.bufferedReader().use { it.readText() }
    }.getOrElse { "not available: $it" }

    private fun collectSystemExits(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val last = prefs.getLong(LAST_EXIT, 0)
        val exits = context.getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(null, 0, MAX_EXITS)
            .filter { it.timestamp > last }
        exits.forEach { exit ->
            val kind = kind(exit.reason, firstRun = last == 0L) ?: return@forEach
            save(context, kind, describe(exit), Instant.ofEpochMilli(exit.timestamp), exit.pid)
        }
        exits.maxOfOrNull { it.timestamp }?.let { prefs.edit { putLong(LAST_EXIT, it) } }
    }

    private fun kind(reason: Int, firstRun: Boolean): String? = when (reason) {
        ApplicationExitInfo.REASON_ANR -> "freeze"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "native-crash"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "low-memory"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "resource-usage"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "start-failure"
        ApplicationExitInfo.REASON_CRASH -> if (firstRun) "old-crash" else null
        else -> null
    }

    private fun describe(exit: ApplicationExitInfo): String {
        val trace = if (exit.reason == ApplicationExitInfo.REASON_ANR) {
            exit.traceInputStream?.bufferedReader()?.use { it.readText().take(MAX_TRACE_CHARS) }
        } else {
            null
        }
        return "Description: ${exit.description}\nImportance: ${exit.importance}\n" +
            "Memory: ${exit.pss} kB PSS, ${exit.rss} kB RSS\n\n${trace.orEmpty()}"
    }

    private fun scheduleUpload(context: Context) {
        val request = OneTimeWorkRequestBuilder<CrashReportWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("crash_reports", ExistingWorkPolicy.REPLACE, request)
    }
}
