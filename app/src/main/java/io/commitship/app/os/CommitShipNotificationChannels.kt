package io.commitship.app.os

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * Registers CommitShip's two Android notification channels (PR Reviews & Mentions,
 * CI Failures & Releases) and schedules/cancels the real 15-minute WorkManager poll.
 */
object CommitShipNotificationChannels {
    const val CHANNEL_PR_REVIEWS = "commitship_pr_reviews"
    const val CHANNEL_CI_ALERTS = "commitship_ci_alerts"
    private const val PREFS_NAME = "commitship_notif_prefs"
    private const val KEY_POLL_ENABLED = "poll_15m_enabled"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val prChannel = NotificationChannel(
            CHANNEL_PR_REVIEWS,
            "PR Reviews & Mentions",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Pull request review requests, comments, and @mentions"
        }
        val ciChannel = NotificationChannel(
            CHANNEL_CI_ALERTS,
            "CI Failures & Releases",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "GitHub Actions workflow failures, deployment approvals, and releases"
        }
        nm.createNotificationChannel(prChannel)
        nm.createNotificationChannel(ciChannel)
    }

    fun isBackgroundPollEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_POLL_ENABLED, false)

    fun setBackgroundPollEnabled(context: Context, enabled: Boolean) {
        ensureChannels(context)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_POLL_ENABLED, enabled)
            .apply()

        runCatching {
            val wm = WorkManager.getInstance(context.applicationContext)
            if (enabled) {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val req = PeriodicWorkRequestBuilder<CommitShipPollWorker>(15, TimeUnit.MINUTES)
                    .setConstraints(constraints)
                    .build()
                wm.enqueueUniquePeriodicWork(
                    CommitShipPollWorker.UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    req,
                )
            } else {
                wm.cancelUniqueWork(CommitShipPollWorker.UNIQUE_WORK_NAME)
            }
        }
    }
}
