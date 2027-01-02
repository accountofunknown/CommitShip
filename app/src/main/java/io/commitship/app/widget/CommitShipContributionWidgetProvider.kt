package io.commitship.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import io.commitship.app.MainActivity
import io.commitship.app.R

/**
 * Contribution Graph Home Screen Widget showing yearly contribution count and
 * a compact 7-day activity sparkline strip (Stitch Screen #14).
 */
class CommitShipContributionWidgetProvider : AppWidgetProvider() {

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
        private const val PREFS = "commitship_contrib_widget_state"
        private const val KEY_LOGIN = "login"
        private const val KEY_TOTAL = "total_contribs"
        private const val KEY_STRIP = "recent_strip"

        fun updateSnapshot(
            context: Context,
            login: String,
            totalContributions: Int,
            recentCounts: List<Int> = emptyList(),
        ) {
            val strip = if (recentCounts.isEmpty()) {
                "▁ ▂ ▃ ▅ ▆ ▃ ▇"
            } else {
                val blocks = charArrayOf('▁', '▂', '▃', '▄', '▅', '▆', '▇', '█')
                val max = recentCounts.maxOrNull()?.coerceAtLeast(1) ?: 1
                recentCounts.takeLast(14).joinToString(" ") { count ->
                    val idx = ((count.toFloat() / max) * (blocks.size - 1)).toInt().coerceIn(0, blocks.lastIndex)
                    blocks[idx].toString()
                }
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LOGIN, login.ifBlank { "CommitShip" })
                .putInt(KEY_TOTAL, totalContributions)
                .putString(KEY_STRIP, strip)
                .apply()

            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, CommitShipContributionWidgetProvider::class.java),
            )
            if (ids.isNotEmpty()) {
                val views = buildViews(context)
                for (id in ids) manager.updateAppWidget(id, views)
            }
        }

        private fun buildViews(context: Context): RemoteViews {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val login = prefs.getString(KEY_LOGIN, "CommitShip") ?: "CommitShip"
            val total = prefs.getInt(KEY_TOTAL, 0)
            val strip = prefs.getString(KEY_STRIP, "▁ ▂ ▃ ▅ ▆ ▃ ▇") ?: "▁ ▂ ▃ ▅ ▆ ▃ ▇"

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pending = PendingIntent.getActivity(
                context,
                1,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            return RemoteViews(context.packageName, R.layout.widget_contribution_graph).apply {
                setTextViewText(R.id.widget_contrib_title, "@$login • Contributions")
                setTextViewText(R.id.widget_contrib_total, "$total contributions this year")
                setTextViewText(R.id.widget_contrib_strip, strip)
                setOnClickPendingIntent(R.id.widget_contrib_root, pending)
            }
        }
    }
}
