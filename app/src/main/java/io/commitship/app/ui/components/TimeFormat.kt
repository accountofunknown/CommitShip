package io.commitship.app.ui.components

import java.time.Duration
import java.time.Instant

fun formatRelativeTime(isoTimestamp: String?): String {
    if (isoTimestamp.isNullOrBlank()) return ""
    val instant = runCatching { Instant.parse(isoTimestamp.trim()) }.getOrNull()
        ?: return isoTimestamp.take(10)
    val seconds = Duration.between(instant, Instant.now()).seconds
    return when {
        seconds < 60 -> "Just now"
        seconds < 3600 -> "${seconds / 60}m ago"
        seconds < 86_400 -> "${seconds / 3600}h ago"
        seconds < 30 * 86_400L -> "${seconds / 86_400}d ago"
        else -> isoTimestamp.take(10)
    }
}
