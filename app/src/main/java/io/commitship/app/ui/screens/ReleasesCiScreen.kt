package io.commitship.app.ui.screens

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pending
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.commitship.app.ui.CommitShipUiState
import io.commitship.app.ui.theme.LocalDiffColors
import io.commitship.app.ui.theme.MonoCodeStyle
import io.commitship.core.github.RepoWorkflowItem
import io.commitship.core.github.WorkflowRun

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReleasesCiScreen(
    uiState: CommitShipUiState,
    workflows: List<RepoWorkflowItem>,
    onRefresh: () -> Unit,
    onDispatchWorkflow: (workflowId: Long, workflowName: String) -> Unit,
    onInspectRun: (WorkflowRun) -> Unit,
    onDeleteRelease: (releaseId: Long, tagName: String) -> Unit,
    onCreateTagRelease: (
        tagName: String,
        title: String,
        notes: String,
        createRelease: Boolean,
        draft: Boolean,
        prerelease: Boolean,
    ) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val repo = uiState.selectedRepo
    if (repo == null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                text = "Select a repository from the Repos tab to view Releases & CI runs.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingDeleteRelease by remember { mutableStateOf<Pair<Long, String>?>(null) }

    PullToRefreshBox(
        isRefreshing = uiState.releasesLoading,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = repo.fullName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Branch: ${uiState.selectedBranch}",
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FilledTonalButton(onClick = { showCreateDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Tag / Release")
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                }
            }

            // Workflows (manual workflow_dispatch)
            if (workflows.isNotEmpty()) {
                item {
                    Text("Workflows (branch: ${uiState.selectedBranch})", style = MaterialTheme.typography.titleMedium)
                }
                items(workflows.take(6), key = { it.id }) { wf ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(wf.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(wf.path, style = MonoCodeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            FilledTonalButton(onClick = { onDispatchWorkflow(wf.id, wf.name) }) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Run")
                            }
                        }
                    }
                }
            }

            // Live GitHub Actions Workflow Runs
            item {
                Text("GitHub Actions Runs (tap to inspect jobs & artifacts)", style = MaterialTheme.typography.titleMedium)
            }
            if (uiState.workflowRuns.isEmpty()) {
                item {
                    Text(
                        text = "No recent workflow runs found.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(uiState.workflowRuns.take(8), key = { it.id }) { run ->
                    WorkflowRunCard(run = run, onClick = { onInspectRun(run) })
                }
            }

            // Tags & Releases
            item {
                Spacer(Modifier.height(4.dp))
                Text("Tags & Releases", style = MaterialTheme.typography.titleMedium)
            }
            if (uiState.releases.isEmpty() && uiState.tags.isEmpty()) {
                item {
                    Text(
                        text = "No tags or releases yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(uiState.releases.take(6), key = { it.id }) { rel ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenUrl(rel.htmlUrl) },
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.LocalOffer, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rel.name?.ifBlank { rel.tagName } ?: rel.tagName,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = buildString {
                                        append(rel.tagName)
                                        if (rel.draft) append(" · Draft")
                                        if (rel.prerelease) append(" · Pre-release")
                                    },
                                    style = MonoCodeStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { pendingDeleteRelease = rel.id to rel.tagName }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete release", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                if (uiState.releases.isEmpty()) {
                    items(uiState.tags.take(6), key = { it.name }) { tag ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(tag.name, style = MonoCodeStyle)
                                Text(
                                    text = tag.commit.sha.take(7),
                                    style = MonoCodeStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Recent Commits
            item {
                Spacer(Modifier.height(4.dp))
                Text("Recent Commits", style = MaterialTheme.typography.titleMedium)
            }
            if (uiState.commits.isEmpty()) {
                item {
                    Text(
                        text = "No recent commits on this branch yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(uiState.commits.take(10), key = { it.sha }) { item ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenUrl(item.htmlUrl) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = item.commit.message.lineSequence().firstOrNull().orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${item.sha.take(7)} · ${item.commit.author?.name.orEmpty()} · ${item.commit.author?.date?.take(10).orEmpty()}",
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateTagReleaseDialog(
            onDismiss = { showCreateDialog = false },
            onConfirm = { tag, title, notes, createRel, draft, prerelease ->
                showCreateDialog = false
                onCreateTagRelease(tag, title, notes, createRel, draft, prerelease)
            },
        )
    }

    pendingDeleteRelease?.let { (relId, tagName) ->
        AlertDialog(
            onDismissRequest = { pendingDeleteRelease = null },
            title = { Text("Delete Release '$tagName'?") },
            text = { Text("This deletes the GitHub Release entry for $tagName (the Git tag itself remains intact).") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteRelease(relId, tagName)
                        pendingDeleteRelease = null
                    },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteRelease = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun WorkflowRunCard(
    run: WorkflowRun,
    onClick: () -> Unit,
) {
    val colors = LocalDiffColors.current
    val (statusLabel, statusColor, icon) = when {
        run.status == "queued" -> Triple("Queued", colors.ciRunning, Icons.Default.Pending)
        run.status != "completed" -> Triple("In Progress", colors.ciRunning, Icons.Default.Pending)
        run.conclusion == "success" -> Triple("Passed", colors.ciPass, Icons.Default.CheckCircle)
        else -> Triple(run.conclusion ?: "Failed", colors.ciFail, Icons.Default.Cancel)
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
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = statusLabel,
                tint = statusColor,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${run.name.orEmpty()} #${run.runNumber}",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = run.displayTitle.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$statusLabel · ${run.headBranch.orEmpty()} @ ${run.headSha.take(7)}",
                    style = MonoCodeStyle,
                    color = statusColor,
                )
            }
        }
    }
}

@Composable
private fun CreateTagReleaseDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, Boolean, Boolean, Boolean) -> Unit,
) {
    var tagName by remember { mutableStateOf("v1.0.0") }
    var releaseTitle by remember { mutableStateOf("") }
    var releaseNotes by remember { mutableStateOf("") }
    var createRelease by remember { mutableStateOf(true) }
    var draft by remember { mutableStateOf(false) }
    var prerelease by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Tag / Release") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = tagName,
                    onValueChange = { tagName = it },
                    label = { Text("Tag name (e.g. v0.0.3)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Also create GitHub Release")
                    Switch(checked = createRelease, onCheckedChange = { createRelease = it })
                }
                if (createRelease) {
                    OutlinedTextField(
                        value = releaseTitle,
                        onValueChange = { releaseTitle = it },
                        label = { Text("Release title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = releaseNotes,
                        onValueChange = { releaseNotes = it },
                        label = { Text("Release notes (Markdown)") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Save as Draft")
                        Switch(checked = draft, onCheckedChange = { draft = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Pre-release")
                        Switch(checked = prerelease, onCheckedChange = { prerelease = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(tagName, releaseTitle, releaseNotes, createRelease, draft, prerelease) },
                enabled = tagName.isNotBlank(),
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
