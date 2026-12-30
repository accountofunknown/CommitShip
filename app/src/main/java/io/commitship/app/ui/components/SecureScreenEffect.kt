package io.commitship.app.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import java.util.WeakHashMap

private val secureWindowRefCounts = WeakHashMap<Window, Int>()

/**
 * Applies WindowManager.LayoutParams.FLAG_SECURE while sensitive screens (PAT Login / Settings)
 * are visible, preventing screenshots and recent-apps thumbnail leaks.
 * Reference-counted per Window so overlapping secure screens never prematurely clear FLAG_SECURE.
 */
@Composable
fun SecureScreenEffect(enabled: Boolean = true) {
    val context = LocalContext.current
    DisposableEffect(context, enabled) {
        val window = context.findActivity()?.window
        if (enabled && window != null) {
            val count = (secureWindowRefCounts[window] ?: 0) + 1
            secureWindowRefCounts[window] = count
            if (count == 1) {
                window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
        onDispose {
            if (enabled && window != null) {
                val remaining = ((secureWindowRefCounts[window] ?: 1) - 1).coerceAtLeast(0)
                if (remaining == 0) {
                    secureWindowRefCounts.remove(window)
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    secureWindowRefCounts[window] = remaining
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
