package io.commitship.app.ui.screens

import androidx.compose.foundation.verticalScroll
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import io.commitship.app.ui.CommitShipUiState
import io.commitship.app.ui.components.StitchSearchBar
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


@Composable
internal fun RepoFileExplorer(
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

    BackHandler(enabled = searchQuery.isNotEmpty() || currentDir.isNotEmpty()) {
        if (searchQuery.isNotEmpty()) {
            searchQuery = ""
        } else if (currentDir.isNotEmpty()) {
            currentDir = currentDir.substringBeforeLast('/', "")
        }
    }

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
            StitchSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "Search files in ${uiState.selectedRepo?.name ?: "repo"}...",
                modifier = Modifier.weight(1f),
            )
            FilledTonalButton(
                onClick = { showNewFileDialog = true },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier.height(44.dp),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("New", maxLines = 1, softWrap = false)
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
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                currentDir = currentDir.substringBeforeLast('/', "")
                            },
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    templates.forEach { (title, pathAndBody) ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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

