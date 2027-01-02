package io.commitship.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import io.commitship.app.MainActivity
import io.commitship.app.R

/**
 * Home Screen Widget showing active repository, CI status, unread notifications,
 * and yearly contribution count (Stitch Screen #14).
 */
class CommitShipAppWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val views = buildViews(context)
        for (widgetId in appWidgetIds) {
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }

    companion object {
        private const val PREFS = "commitship_widget_state"
        private const val KEY_REPO = "repo"
        private const val KEY_CI = "ci_status"
        private const val KEY_UNREAD = "unread_count"
        private const val KEY_CONTRIBS = "contrib_total"

        fun updateSnapshot(
            context: Context,
            repoName: String,
            ciStatus: String,
            unreadCount: Int,
            contributionsTotal: Int,
        ) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_REPO, repoName)
                .putString(KEY_CI, ciStatus)
                .putInt(KEY_UNREAD, unreadCount)
                .putInt(KEY_CONTRIBS, contributionsTotal)
                .apply()

            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, CommitShipAppWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                val views = buildViews(context)
                for (id in ids) manager.updateAppWidget(id, views)
            }
        }


        fun requestPinWidget(context: Context, providerClass: Class<out AppWidgetProvider>): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            val manager = AppWidgetManager.getInstance(context)
            if (!manager.isRequestPinAppWidgetSupported) return false
            val component = ComponentName(context, providerClass)
            return manager.requestPinAppWidget(component, null, null)
        }

        private fun buildViews(context: Context): RemoteViews {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val repo = prefs.getString(KEY_REPO, "CommitShip") ?: "CommitShip"
            val ci = prefs.getString(KEY_CI, "CI Ready") ?: "CI Ready"
            val unread = prefs.getInt(KEY_UNREAD, 0)
            val contribs = prefs.getInt(KEY_CONTRIBS, 0)

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pending = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            return RemoteViews(context.packageName, R.layout.widget_commitship).apply {
                setTextViewText(R.id.widget_repo_title, repo)
                setTextViewText(R.id.widget_ci_status, "CI: $ci")
                setTextViewText(R.id.widget_metrics, "Unread: $unread  •  Contributions: $contribs")
                setOnClickPendingIntent(R.id.widget_root, pending)
            }
        }
    }
}
