package io.commitship.app.ui.screens

import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.commitship.app.ui.DiffViewerState
import io.commitship.app.ui.theme.LocalDiffColors
import io.commitship.app.ui.theme.MonoCodeStyle
import io.commitship.app.ui.theme.MonoPathStyle
import io.commitship.core.git.DiffLineKind
import io.commitship.core.git.UnifiedDiffResult
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiffViewerSheet(
    state: DiffViewerState,
    onDismiss: () -> Unit,
) {
    val diffColors = LocalDiffColors.current
    val horizontalScroll = rememberScrollState()

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(
                text = state.item.path,
                style = MonoPathStyle,
            )
            Text(
                text = "Mode ${state.item.targetMode} · ${state.item.changeType.name}",
                style = MonoCodeStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))

            when {
                state.loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
                state.error != null -> {
                    Text(
                        text = state.error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                state.result is UnifiedDiffResult.Binary -> {
                    Text(
                        text = "Binary file (${state.result.oldSizeBytes} B -> ${state.result.newSizeBytes} B). Line diff unavailable.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                state.result is UnifiedDiffResult.Text -> {
                    val textDiff = state.result
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("+${textDiff.additions}", color = diffColors.addedFg, style = MonoCodeStyle)
                        Text("-${textDiff.deletions}", color = diffColors.deletedFg, style = MonoCodeStyle)
                        if (textDiff.truncated) {
                            Text(
                                text = "(Large file preview truncated)",
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))

                    if (textDiff.lines.isEmpty()) {
                        Text(
                            text = "No text content changes (file mode or metadata only).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        val maxLineChars = remember(textDiff.lines) {
                            textDiff.lines.maxOfOrNull { it.text.length } ?: 0
                        }
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 460.dp),
                        ) {
                            val contentWidth = maxOf(maxWidth, (maxLineChars * 7.8f + 120f).dp)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(horizontalScroll),
                            ) {
                                LazyColumn(
                                    modifier = Modifier
                                        .width(contentWidth)
                                        .heightIn(max = 460.dp),
                                ) {
                                    itemsIndexed(
                                        items = textDiff.lines,
                                        key = { idx, line -> "${idx}_${line.kind.name}_${line.oldLineNumber}_${line.newLineNumber}" },
                                    ) { _, line ->
                                        val (bg, fg, prefix) = when (line.kind) {
                                            DiffLineKind.ADDED -> Triple(diffColors.addedBg, diffColors.addedFg, "+")
                                            DiffLineKind.REMOVED -> Triple(diffColors.deletedBg, diffColors.deletedFg, "-")
                                            DiffLineKind.HUNK_HEADER -> Triple(
                                                MaterialTheme.colorScheme.surfaceVariant,
                                                MaterialTheme.colorScheme.primary,
                                                " ",
                                            )
                                            DiffLineKind.CONTEXT -> Triple(
                                                Color.Transparent,
                                                MaterialTheme.colorScheme.onSurface,
                                                " ",
                                            )
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(bg)
                                                .padding(horizontal = 6.dp, vertical = 1.dp),
                                        ) {
                                    val lineNo = when (line.kind) {
                                        DiffLineKind.HUNK_HEADER -> "         "
                                        else -> String.format(
                                            Locale.US,
                                            "%4s %4s",
                                            line.oldLineNumber?.toString().orEmpty(),
                                            line.newLineNumber?.toString().orEmpty(),
                                        )
                                    }
                                    Text(
                                        text = lineNo,
                                        style = MonoCodeStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        softWrap = false,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = "$prefix${line.text}",
                                                style = MonoCodeStyle,
                                                color = fg,
                                                softWrap = false,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
