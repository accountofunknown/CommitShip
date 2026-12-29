package io.commitship.app.ui.screens

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Folder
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
import androidx.compose.ui.viewinterop.AndroidView
import io.commitship.app.data.ThemePreference
import io.commitship.app.ui.CommitShipUiState
import io.commitship.app.ui.EditorSessionState
import io.commitship.app.ui.editor.CodeSyntaxVisualTransformation
import io.commitship.app.ui.editor.EditorColorTheme
import io.commitship.app.ui.editor.syntaxPaletteForTheme
import io.commitship.app.ui.theme.LocalDiffColors
import io.commitship.app.ui.theme.MonoCodeStyle
import io.commitship.app.ui.theme.MonoPathStyle
import io.commitship.core.git.EditorTextActions

private data class ExplorerEntry(
    val name: String,
    val fullPath: String,
    val isDirectory: Boolean,
    val badge: String? = null,
)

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
fun EditorScreen(
    uiState: CommitShipUiState,
    onOpenFile: (String) -> Unit,
    onCreateNewFile: (String, String) -> Unit,
    onDeleteFile: (String) -> Unit,
    onSaveEditorContent: (path: String, content: String) -> Unit,
    onCloseTab: (String) -> Unit,
    onCloseEditor: () -> Unit,
    onExportStagedZip: (Uri) -> Unit,
    onToggleZenMode: () -> Unit,
) {
    val repo = uiState.selectedRepo
    if (repo == null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                text = "Select a repository from the Repos tab to browse and edit files.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val session = uiState.editorSession
    if (session != null) {
        CodeEditorWorkspace(
            uiState = uiState,
            session = session,
            onSwitchTab = onOpenFile,
            onCloseTab = onCloseTab,
            onSave = { content -> onSaveEditorContent(session.path, content) },
            onClose = onCloseEditor,
            onToggleZenMode = onToggleZenMode,
        )
    } else {
        RepoFileExplorer(
            uiState = uiState,
            onOpenFile = onOpenFile,
            onCreateNewFile = onCreateNewFile,
            onDeleteFile = onDeleteFile,
            onExportStagedZip = onExportStagedZip,
        )
    }
}

@Composable
private fun RepoFileExplorer(
    uiState: CommitShipUiState,
    onOpenFile: (String) -> Unit,
    onCreateNewFile: (String, String) -> Unit,
    onDeleteFile: (String) -> Unit,
    onExportStagedZip: (Uri) -> Unit,
) {
    var currentDir by remember(uiState.selectedRepo?.fullName) { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var showTemplatesDialog by remember { mutableStateOf(false) }
    var deleteConfirmPath by remember { mutableStateOf<String?>(null) }

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) onExportStagedZip(uri)
    }

    val remotePaths = remember(uiState.remoteTree) {
        uiState.remoteTree.filter { it.type == "blob" }.map { it.path }.toSet()
    }
    val stagedPaths = uiState.stagedFiles.keys
    val deletedPaths = uiState.explicitDeletions
    val allPaths = remember(remotePaths, stagedPaths, deletedPaths) {
        ((remotePaths + stagedPaths) - deletedPaths).sorted()
    }

    val entries = remember(allPaths, currentDir, searchQuery, remotePaths, stagedPaths) {
        val query = searchQuery.trim()
        if (query.isNotEmpty()) {
            allPaths.filter { it.contains(query, ignoreCase = true) }.map { path ->
                val badge = when {
                    path in stagedPaths && path !in remotePaths -> "A"
                    path in stagedPaths -> "M"
                    else -> null
                }
                ExplorerEntry(name = path, fullPath = path, isDirectory = false, badge = badge)
            }
        } else {
            val prefix = if (currentDir.isEmpty()) "" else "$currentDir/"
            val dirs = linkedSetOf<String>()
            val files = mutableListOf<ExplorerEntry>()
            for (path in allPaths) {
                if (!path.startsWith(prefix)) continue
                val remainder = path.removePrefix(prefix)
                val slash = remainder.indexOf('/')
                if (slash > 0) {
                    dirs.add(remainder.substring(0, slash))
                } else {
                    val badge = when {
                        path in stagedPaths && path !in remotePaths -> "A"
                        path in stagedPaths -> "M"
                        else -> null
                    }
                    files.add(ExplorerEntry(name = remainder, fullPath = path, isDirectory = false, badge = badge))
                }
            }
            val dirEntries = dirs.sorted().map { dirName ->
                val full = if (currentDir.isEmpty()) dirName else "$currentDir/$dirName"
                ExplorerEntry(name = dirName, fullPath = full, isDirectory = true)
            }
            dirEntries + files.sortedBy { it.name.lowercase() }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (uiState.workspaceLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search files in ${uiState.selectedRepo?.name}...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            FilledTonalButton(onClick = { showNewFileDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("New")
            }
        }

        // Quick action chips: Templates + Export ZIP
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AssistChip(
                onClick = { showTemplatesDialog = true },
                label = { Text("Templates") },
                leadingIcon = { Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp)) },
            )
            if (uiState.stagedFiles.isNotEmpty()) {
                AssistChip(
                    onClick = {
                        exportZipLauncher.launch("${uiState.selectedRepo?.name ?: "commitship"}-staged.zip")
                    },
                    label = { Text("Export Staged ZIP (${uiState.stagedFiles.size})") },
                    leadingIcon = { Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp)) },
                )
            }
        }

        // Recent files strip
        if (uiState.recentFiles.isNotEmpty() && searchQuery.isBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Recent:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                uiState.recentFiles.take(6).forEach { recentPath ->
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.clickable { onOpenFile(recentPath) },
                    ) {
                        Text(
                            text = recentPath.substringAfterLast('/'),
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }

        // Breadcrumb bar
        if (searchQuery.isBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.clickable { currentDir = "" },
                ) {
                    Text(
                        text = uiState.selectedRepo?.name ?: "root",
                        style = MonoCodeStyle,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                if (currentDir.isNotEmpty()) {
                    val parts = currentDir.split('/')
                    var acc = ""
                    parts.forEach { part ->
                        acc = if (acc.isEmpty()) part else "$acc/$part"
                        val target = acc
                        Text("/", style = MonoCodeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.clickable { currentDir = target },
                        ) {
                            Text(
                                text = part,
                                style = MonoCodeStyle,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (currentDir.isNotEmpty() && searchQuery.isBlank()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                currentDir = currentDir.substringBeforeLast('/', "")
                            },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Up")
                            Spacer(Modifier.width(10.dp))
                            Text("..", style = MonoPathStyle)
                        }
                    }
                }
            }

            if (entries.isEmpty()) {
                item {
                    Text(
                        text = if (allPaths.isEmpty()) "No files loaded yet." else "No matching files.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(entries, key = { "${it.isDirectory}:${it.fullPath}" }) { entry ->
                    ExplorerRow(
                        entry = entry,
                        onClick = {
                            if (entry.isDirectory) {
                                currentDir = entry.fullPath
                            } else {
                                onOpenFile(entry.fullPath)
                            }
                        },
                        onDelete = if (!entry.isDirectory) {
                            { deleteConfirmPath = entry.fullPath }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }

    if (showNewFileDialog) {
        val initialPrefix = if (currentDir.isEmpty()) "" else "$currentDir/"
        var newPath by remember { mutableStateOf(initialPrefix) }
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text("Create New File") },
            text = {
                OutlinedTextField(
                    value = newPath,
                    onValueChange = { newPath = it },
                    label = { Text("Repository path (e.g. index.html)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNewFileDialog = false
                        onCreateNewFile(newPath.trim(), "")
                    },
                    enabled = newPath.isNotBlank() && !newPath.endsWith("/"),
                ) {
                    Text("Create & Edit")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showTemplatesDialog) {
        val templates = remember { EditorTextActions.projectTemplates() }
        AlertDialog(
            onDismissRequest = { showTemplatesDialog = false },
            title = { Text("Starter Templates") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    templates.forEach { (title, pathAndBody) ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showTemplatesDialog = false
                                    onCreateNewFile(pathAndBody.first, pathAndBody.second)
                                },
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(title, style = MaterialTheme.typography.titleSmall)
                                Text(pathAndBody.first, style = MonoCodeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTemplatesDialog = false }) { Text("Close") }
            },
        )
    }

    deleteConfirmPath?.let { path ->
        AlertDialog(
            onDismissRequest = { deleteConfirmPath = null },
            title = { Text("Stage File Deletion?") },
            text = {
                Text("Mark '$path' for deletion in your next atomic commit? You can review or uncheck it in Stage & Diff.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        deleteConfirmPath = null
                        onDeleteFile(path)
                    },
                ) {
                    Text("Stage Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmPath = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun ExplorerRow(
    entry: ExplorerEntry,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    val diffColors = LocalDiffColors.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (entry.isDirectory) Icons.Default.Folder else Icons.Default.Description,
                contentDescription = null,
                tint = if (entry.isDirectory) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = entry.name,
                style = MonoPathStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            entry.badge?.let { badge ->
                val (bg, fg) = if (badge == "A") {
                    diffColors.addedBg to diffColors.addedFg
                } else {
                    diffColors.modifiedBg to diffColors.modifiedFg
                }
                Surface(color = bg, shape = MaterialTheme.shapes.extraSmall) {
                    Text(
                        text = badge,
                        color = fg,
                        style = MonoCodeStyle,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
            }
            if (onDelete != null) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Delete file",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CodeEditorWorkspace(
    uiState: CommitShipUiState,
    session: EditorSessionState,
    onSwitchTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onSave: (String) -> Unit,
    onClose: () -> Unit,
    onToggleZenMode: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val isDark = when (uiState.themePreference) {
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }
    var editorTheme by remember { mutableStateOf(EditorColorTheme.DEFAULT) }
    val palette = remember(isDark, editorTheme) { syntaxPaletteForTheme(isDark, editorTheme) }
    val visualTransformation = remember(session.path, palette) {
        CodeSyntaxVisualTransformation(session.path, palette)
    }

    var textFieldValue by remember(session.path, session.originalContent) {
        mutableStateOf(TextFieldValue(session.originalContent))
    }
    val undoStack = remember(session.path, session.originalContent) { mutableStateListOf<String>() }
    val redoStack = remember(session.path, session.originalContent) { mutableStateListOf<String>() }

    var wordWrap by remember { mutableStateOf(true) }
    var fontSizeSp by remember { mutableIntStateOf(13) }
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var currentMatchIndex by remember { mutableIntStateOf(0) }
    var showPreview by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showThemeMenu by remember { mutableStateOf(false) }
    var showJumpDialog by remember { mutableStateOf(false) }

    val isDirty = textFieldValue.text != session.originalContent
    val ext = session.path.substringAfterLast('.', "").lowercase()
    val canPreview = ext in setOf("html", "htm", "md", "markdown", "svg")

    val validation = remember(textFieldValue.text, session.path) {
        if (textFieldValue.text.length <= 60_000) {
            EditorTextActions.validateSyntax(textFieldValue.text, session.path)
        } else {
            null
        }
    }
    val completions = remember(textFieldValue.text, textFieldValue.selection, session.path) {
        if (textFieldValue.selection.collapsed) {
            EditorTextActions.suggestCompletions(textFieldValue.text, textFieldValue.selection.start, session.path)
        } else {
            emptyList()
        }
    }

    fun pushEdit(newValue: TextFieldValue) {
        if (newValue.text != textFieldValue.text) {
            if (undoStack.size >= 50) undoStack.removeAt(0)
            undoStack.add(textFieldValue.text)
            redoStack.clear()
        }
        textFieldValue = newValue
    }

    fun applyTextResult(res: io.commitship.core.git.TextEditResult) {
        pushEdit(TextFieldValue(res.text, TextRange(res.selectionStart, res.selectionEnd)))
    }

    fun moveCursor(delta: Int) {
        val target = (textFieldValue.selection.start + delta).coerceIn(0, textFieldValue.text.length)
        textFieldValue = textFieldValue.copy(selection = TextRange(target))
    }

    fun moveCursorVertical(lineDelta: Int) {
        val text = textFieldValue.text
        val pos = textFieldValue.selection.start.coerceIn(0, text.length)
        val lines = text.split('\n')
        var acc = 0
        var curLine = 0
        var curCol = 0
        for (i in lines.indices) {
            val end = acc + lines[i].length
            if (pos <= end) {
                curLine = i
                curCol = pos - acc
                break
            }
            acc = end + 1
        }
        val targetLine = (curLine + lineDelta).coerceIn(0, lines.lastIndex)
        var targetOffset = 0
        for (i in 0 until targetLine) targetOffset += lines[i].length + 1
        targetOffset += curCol.coerceAtMost(lines[targetLine].length)
        textFieldValue = textFieldValue.copy(selection = TextRange(targetOffset.coerceIn(0, text.length)))
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Multi-file open tabs strip
        if (!uiState.zenMode && uiState.openEditorTabs.size > 1) {
            Surface(tonalElevation = 1.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    uiState.openEditorTabs.forEach { tabPath ->
                        val active = tabPath == session.path
                        Surface(
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.clickable { onSwitchTab(tabPath) },
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = tabPath.substringAfterLast('/') + if (active && isDirty) " •" else "",
                                    style = MonoCodeStyle,
                                    color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close tab",
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable { onCloseTab(tabPath) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Editor toolbar
        Surface(tonalElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to files")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = session.path.substringAfterLast('/') + if (isDirty) " •" else "",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    validation?.let { v ->
                        Text(
                            text = v.message,
                            style = MonoCodeStyle,
                            color = if (v.valid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(
                    onClick = {
                        if (undoStack.isNotEmpty()) {
                            redoStack.add(textFieldValue.text)
                            val prev = undoStack.removeAt(undoStack.lastIndex)
                            textFieldValue = TextFieldValue(prev, TextRange(prev.length))
                        }
                    },
                    enabled = undoStack.isNotEmpty(),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                }
                IconButton(
                    onClick = {
                        if (redoStack.isNotEmpty()) {
                            undoStack.add(textFieldValue.text)
                            val next = redoStack.removeAt(redoStack.lastIndex)
                            textFieldValue = TextFieldValue(next, TextRange(next.length))
                        }
                    },
                    enabled = redoStack.isNotEmpty(),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                }
                if (canPreview) {
                    IconButton(onClick = { showPreview = true }) {
                        Icon(Icons.Default.Visibility, contentDescription = "Live preview")
                    }
                }
                Box {
                    IconButton(onClick = { showMoreMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Editor actions")
                    }
                    DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Find & Replace") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            onClick = {
                                showMoreMenu = false
                                showFindBar = !showFindBar
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Format Code") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.FormatAlignLeft, contentDescription = null) },
                            onClick = {
                                showMoreMenu = false
                                val formatted = EditorTextActions.formatCode(textFieldValue.text, session.path)
                                pushEdit(TextFieldValue(formatted, TextRange(formatted.length)))
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Comment / Uncomment Line") },
                            onClick = {
                                showMoreMenu = false
                                applyTextResult(
                                    EditorTextActions.toggleLineComment(
                                        textFieldValue.text,
                                        textFieldValue.selection.start,
                                        session.path,
                                    )
                                )
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Duplicate Line") },
                            onClick = {
                                showMoreMenu = false
                                applyTextResult(
                                    EditorTextActions.duplicateLine(
                                        textFieldValue.text,
                                        textFieldValue.selection.start,
                                    )
                                )
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Jump to Line...") },
                            onClick = {
                                showMoreMenu = false
                                showJumpDialog = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(if (wordWrap) "Disable Word Wrap" else "Enable Word Wrap") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.WrapText, contentDescription = null) },
                            onClick = {
                                showMoreMenu = false
                                wordWrap = !wordWrap
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Editor Theme: ${editorTheme.displayName}") },
                            leadingIcon = { Icon(Icons.Default.Palette, contentDescription = null) },
                            onClick = {
                                showMoreMenu = false
                                showThemeMenu = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(if (uiState.zenMode) "Exit Zen Mode" else "Enter Zen Mode") },
                            leadingIcon = {
                                Icon(
                                    if (uiState.zenMode) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                showMoreMenu = false
                                onToggleZenMode()
                            },
                        )
                    }
                    DropdownMenu(expanded = showThemeMenu, onDismissRequest = { showThemeMenu = false }) {
                        EditorColorTheme.entries.forEach { theme ->
                            DropdownMenuItem(
                                text = { Text(theme.displayName) },
                                onClick = {
                                    editorTheme = theme
                                    showThemeMenu = false
                                },
                            )
                        }
                    }
                }
                FilledTonalButton(
                    onClick = { onSave(textFieldValue.text) },
                    enabled = !session.loading && session.error == null && !session.isBinary,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Stage")
                }
            }
        }

        // Find & Replace collapsible bar with Prev/Next match navigation
        if (showFindBar) {
            val matchRanges = remember(textFieldValue.text, findQuery) {
                EditorTextActions.findMatchRanges(textFieldValue.text, findQuery)
            }
            Surface(tonalElevation = 1.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = findQuery,
                            onValueChange = {
                                findQuery = it
                                currentMatchIndex = 0
                            },
                            label = { Text("Find (${matchRanges.size})") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = replaceQuery,
                            onValueChange = { replaceQuery = it },
                            label = { Text("Replace") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = { fontSizeSp = (fontSizeSp - 1).coerceAtLeast(10) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) { Text("A-") }
                        OutlinedButton(
                            onClick = { fontSizeSp = (fontSizeSp + 1).coerceAtMost(22) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) { Text("A+") }
                        TextButton(
                            onClick = {
                                if (matchRanges.isNotEmpty()) {
                                    currentMatchIndex = (currentMatchIndex - 1 + matchRanges.size) % matchRanges.size
                                    val r = matchRanges[currentMatchIndex]
                                    textFieldValue = textFieldValue.copy(selection = TextRange(r.first, r.last + 1))
                                }
                            },
                            enabled = matchRanges.isNotEmpty(),
                        ) { Text("Prev") }
                        TextButton(
                            onClick = {
                                if (matchRanges.isNotEmpty()) {
                                    currentMatchIndex = (currentMatchIndex + 1) % matchRanges.size
                                    val r = matchRanges[currentMatchIndex]
                                    textFieldValue = textFieldValue.copy(selection = TextRange(r.first, r.last + 1))
                                }
                            },
                            enabled = matchRanges.isNotEmpty(),
                        ) { Text("Next") }
                        TextButton(
                            onClick = {
                                if (findQuery.isNotEmpty() && textFieldValue.text.contains(findQuery, ignoreCase = true)) {
                                    val r = matchRanges.getOrNull(currentMatchIndex) ?: matchRanges.first()
                                    val replaced = textFieldValue.text.substring(0, r.first) + replaceQuery + textFieldValue.text.substring(r.last + 1)
                                    pushEdit(TextFieldValue(replaced, TextRange(r.first + replaceQuery.length)))
                                }
                            },
                            enabled = matchRanges.isNotEmpty(),
                        ) { Text("Replace") }
                        FilledTonalButton(
                            onClick = {
                                if (findQuery.isNotEmpty()) {
                                    val replaced = textFieldValue.text.replace(findQuery, replaceQuery, ignoreCase = true)
                                    pushEdit(TextFieldValue(replaced, TextRange(replaced.length)))
                                }
                            },
                            enabled = matchRanges.isNotEmpty(),
                        ) { Text("All") }
                    }
                }
            }
        }

        // Context-aware keyword & snippet completion chips
        if (completions.isNotEmpty()) {
            Surface(tonalElevation = 1.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    completions.forEach { snippet ->
                        AssistChip(
                            onClick = {
                                val text = textFieldValue.text
                                val pos = textFieldValue.selection.start.coerceIn(0, text.length)
                                val wordStart = (pos - 1 downTo 0)
                                    .takeWhile { text[it].isLetterOrDigit() || text[it] == '_' || text[it] == '-' }
                                    .lastOrNull() ?: pos
                                val updated = text.substring(0, wordStart) + snippet.body + text.substring(pos)
                                pushEdit(TextFieldValue(updated, TextRange(wordStart + snippet.body.length)))
                            },
                            label = { Text(snippet.label, style = MonoCodeStyle) },
                        )
                    }
                }
            }
        }

        // Editor body
        when {
            session.loading -> {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            session.error != null -> {
                Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(session.error, color = MaterialTheme.colorScheme.error)
                }
            }
            session.isBinary -> {
                Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Binary file cannot be edited as text.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            else -> {
                val verticalScroll = rememberScrollState()
                val horizontalScroll = rememberScrollState()
                val lineCount = remember(textFieldValue.text) {
                    textFieldValue.text.count { it == '\n' } + 1
                }
                val editorBg = palette.background ?: MaterialTheme.colorScheme.background
                val editorFg = palette.foreground ?: MaterialTheme.colorScheme.onSurface
                val gutterBg = palette.gutterBackground ?: MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)

                val codeStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp + 6).sp,
                    color = editorFg,
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(editorBg)
                        .verticalScroll(verticalScroll)
                        .padding(vertical = 8.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .background(gutterBg)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        horizontalAlignment = Alignment.End,
                    ) {
                        val gutterText = remember(lineCount) {
                            (1..lineCount).joinToString("\n")
                        }
                        Text(
                            text = gutterText,
                            style = codeStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        )
                    }

                    val fieldModifier = if (wordWrap) {
                        Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp, vertical = 2.dp)
                    } else {
                        Modifier
                            .weight(1f)
                            .horizontalScroll(horizontalScroll)
                            .padding(horizontal = 10.dp, vertical = 2.dp)
                    }

                    BasicTextField(
                        value = textFieldValue,
                        onValueChange = ::pushEdit,
                        textStyle = codeStyle,
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        visualTransformation = visualTransformation,
                        modifier = fieldModifier,
                    )
                }

                // Touch action bar: Arrow keys + Copy/Cut/Paste + Quick Symbols (with surround-selection)
                Surface(tonalElevation = 3.dp) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AccessoryKey("←") { moveCursor(-1) }
                            AccessoryKey("→") { moveCursor(1) }
                            AccessoryKey("↑") { moveCursorVertical(-1) }
                            AccessoryKey("↓") { moveCursorVertical(1) }
                            AccessoryKey("//") {
                                applyTextResult(
                                    EditorTextActions.toggleLineComment(
                                        textFieldValue.text,
                                        textFieldValue.selection.start,
                                        session.path,
                                    )
                                )
                            }
                            AccessoryKey("Dup") {
                                applyTextResult(
                                    EditorTextActions.duplicateLine(
                                        textFieldValue.text,
                                        textFieldValue.selection.start,
                                    )
                                )
                            }
                            IconButton(
                                onClick = {
                                    val sel = textFieldValue.selection
                                    if (!sel.collapsed) {
                                        val s = textFieldValue.text.substring(sel.min, sel.max)
                                        clipboard.setText(AnnotatedString(s))
                                    }
                                },
                                modifier = Modifier.size(30.dp),
                            ) { Icon(Icons.Default.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(16.dp)) }
                            IconButton(
                                onClick = {
                                    val sel = textFieldValue.selection
                                    if (!sel.collapsed) {
                                        val s = textFieldValue.text.substring(sel.min, sel.max)
                                        clipboard.setText(AnnotatedString(s))
                                        val updated = textFieldValue.text.removeRange(sel.min, sel.max)
                                        pushEdit(TextFieldValue(updated, TextRange(sel.min)))
                                    }
                                },
                                modifier = Modifier.size(30.dp),
                            ) { Icon(Icons.Default.ContentCut, contentDescription = "Cut", modifier = Modifier.size(16.dp)) }
                            IconButton(
                                onClick = {
                                    val pasted = clipboard.getText()?.text ?: return@IconButton
                                    val sel = textFieldValue.selection
                                    val updated = textFieldValue.text.substring(0, sel.min) + pasted + textFieldValue.text.substring(sel.max)
                                    pushEdit(TextFieldValue(updated, TextRange(sel.min + pasted.length)))
                                },
                                modifier = Modifier.size(30.dp),
                            ) { Icon(Icons.Default.ContentPaste, contentDescription = "Paste", modifier = Modifier.size(16.dp)) }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            QUICK_SYMBOLS.forEach { (label, snippet) ->
                                AccessoryKey(label) {
                                    applyTextResult(
                                        EditorTextActions.insertOrSurround(
                                            text = textFieldValue.text,
                                            selectionStart = textFieldValue.selection.start,
                                            selectionEnd = textFieldValue.selection.end,
                                            symbol = snippet,
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showJumpDialog) {
        var lineInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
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
                    onClick = {
                        val target = lineInput.toIntOrNull() ?: 1
                        val offset = EditorTextActions.offsetForLine(textFieldValue.text, target)
                        textFieldValue = textFieldValue.copy(selection = TextRange(offset))
                        showJumpDialog = false
                    },
                    enabled = lineInput.isNotBlank(),
                ) { Text("Jump") }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showPreview && canPreview) {
        val consoleLogs = remember(textFieldValue.text) { mutableStateListOf<String>() }
        var viewportMode by remember { mutableStateOf("Full") }
        val htmlContent = remember(textFieldValue.text, ext, isDark) {
            when (ext) {
                "md", "markdown" -> CodeSyntaxVisualTransformation.renderMarkdownToHtml(textFieldValue.text, isDark)
                "svg" -> CodeSyntaxVisualTransformation.renderSvgToHtml(textFieldValue.text, isDark)
                else -> textFieldValue.text
            }
        }
        ModalBottomSheet(onDismissRequest = { showPreview = false }) {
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
                        text = "Preview · ${session.path.substringAfterLast('/')}",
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
}

@Composable
private fun AccessoryKey(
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SandboxedHtmlPreview(
    html: String,
    enableJs: Boolean,
    onConsoleMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                settings.apply {
                    javaScriptEnabled = enableJs
                    allowFileAccess = false
                    allowContentAccess = false
                    blockNetworkLoads = true
                    domStorageEnabled = false
                    builtInZoomControls = true
                    displayZoomControls = false
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                        if (consoleMessage != null) {
                            onConsoleMessage("[${consoleMessage.messageLevel()}] ${consoleMessage.message()}")
                        }
                        return true
                    }
                }
                loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
            }
        },
        update = { webView ->
            webView.settings.javaScriptEnabled = enableJs
            webView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
        },
    )
}
