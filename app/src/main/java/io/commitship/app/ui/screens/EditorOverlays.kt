package io.commitship.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.commitship.app.ui.CommitShipUiState
import io.commitship.app.ui.components.StitchSearchBar
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import io.commitship.app.ui.components.BackdropSelectorRow
import io.commitship.app.ui.components.ComposeMarkdownView
import io.commitship.app.ui.components.DelimitedTablePreview
import io.commitship.app.ui.components.JsonStructuredPreview
import io.commitship.app.ui.components.renderBackdropSvgToHtml
import io.commitship.app.ui.editor.CodeSyntaxVisualTransformation
import io.commitship.app.ui.theme.MonoCodeStyle

@Composable
internal fun EditorQuickOpenDialog(
    uiState: CommitShipUiState,
    onSelectPath: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var quickQuery by remember { mutableStateOf("") }
    val allPaths = remember(uiState.remoteTree, uiState.stagedFiles) {
        (uiState.remoteTree.filter { it.type == "blob" }.map { it.path } + uiState.stagedFiles.keys)
            .distinct()
            .sorted()
    }
    val filteredPaths = remember(allPaths, quickQuery) {
        val q = quickQuery.trim()
        if (q.isEmpty()) allPaths.take(40)
        else allPaths.filter { it.contains(q, ignoreCase = true) }.take(40)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick Open File") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StitchSearchBar(
                    query = quickQuery,
                    onQueryChange = { quickQuery = it },
                    placeholder = "Filter by path or filename...",
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                    items(filteredPaths, key = { it }) { path ->
                        TextButton(
                            onClick = { onSelectPath(path) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = path,
                                style = MonoCodeStyle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
internal fun EditorRenameDialog(
    currentPath: String,
    onRename: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var destPath by remember(currentPath) { mutableStateOf(currentPath) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename / Move File") },
        text = {
            OutlinedTextField(
                value = destPath,
                onValueChange = { destPath = it },
                label = { Text("New relative path") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { onRename(destPath) },
                enabled = destPath.isNotBlank() && destPath.trim() != currentPath,
            ) { Text("Rename") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
internal fun EditorJumpToLineDialog(
    totalLines: Int,
    onJump: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var lineInput by remember { mutableStateOf("") }
    val safeTotal = totalLines.coerceAtLeast(1)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Jump to Line") },
        text = {
            OutlinedTextField(
                value = lineInput,
                onValueChange = { lineInput = it.filter(Char::isDigit).take(7) },
                label = { Text("Line number (1–$safeTotal)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { onJump((lineInput.toIntOrNull() ?: 1).coerceIn(1, safeTotal)) },
                enabled = lineInput.isNotBlank(),
            ) { Text("Jump") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditorPreviewBottomSheet(
    fileName: String,
    ext: String,
    sourceText: String,
    isDark: Boolean,
    onOpenUrl: (String) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val isHtml = ext == "html" || ext == "htm"
    val isMarkdown = ext == "md" || ext == "markdown"
    val isSvg = ext == "svg"
    val isDelimited = ext == "csv" || ext == "tsv"
    val isJson = ext == "json" || ext == "jsonl"

    val consoleLogs = remember(sourceText) { mutableStateListOf<String>() }
    var viewportMode by remember { mutableStateOf("Full") }
    var jsEnabled by remember(isHtml) { mutableStateOf(isHtml) }
    var svgBackdrop by remember { mutableStateOf("Checker") }
    var markdownUseNative by remember { mutableStateOf(true) }

    val htmlContent = remember(sourceText, ext, isDark, svgBackdrop) {
        when {
            isMarkdown -> CodeSyntaxVisualTransformation.renderMarkdownToHtml(sourceText, isDark)
            isSvg -> renderBackdropSvgToHtml(sourceText, svgBackdrop)
            else -> sourceText
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Preview · $fileName",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                when {
                    isHtml -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                onClick = { jsEnabled = !jsEnabled },
                                color = if (jsEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                shape = CircleShape,
                                border = if (jsEnabled) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Text(
                                    text = if (jsEnabled) "JS On" else "JS Off",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (jsEnabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                    isSvg -> {
                        BackdropSelectorRow(selected = svgBackdrop, onSelect = { svgBackdrop = it })
                    }
                    isMarkdown -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(true to "Native", false to "WebView").forEach { (nativeFlag, label) ->
                                val active = markdownUseNative == nativeFlag
                                Surface(
                                    onClick = { markdownUseNative = nativeFlag },
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                    shape = CircleShape,
                                    border = if (active) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isHtml || (isMarkdown && !markdownUseNative)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Mobile", "Tablet", "Full").forEach { mode ->
                        FilterChip(
                            selected = viewportMode == mode,
                            onClick = { viewportMode = mode },
                            label = { Text(mode) },
                        )
                    }
                }
            }

            when {
                isMarkdown && markdownUseNative -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 440.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp),
                        ) {
                            ComposeMarkdownView(
                                markdown = sourceText,
                                onOpenUrl = onOpenUrl,
                            )
                        }
                    }
                }
                isDelimited -> {
                    DelimitedTablePreview(
                        sourceText = sourceText,
                        delimiter = if (ext == "tsv") '\t' else ',',
                    )
                }
                isJson -> {
                    JsonStructuredPreview(
                        sourceText = sourceText,
                        isJsonLines = ext == "jsonl",
                    )
                }
                else -> {
                    val previewModifier = when (viewportMode) {
                        "Mobile" -> Modifier.fillMaxWidth().widthIn(max = 340.dp).height(400.dp).align(Alignment.CenterHorizontally)
                        "Tablet" -> Modifier.fillMaxWidth().widthIn(max = 520.dp).height(400.dp).align(Alignment.CenterHorizontally)
                        else -> Modifier.fillMaxWidth().height(400.dp)
                    }
                    SandboxedHtmlPreview(
                        html = htmlContent,
                        enableJs = isHtml && jsEnabled,
                        onConsoleMessage = { msg ->
                            if (consoleLogs.size >= 200) {
                                consoleLogs.removeAt(0)
                            }
                            consoleLogs.add(msg)
                        },
                        modifier = previewModifier,
                    )
                    if (isHtml) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("JS Console (${consoleLogs.size})", style = MonoCodeStyle)
                                    if (consoleLogs.isNotEmpty()) {
                                        TextButton(onClick = { consoleLogs.clear() }) {
                                            Text("Clear")
                                        }
                                    }
                                }
                                if (consoleLogs.isEmpty()) {
                                    Text(
                                        text = "No console output yet.",
                                        style = MonoCodeStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 90.dp)
                                            .verticalScroll(rememberScrollState()),
                                    ) {
                                        consoleLogs.forEach { entry ->
                                            Text(entry, style = MonoCodeStyle)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
internal fun AccessoryKey(
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MonoCodeStyle,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}
