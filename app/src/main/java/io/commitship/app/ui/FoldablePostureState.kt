package io.commitship.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch

data class FoldablePostureInfo(
    val isFoldableDevice: Boolean = false,
    val isBookPosture: Boolean = false,
    val isTabletopPosture: Boolean = false,
    val label: String = "Flat",
)

/**
 * Observes Jetpack WindowManager [FoldingFeature] hinge posture for foldable devices.
 */
@Composable
fun rememberFoldablePosture(): State<FoldablePostureInfo> {
    val context = LocalContext.current
    return produceState(initialValue = FoldablePostureInfo(), key1 = context) {
        val activity = context.findActivity() ?: return@produceState
        try {
            WindowInfoTracker.getOrCreate(activity)
                .windowLayoutInfo(activity)
                .catch { /* non-foldable or unsupported window environment */ }
                .collect { info ->
                    val fold = info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()
                    value = when {
                        fold == null -> FoldablePostureInfo(label = "Flat")
                        fold.state == FoldingFeature.State.HALF_OPENED &&
                            fold.orientation == FoldingFeature.Orientation.VERTICAL ->
                            FoldablePostureInfo(
                                isFoldableDevice = true,
                                isBookPosture = true,
                                label = "Book · Hinge",
                            )
                        fold.state == FoldingFeature.State.HALF_OPENED &&
                            fold.orientation == FoldingFeature.Orientation.HORIZONTAL ->
                            FoldablePostureInfo(
                                isFoldableDevice = true,
                                isTabletopPosture = true,
                                label = "Tabletop · 90°",
                            )
                        else -> FoldablePostureInfo(
                            isFoldableDevice = true,
                            label = "Foldable Flat · 180°",
                        )
                    }
                }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            /* non-foldable or unsupported OEM WindowManager extension */
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
