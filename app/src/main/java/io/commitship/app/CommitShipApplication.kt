package io.commitship.app

import android.app.Application
import android.content.Intent
import android.os.Build
import android.os.Process
import android.util.Log
import java.io.File

/**
 * Installs a lightweight uncaught-exception handler before any Activity starts so
 * launch-time crashes surface an actionable, copyable stack trace instead of silently closing.
 */
class CommitShipApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val report = buildCrashReport(thread, throwable)
            runCatching {
                File(filesDir, CRASH_LOG_FILE).writeText(report)
            }
            val launched = runCatching {
                val intent = Intent(this, CrashReportActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TASK or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION,
                    )
                    putExtra(CrashReportActivity.EXTRA_STACK_TRACE, report)
                }
                startActivity(intent)
                true
            }.getOrDefault(false)

            if (launched) {
                Process.killProcess(Process.myPid())
            } else {
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    private fun buildCrashReport(thread: Thread, throwable: Throwable): String {
        val header = buildString {
            appendLine("CommitShip ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Thread: ${thread.name}")
            appendLine()
        }
        return header + Log.getStackTraceString(throwable)
    }

    companion object {
        const val CRASH_LOG_FILE = "last_crash.txt"
    }
}
