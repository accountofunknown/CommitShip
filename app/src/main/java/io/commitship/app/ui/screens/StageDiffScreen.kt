package io.commitship.app.ui.screens

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.text.font.FontWeight
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.commitship.app.ui.CommitShipUiState
import io.commitship.app.ui.PendingSingleFile
import io.commitship.app.ui.StagingOrigin
import io.commitship.app.ui.StagingStateReducer
import io.commitship.app.ui.theme.LocalDiffColors
import io.commitship.app.ui.theme.MonoCodeStyle
import io.commitship.app.ui.theme.MonoPathStyle
import io.commitship.core.git.ChangeType
import io.commitship.core.git.FileDiffItem
import io.commitship.core.git.SyncMode
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StageDiffScreen(
    uiState: CommitShipUiState,
    onBack: () -> Unit,
    onSelectBranch: (String) -> Unit,
    onRefreshTree: () -> Unit,
    onImportZip: (Uri) -> Unit,
    onConfirmZipUnwrap: (Boolean) -> Unit,
    onDismissZipUnwrap: () -> Unit,
    onPickSingleFiles: (List<Uri>) -> Unit,
    onConfirmSingleFiles: (List<PendingSingleFile>) -> Unit,
    onDismissSingleFiles: () -> Unit,
    onClearStaged: () -> Unit,
    onSyncModeChange: (SyncMode) -> Unit,
    onToggleInclude: (String) -> Unit,
    onOpenDiff: (FileDiffItem) -> Unit,
    onOpenCommitSheet: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val repo = uiState.selectedRepo
    if (repo == null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                text = "Select a repository from the Repos tab to start staging changes.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val zipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImportZip(uri)
    }

    val singleFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) onPickSingleFiles(uris)
    }

    var branchMenuExpanded by remember { mutableStateOf(false) }
    var showUnchanged by remember { mutableStateOf(false) }

    val diffResult = uiState.diffResult
    val includedCount = remember(diffResult) {
        diffResult?.items?.count {
            it.included && it.changeType != ChangeType.UNCHANGED
        } ?: 0
    }

    val diffColors = LocalDiffColors.current
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Workspace")
                }
            },
            title = {
                Column {
                    Text(
                        text = "Stage & Commit",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${repo.name} · ${uiState.selectedBranch}",
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            actions = {
                IconButton(onClick = onRefreshTree) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh remote tree")
                }
            },
        )
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
        if (uiState.workspaceLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Repo + Branch header bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = repo.fullName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        uiState.baseCommitSha?.let { sha ->
                            Text(
                                text = "HEAD ${sha.take(7)} · ${uiState.remoteTree.size} remote objects",
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Box {
                        AssistChip(
                            onClick = { branchMenuExpanded = true },
                            label = { Text(uiState.selectedBranch, style = MonoCodeStyle) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.AccountTree,
                                    contentDescription = "Branch",
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                        )
                        DropdownMenu(
                            expanded = branchMenuExpanded,
                            onDismissRequest = { branchMenuExpanded = false },
                        ) {
                            uiState.branches.forEach { branch ->
                                DropdownMenuItem(
                                    text = { Text(branch.name, style = MonoCodeStyle) },
                                    onClick = {
                                        branchMenuExpanded = false
                                        onSelectBranch(branch.name)
                                    },
                                )
                            }
                        }
                    }

                    IconButton(onClick = onRefreshTree) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh remote tree")
                    }
                }
            }

            if (uiState.remoteTreeTruncated) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Truncated tree warning",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                text = "GitHub truncated this repository's recursive tree. Sync + Prune is disabled to protect untracked remote files.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }

            if (uiState.safetyGuards.secretBlocklistEnabled && uiState.secretContentFindings.isEmpty()) {
                item {
                    val skippedPreview = uiState.skippedSensitivePaths.take(2)
                        .joinToString(" & ") { it.substringAfterLast('/') }
                    val guardText = if (skippedPreview.isNotEmpty()) {
                        "Secret guard active · Skipped $skippedPreview"
                    } else {
                        "Secret guard active · Scanning staged files"
                    }
                    Surface(
                        color = diffColors.ciPassBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = null,
                                tint = diffColors.ciPass,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = guardText,
                                style = MaterialTheme.typography.labelMedium,
                                color = diffColors.ciPass,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            if (uiState.secretContentFindings.isNotEmpty()) {
                item {
                    val preview = uiState.secretContentFindings.entries.take(3)
                        .joinToString("; ") { (p, label) -> "$p ($label)" }
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Secret content warning",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                text = "Possible secret detected in ${uiState.secretContentFindings.size} file(s) and unchecked: $preview",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }

            if (uiState.stalePaths.isNotEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Stale edit warning",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                text = "${uiState.stalePaths.size} staged file(s) changed on remote since you edited them and were unchecked to prevent overwriting newer work. Tap each to review its diff.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }

            if (uiState.skippedSensitivePaths.isNotEmpty()) {
                item {
                    val preview = uiState.skippedSensitivePaths.take(4).joinToString(", ")
                    val suffix = if (uiState.skippedSensitivePaths.size > 4) {
                        " (+${uiState.skippedSensitivePaths.size - 4} more)"
                    } else {
                        ""
                    }
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Blocked sensitive files",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Text(
                                text = "Skipped ${uiState.skippedSensitivePaths.size} sensitive/build file(s): $preview$suffix",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
            }

            // Source picker card (SAF - zero storage permissions)
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = uiState.sourceLabel ?: "Import local changes (SAF)",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (uiState.stagedFiles.isNotEmpty()) {
                                TextButton(onClick = onClearStaged) {
                                    Icon(
                                        Icons.Default.Clear,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Clear")
                                }
                            }
                        }
                        uiState.unwrappedFolderNote?.let { note ->
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = note,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    zipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Select ZIP")
                            }
                            OutlinedButton(
                                onClick = { singleFilesLauncher.launch(arrayOf("*/*")) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.InsertDriveFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Single Files")
                            }
                        }
                    }
                }
            }

            // Sync Mode segmented toggle
            item {
                val canPrune = !uiState.remoteTreeTruncated && uiState.stagingOrigin == StagingOrigin.FULL_ZIP_IMPORT
                val effectiveSyncMode = StagingStateReducer.effectiveSyncMode(uiState)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Sync Mode", style = MaterialTheme.typography.labelMedium)
                        TextButton(onClick = onOpenSettings) {
                            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Rules")
                        }
                    }
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = effectiveSyncMode == SyncMode.UPDATE_ONLY,
                            onClick = { onSyncModeChange(SyncMode.UPDATE_ONLY) },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        ) {
                            Text("Update Only")
                        }
                        SegmentedButton(
                            selected = effectiveSyncMode == SyncMode.SYNC_AND_PRUNE,
                            onClick = { onSyncModeChange(SyncMode.SYNC_AND_PRUNE) },
                            enabled = canPrune,
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        ) {
                            Text("Sync + Prune")
                        }
                    }
                    if (effectiveSyncMode == SyncMode.SYNC_AND_PRUNE) {
                        val pendingDeletions = diffResult?.summary?.deleted ?: 0
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                            ),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = "Sync and Prune warning",
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Sync + Prune is armed ($pendingDeletions deletion(s) proposed). Only use this for a full project snapshot ZIP — partial ZIPs delete missing files under managed folders.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                        Text(
                            text = "Managed: ${uiState.repoDefaults.managedFolders.joinToString(", ").ifEmpty { "All" }} · Protected: ${uiState.repoDefaults.protectedPaths.joinToString(", ")}",
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (uiState.stagingOrigin == StagingOrigin.FULL_ZIP_IMPORT) {
                        Text(
                            text = "ZIP imported safely in Update Only mode. Switch to Sync + Prune only if this ZIP is a full project snapshot.",
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (uiState.stagingOrigin == StagingOrigin.PARTIAL_FILES_OR_EDITOR) {
                        Text(
                            text = "Sync + Prune is locked to Update Only for single-file and in-app editor edits.",
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Summary pills
            if (diffResult != null) {
                item {
                    val s = diffResult.summary
                    val colors = LocalDiffColors.current
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SummaryPill("+${s.added} Added", colors.addedBg, colors.addedFg)
                        SummaryPill("~${s.modified + s.modeChanged} Mod", colors.modifiedBg, colors.modifiedFg)
                        SummaryPill("-${s.deleted} Del", colors.deletedBg, colors.deletedFg)
                        SummaryPill(
                            text = "=${s.unchanged}",
                            bg = MaterialTheme.colorScheme.surfaceVariant,
                            fg = MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = { showUnchanged = !showUnchanged },
                        )
                    }
                }

                val visibleItems = diffResult.items.filter {
                    showUnchanged || it.changeType != ChangeType.UNCHANGED
                }

                if (visibleItems.isEmpty()) {
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Working tree matches remote HEAD (${diffResult.summary.unchanged} unchanged files).",
                                modifier = Modifier.padding(16.dp),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                } else {
                    items(visibleItems, key = { it.path }) { item ->
                        FileDiffRow(
                            item = item,
                            isStale = item.path in uiState.stalePaths,
                            onToggle = { onToggleInclude(item.path) },
                            onClick = { onOpenDiff(item) },
                        )
                    }
                }
            }
        }

        // Bottom Commit CTA bar
        if (diffResult != null && diffResult.summary.totalActionable > 0) {
            Surface(tonalElevation = 3.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "$includedCount of ${diffResult.summary.totalActionable} selected",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Button(
                        onClick = onOpenCommitSheet,
                        enabled = includedCount > 0,
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Commit & Push")
                    }
                }
            }
        }
    }

    uiState.pendingZipUnwrap?.let { pending ->
        AlertDialog(
            onDismissRequest = onDismissZipUnwrap,
            title = { Text("Unwrap '${pending.candidateFolder}/'?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Every file in ${pending.fileName} is inside '${pending.candidateFolder}/', which doesn't exist in this repo yet.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (pending.samplePaths.isNotEmpty()) {
                        val keepPreview = pending.samplePaths.joinToString("\n") { "  • $it" }
                        val unwrapPreview = pending.samplePaths.joinToString("\n") {
                            "  • ${it.removePrefix("${pending.candidateFolder}/")}"
                        }
                        Text("Keep folder:\n$keepPreview", style = MonoCodeStyle)
                        Text("Unwrap folder:\n$unwrapPreview", style = MonoCodeStyle)
                    }
                }
            },
            confirmButton = {
                Button(onClick = { onConfirmZipUnwrap(true) }) {
                    Text("Unwrap ${pending.candidateFolder}/")
                }
            },
            dismissButton = {
                TextButton(onClick = { onConfirmZipUnwrap(false) }) {
                    Text("Keep folder")
                }
            },
        )
    }

    if (uiState.pendingSingleFiles.isNotEmpty()) {
        SingleFileTargetPathDialog(
            pending = uiState.pendingSingleFiles,
            onDismiss = onDismissSingleFiles,
            onConfirm = onConfirmSingleFiles,
        )
    }
}

@Composable
private fun SummaryPill(
    text: String,
    bg: Color,
    fg: Color,
    onClick: (() -> Unit)? = null,
) {
    Surface(
        color = bg,
        shape = MaterialTheme.shapes.small,
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
    ) {
        Text(
            text = text,
            color = fg,
            style = MonoCodeStyle,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun FileDiffRow(
    item: FileDiffItem,
    isStale: Boolean = false,
    onToggle: () -> Unit,
    onClick: () -> Unit,
) {
    val colors = LocalDiffColors.current
    val (tag, bg, fg) = when (item.changeType) {
        ChangeType.ADDED -> Triple("A", colors.addedBg, colors.addedFg)
        ChangeType.MODIFIED -> Triple("M", colors.modifiedBg, colors.modifiedFg)
        ChangeType.MODE_CHANGED -> Triple("chmod", colors.modeBadgeBg, colors.modeBadgeFg)
        ChangeType.DELETED -> Triple("D", colors.deletedBg, colors.deletedFg)
        ChangeType.UNCHANGED -> Triple("=", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (item.changeType != ChangeType.UNCHANGED) {
                Checkbox(
                    checked = item.included,
                    onCheckedChange = { onToggle() },
                )
            } else {
                Spacer(Modifier.width(12.dp))
            }

            Surface(color = bg, shape = MaterialTheme.shapes.extraSmall) {
                Text(
                    text = tag,
                    color = fg,
                    style = MonoCodeStyle,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }

            Spacer(Modifier.width(8.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.path,
                    style = MonoPathStyle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatDelta(item.sizeDeltaBytes),
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (item.isExecutable) {
                        Surface(
                            color = colors.modeBadgeBg,
                            shape = MaterialTheme.shapes.extraSmall,
                        ) {
                            Text(
                                text = "755",
                                color = colors.modeBadgeFg,
                                style = MonoCodeStyle,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                    if (isStale) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.extraSmall,
                        ) {
                            Text(
                                text = "STALE",
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MonoCodeStyle,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SingleFileTargetPathDialog(
    pending: List<PendingSingleFile>,
    onDismiss: () -> Unit,
    onConfirm: (List<PendingSingleFile>) -> Unit,
) {
    val editable = remember(pending) {
        mutableStateListOf<PendingSingleFile>().apply { addAll(pending) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Destination Repository Path") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Set the exact repository path for each selected file (e.g. .github/workflows/ci.yml).",
                    style = MaterialTheme.typography.bodyMedium,
                )
                editable.forEachIndexed { idx, entry ->
                    OutlinedTextField(
                        value = entry.targetRepoPath,
                        onValueChange = { newPath ->
                            editable[idx] = entry.copy(targetRepoPath = newPath)
                        },
                        label = { Text(entry.displayName) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(editable.toList()) }) {
                Text("Stage Files")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

private fun formatDelta(delta: Long): String {
    val abs = kotlin.math.abs(delta)
    val sign = if (delta > 0) "+" else if (delta < 0) "-" else ""
    return when {
        abs >= 1024 * 1024 -> String.format(Locale.US, "%s%.1f MB", sign, abs / (1024.0 * 1024.0))
        abs >= 1024 -> String.format(Locale.US, "%s%.1f KB", sign, abs / 1024.0)
        else -> "$sign$abs B"
    }
}
