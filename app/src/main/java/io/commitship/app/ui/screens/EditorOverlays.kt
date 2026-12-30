package io.commitship.app.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.WrapText
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.commitship.app.data.ThemePreference
import io.commitship.app.ui.CommitShipUiState
import io.commitship.app.ui.EditorSessionState
import io.commitship.app.ui.editor.CodeSyntaxVisualTransformation
import io.commitship.app.ui.editor.EditorColorTheme
import io.commitship.app.ui.editor.syntaxPaletteForTheme
import io.commitship.app.ui.theme.MonoCodeStyle
import io.commitship.app.ui.theme.MonoPathStyle
import io.commitship.core.git.EditorTextActions

private val QUICK_SYMBOLS = listOf(
    "Tab" to "    ",
    "{" to "{",
    "}" to "}",
    "(" to "(",
    ")" to ")",
    "[" to "[",
    "]" to "]",
    "<" to "<",
    ">" to ">",
    "=" to "=",
    "\"" to "\"",
    "'" to "'",
    ":" to ":",
    ";" to ";",
    "/" to "/",
    "_" to "_",
    "-" to "-",
    "$" to "$",
)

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
                OutlinedTextField(
                    value = quickQuery,
                    onValueChange = { quickQuery = it },
                    label = { Text("Filter by path or filename") },
                    singleLine = true,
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
    onJump: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var lineInput by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Jump to Line") },
        text = {
            OutlinedTextField(
                value = lineInput,
                onValueChange = { lineInput = it.filter(Char::isDigit) },
                label = { Text("Line number") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { onJump(lineInput.toIntOrNull() ?: 1) },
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
    onDismiss: () -> Unit,
) {
    val consoleLogs = remember(sourceText) { mutableStateListOf<String>() }
    var viewportMode by remember { mutableStateOf("Full") }
    val htmlContent = remember(sourceText, ext, isDark) {
        when (ext) {
            "md", "markdown" -> CodeSyntaxVisualTransformation.renderMarkdownToHtml(sourceText, isDark)
            "svg" -> CodeSyntaxVisualTransformation.renderSvgToHtml(sourceText, isDark)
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
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("Mobile", "Tablet", "Full").forEach { mode ->
                        FilterChip(
                            selected = viewportMode == mode,
                            onClick = { viewportMode = mode },
                            label = { Text(mode) },
                        )
                    }
                }
            }
            val previewModifier = when (viewportMode) {
                "Mobile" -> Modifier.width(340.dp).height(400.dp).align(Alignment.CenterHorizontally)
                "Tablet" -> Modifier.width(520.dp).height(400.dp).align(Alignment.CenterHorizontally)
                else -> Modifier.fillMaxWidth().height(400.dp)
            }
            SandboxedHtmlPreview(
                html = htmlContent,
                enableJs = ext == "html" || ext == "htm",
                onConsoleMessage = { msg -> consoleLogs.add(msg) },
                modifier = previewModifier,
            )
            if (ext == "html" || ext == "htm") {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text("JS Console (${consoleLogs.size})", style = MonoCodeStyle)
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
