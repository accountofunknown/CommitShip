package io.commitship.app.ui.components

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

private val FRACTIONAL_SECONDS_REGEX = Regex("""(\.\d+)(?=[Zz]|[+-]\d{2}:?\d{2}$)""")

fun formatRelativeTime(isoTimestamp: String?): String {
    if (isoTimestamp.isNullOrBlank()) return ""
    val epochMillis = parseIsoEpochMillis(isoTimestamp) ?: return isoTimestamp.take(10)
    val seconds = (System.currentTimeMillis() - epochMillis) / 1000L
    return when {
        seconds < 60 -> "Just now"
        seconds < 3600 -> "${seconds / 60}m ago"
        seconds < 86_400 -> "${seconds / 3600}h ago"
        seconds < 30 * 86_400L -> "${seconds / 86_400}d ago"
        else -> isoTimestamp.take(10)
    }
}

private fun parseIsoEpochMillis(raw: String): Long? {
    val trimmed = raw.trim()
    val normalized = FRACTIONAL_SECONDS_REGEX.replace(trimmed, "")
    val utcPattern = if (normalized.endsWith("Z", ignoreCase = true)) {
        "yyyy-MM-dd'T'HH:mm:ss'Z'"
    } else {
        null
    }
    if (utcPattern != null) {
        return runCatching {
            SimpleDateFormat(utcPattern, Locale.US).apply {
                isLenient = false
                timeZone = TimeZone.getTimeZone("UTC")
            }.parse(normalized.uppercase(Locale.US))?.time
        }.getOrNull()
    }
    // Fallback for explicit numeric offsets like +00:00 or -05:00 (API 24+ supports 'XXX')
    val compactOffset = normalized.replace(Regex("""([+-]\d{2}):(\d{2})$"""), "$1$2")
    return runCatching {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("UTC")
        }.parse(compactOffset)?.time
    }.getOrNull()
}
