package io.commitship.app.os

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import io.commitship.app.MainActivity
import io.commitship.app.R
import io.commitship.app.security.SecureTokenStore
import io.commitship.app.widget.CommitShipAppWidgetProvider
import io.commitship.core.github.GitHubApiClient
import io.commitship.core.github.GitHubExtendedApi
import kotlinx.coroutines.CancellationException

/**
 * WorkManager periodic background worker (15-minute cadence) that polls `/notifications`,
 * posts unread PR/Mention & CI/Release alerts to CommitShip's notification channels,
 * and refreshes the Home Screen Widget snapshot.
 */
class CommitShipPollWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    @SuppressLint("MissingPermission")
    override suspend fun doWork(): Result {
        val tokenStore = SecureTokenStore(applicationContext)
        val token = tokenStore.getToken()
        if (token.isNullOrBlank()) return Result.success()

        CommitShipNotificationChannels.ensureChannels(applicationContext)
        val api = GitHubApiClient(
            tokenProvider = { token },
            apiBaseUrlProvider = { tokenStore.getActiveApiBaseUrl() },
        )
        val extApi = GitHubExtendedApi(api)

        return try {
            val unread = extApi.listNotifications(includeRead = false, perPage = 15, page = 1)
            CommitShipAppWidgetProvider.updateSnapshot(
                context = applicationContext,
                repoName = unread.firstOrNull()?.repository?.fullName ?: "CommitShip",
                ciStatus = "Synced",
                unreadCount = unread.size,
                contributionsTotal = 0,
            )

            val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    applicationContext,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED

            if (canNotify && unread.isNotEmpty()) {
                val prefs = applicationContext.getSharedPreferences(PREFS_NOTIFIED, Context.MODE_PRIVATE)
                val seen = prefs.getStringSet(KEY_SEEN_IDS, emptySet()).orEmpty().toMutableSet()
                val nm = NotificationManagerCompat.from(applicationContext)
                val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pending = PendingIntent.getActivity(
                    applicationContext,
                    101,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )

                unread.take(5).forEach { item ->
                    if (seen.add(item.id)) {
                        val isCi = item.subject.type.equals("CheckSuite", true) ||
                            item.subject.type.equals("Release", true)
                        val channelId = if (isCi) {
                            CommitShipNotificationChannels.CHANNEL_CI_ALERTS
                        } else {
                            CommitShipNotificationChannels.CHANNEL_PR_REVIEWS
                        }
                        val notif = NotificationCompat.Builder(applicationContext, channelId)
                            .setSmallIcon(R.mipmap.ic_launcher)
                            .setContentTitle(item.repository.fullName.ifBlank { "CommitShip" })
                            .setContentText(item.subject.title)
                            .setContentIntent(pending)
                            .setAutoCancel(true)
                            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                            .build()
                        nm.notify(item.id.hashCode(), notif)
                    }
                }
                prefs.edit().putStringSet(KEY_SEEN_IDS, seen.toList().takeLast(50).toSet()).apply()
            }
            Result.success()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.retry()
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "commitship_bg_notification_poll"
        private const val PREFS_NOTIFIED = "commitship_poll_seen"
        private const val KEY_SEEN_IDS = "seen_ids"
    }
}
