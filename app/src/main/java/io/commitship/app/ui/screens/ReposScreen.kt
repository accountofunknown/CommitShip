package io.commitship.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pending
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.commitship.app.ui.CommitShipUiState
import io.commitship.app.ui.components.formatRelativeTime
import io.commitship.app.ui.theme.LocalDiffColors
import io.commitship.app.ui.theme.MonoCodeStyle
import io.commitship.core.git.ChangeType
import io.commitship.core.github.GitHubRepo
import io.commitship.core.github.WorkflowRun

@Composable
fun ReposScreen(
    uiState: CommitShipUiState,
    onSearchChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onSelectRepo: (GitHubRepo) -> Unit,
    onSelectBranch: (String) -> Unit,
    onOpenStageCommit: () -> Unit,
    onOpenEditor: () -> Unit,
    onOpenCi: () -> Unit,
    onCreateRepo: (name: String, description: String, isPrivate: Boolean, autoInit: Boolean) -> Unit,
) {
    var showCreateRepoDialog by remember { mutableStateOf(false) }
    val filtered = remember(uiState.repos, uiState.repoSearchQuery) {
        val q = uiState.repoSearchQuery.trim()
        if (q.isEmpty()) {
            uiState.repos
        } else {
            uiState.repos.filter { repo ->
                repo.fullName.contains(q, ignoreCase = true) ||
                    repo.description.orEmpty().contains(q, ignoreCase = true)
            }
        }
    }

    if (uiState.reposLoading && uiState.repos.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            uiState.selectedRepo?.let { activeRepo ->
                item(key = "active_workspace_hero") {
                    ActiveWorkspaceHeroCard(
                        repo = activeRepo,
                        uiState = uiState,
                        latestRun = uiState.latestCiByRepo[activeRepo.fullName]
                            ?: uiState.workflowRuns.firstOrNull(),
                        onSelectBranch = onSelectBranch,
                        onOpenStageCommit = onOpenStageCommit,
                        onOpenEditor = onOpenEditor,
                        onOpenCi = onOpenCi,
                    )
                }
            }

            item(key = "repositories_header") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Repositories",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${filtered.size}",
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Surface(
                                onClick = { showCreateRepoDialog = true },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Default.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "New Repo",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            IconButton(
                                onClick = onRefresh,
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = "Refresh repositories",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = uiState.repoSearchQuery,
                        onValueChange = onSearchChange,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        placeholder = {
                            Text(
                                "Filter repositories...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                    )
                }
            }

            if (filtered.isEmpty()) {
                item(key = "empty_repos") {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (uiState.repos.isEmpty()) {
                                "No repositories loaded yet. Tap refresh or check your GitHub token."
                            } else {
                                "No repositories match \"${uiState.repoSearchQuery}\""
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            } else {
                items(filtered, key = { it.id }) { repo ->
                    RepoCard(
                        repo = repo,
                        latestRun = uiState.latestCiByRepo[repo.fullName],
                        isSelected = uiState.selectedRepo?.id == repo.id,
                        onClick = { onSelectRepo(repo) },
                    )
                }
            }
        }
    }

    if (showCreateRepoDialog) {
        var name by remember { mutableStateOf("") }
        var description by remember { mutableStateOf("") }
        var isPrivate by remember { mutableStateOf(true) }
        var autoInit by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showCreateRepoDialog = false },
            title = { Text("Create Repository") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Repository name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Private repository")
                        Switch(checked = isPrivate, onCheckedChange = { isPrivate = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Initialize with README")
                        Switch(checked = autoInit, onCheckedChange = { autoInit = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateRepo(name, description, isPrivate, autoInit)
                        showCreateRepoDialog = false
                    },
                    enabled = name.isNotBlank(),
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateRepoDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun ActiveWorkspaceHeroCard(
    repo: GitHubRepo,
    uiState: CommitShipUiState,
    latestRun: WorkflowRun?,
    onSelectBranch: (String) -> Unit,
    onOpenStageCommit: () -> Unit,
    onOpenEditor: () -> Unit,
    onOpenCi: () -> Unit,
) {
    val diffColors = LocalDiffColors.current
    var branchMenuOpen by remember { mutableStateOf(false) }

    val diffItems = uiState.diffResult?.items.orEmpty()
    val changedItems = remember(diffItems) {
        diffItems.filter { it.changeType != ChangeType.UNCHANGED }
    }
    val addedCount = changedItems.count { it.changeType == ChangeType.ADDED }
    val modifiedCount = changedItems.count {
        it.changeType == ChangeType.MODIFIED || it.changeType == ChangeType.MODE_CHANGED
    }
    val deletedCount = changedItems.count { it.changeType == ChangeType.DELETED }
    val totalStaged = changedItems.size

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Active workspace",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (latestRun != null) {
                    val (bg, fg, icon, label) = when {
                        latestRun.status != "completed" -> Quad(
                            diffColors.ciRunningBg,
                            diffColors.ciRunning,
                            Icons.Default.Pending,
                            "CI Running",
                        )
                        latestRun.conclusion == "success" -> Quad(
                            diffColors.ciPassBg,
                            diffColors.ciPass,
                            Icons.Default.CheckCircle,
                            "CI Passing",
                        )
                        else -> Quad(
                            diffColors.ciFailBg,
                            diffColors.ciFail,
                            Icons.Default.Cancel,
                            "CI Failing",
                        )
                    }
                    Surface(
                        onClick = onOpenCi,
                        color = bg,
                        shape = CircleShape,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(label, style = MaterialTheme.typography.labelSmall, color = fg)
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = repo.name,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box {
                        Surface(
                            onClick = { if (uiState.branches.isNotEmpty()) branchMenuOpen = true },
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Default.AccountTree,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = uiState.selectedBranch,
                                    style = MonoCodeStyle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.width(2.dp))
                                Icon(
                                    Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Switch branch",
                                    modifier = Modifier.size(15.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = branchMenuOpen,
                            onDismissRequest = { branchMenuOpen = false },
                        ) {
                            uiState.branches.forEach { branch ->
                                DropdownMenuItem(
                                    text = { Text(branch.name, style = MonoCodeStyle) },
                                    onClick = {
                                        branchMenuOpen = false
                                        onSelectBranch(branch.name)
                                    },
                                )
                            }
                        }
                    }

                    val shaShort = uiState.baseCommitSha?.take(7)
                    val relTime = formatRelativeTime(repo.updatedAt)
                    val meta = listOfNotNull(shaShort, relTime.ifBlank { null }).joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Staged changes summary banner
            Surface(
                onClick = onOpenStageCommit,
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        color = if (totalStaged > 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        shape = CircleShape,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "$totalStaged",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (totalStaged > 0) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (totalStaged > 0) "Staged changes ready" else "No staged changes yet",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        val detail = if (totalStaged > 0) {
                            buildList {
                                if (modifiedCount > 0) add("$modifiedCount modified")
                                if (addedCount > 0) add("$addedCount added")
                                if (deletedCount > 0) add("$deletedCount deleted")
                                add("Review & commit")
                            }.joinToString(" · ")
                        } else {
                            "Import a ZIP or edit a file to begin"
                        }
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Open Stage and Commit",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Primary / Secondary action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onOpenStageCommit,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Stage ZIP")
                }
                OutlinedButton(
                    onClick = onOpenEditor,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Editor")
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun RepoCard(
    repo: GitHubRepo,
    latestRun: WorkflowRun?,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val diffColors = LocalDiffColors.current
    val ciColor = when {
        latestRun == null -> diffColors.ciNeutral
        latestRun.status != "completed" -> diffColors.ciRunning
        latestRun.conclusion == "success" -> diffColors.ciPass
        else -> diffColors.ciFail
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (repo.private) Icons.Default.Lock else Icons.Default.Public,
                    contentDescription = if (repo.private) "Private" else "Public",
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = repo.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (isSelected) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = "Active",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                val ciDescription = when {
                    latestRun == null -> "CI status unknown"
                    latestRun.status != "completed" -> "CI running"
                    latestRun.conclusion == "success" -> "CI passing"
                    latestRun.conclusion == "failure" -> "CI failing"
                    else -> "CI ${latestRun.conclusion ?: latestRun.status}"
                }
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(ciColor)
                        .semantics { contentDescription = ciDescription },
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatRelativeTime(repo.updatedAt),
                    style = MonoCodeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            val description = repo.description
            if (!description.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
