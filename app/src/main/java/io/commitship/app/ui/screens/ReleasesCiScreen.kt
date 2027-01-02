package io.commitship.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Pending
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.commitship.app.ui.CommitShipUiState
import io.commitship.app.ui.components.ComposeMarkdownView
import io.commitship.app.ui.components.formatRelativeTime
import io.commitship.app.ui.theme.LocalDiffColors
import io.commitship.app.ui.theme.MonoCodeStyle
import androidx.compose.material.icons.filled.AutoAwesome
import io.commitship.core.github.GeneratedReleaseNotes
import io.commitship.core.github.GitHubRelease
import io.commitship.core.github.RepoWorkflowItem
import io.commitship.core.github.WorkflowRun

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionsCiPane(
    uiState: CommitShipUiState,
    workflows: List<RepoWorkflowItem>,
    actionBusy: Boolean = false,
    onRefresh: () -> Unit,
    onDispatchWorkflow: (workflowId: Long, workflowName: String) -> Unit,
    onInspectRun: (WorkflowRun) -> Unit,
    onRerunRun: (Long) -> Unit,
    onRerunFailed: (Long) -> Unit = {},
    onCancelRun: (Long) -> Unit,
    onDeleteRun: (Long) -> Unit = {},
    onOpenDeploymentsAndVars: () -> Unit = {},
    onOpenUrl: (String) -> Unit,
) {
    val activeWorkflows = remember(workflows) { workflows.filter { it.state == "active" } }
    var showDispatchDialog by remember { mutableStateOf(false) }
    var pendingDeleteRunId by remember { mutableStateOf<Long?>(null) }

    PullToRefreshBox(
        isRefreshing = uiState.releasesLoading,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (activeWorkflows.isNotEmpty()) {
                item(key = "dispatch_cta") {
                    Button(
                        onClick = {
                            if (activeWorkflows.size == 1) {
                                val wf = activeWorkflows.first()
                                onDispatchWorkflow(wf.id, wf.name)
                            } else {
                                showDispatchDialog = true
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Dispatch Workflow")
                    }
                }
            }

            item(key = "deployments_vars_cta") {
                OutlinedButton(
                    onClick = onOpenDeploymentsAndVars,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Deployments, Environments & Variables")
                }
            }

            if (uiState.workflowRuns.isEmpty()) {
                item(key = "empty_runs") {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "No GitHub Actions runs found for this repository.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            } else {
                items(uiState.workflowRuns, key = { it.id }) { run ->
                    StitchWorkflowRunCard(
                        run = run,
                        actionBusy = actionBusy,
                        onInspect = { onInspectRun(run) },
                        onRerun = { onRerunRun(run.id) },
                        onRerunFailed = { onRerunFailed(run.id) },
                        onCancel = { onCancelRun(run.id) },
                        onDelete = { pendingDeleteRunId = run.id },
                        onOpenLogs = {
                            if (run.htmlUrl.isNotBlank()) onOpenUrl(run.htmlUrl) else onInspectRun(run)
                        },
                    )
                }
            }
        }
    }

    if (showDispatchDialog) {
        AlertDialog(
            onDismissRequest = { showDispatchDialog = false },
            title = { Text("Dispatch Workflow (${uiState.selectedBranch})") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    activeWorkflows.forEach { wf ->
                        Surface(
                            onClick = {
                                showDispatchDialog = false
                                onDispatchWorkflow(wf.id, wf.name)
                            },
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(wf.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    wf.path,
                                    style = MonoCodeStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDispatchDialog = false }) { Text("Close") }
            },
        )
    }

    pendingDeleteRunId?.let { runId ->
        AlertDialog(
            onDismissRequest = { pendingDeleteRunId = null },
            title = { Text("Delete Workflow Run?") },
            text = { Text("This permanently deletes workflow run #$runId and its logs from GitHub Actions.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteRun(runId)
                        pendingDeleteRunId = null
                    },
                    enabled = !actionBusy,
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteRunId = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun StitchWorkflowRunCard(
    run: WorkflowRun,
    actionBusy: Boolean,
    onInspect: () -> Unit,
    onRerun: () -> Unit,
    onRerunFailed: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit = {},
    onOpenLogs: () -> Unit,
) {
    val diffColors = LocalDiffColors.current
    val isActive = run.status != "completed"
    val isSuccess = !isActive && run.conclusion == "success"

    val pillBg = when {
        isActive -> diffColors.ciRunningBg
        isSuccess -> diffColors.ciPassBg
        else -> diffColors.ciFailBg
    }
    val pillFg = when {
        isActive -> diffColors.ciRunning
        isSuccess -> diffColors.ciPass
        else -> diffColors.ciFail
    }
    val pillIcon = when {
        isActive -> Icons.Default.Pending
        isSuccess -> Icons.Default.CheckCircle
        else -> Icons.Default.Cancel
    }
    val pillLabel = when {
        isActive -> "Running"
        isSuccess -> "Passing"
        else -> run.conclusion?.replaceFirstChar { it.uppercase() } ?: "Failed"
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onInspect),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = run.name?.ifBlank { null }
                        ?: run.displayTitle?.ifBlank { null }
                        ?: "Workflow #${run.runNumber}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(8.dp))
                Surface(color = pillBg, shape = CircleShape) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(pillIcon, contentDescription = null, tint = pillFg, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(pillLabel, style = MaterialTheme.typography.labelSmall, color = pillFg)
                    }
                }
            }

            val meta = listOfNotNull(
                run.headBranch?.ifBlank { null },
                run.headSha.take(7).ifBlank { null },
                formatRelativeTime(run.updatedAt.ifBlank { run.createdAt }).ifBlank { null },
            ).joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MonoCodeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val subtitle = run.displayTitle?.ifBlank { null }
            if (subtitle != null && subtitle != run.name) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = if (isActive) onOpenLogs else onInspect,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = if (isActive) "View Logs" else "Inspect Jobs",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                OutlinedButton(
                    onClick = if (isActive) onCancel else onRerun,
                    enabled = !actionBusy,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = if (isActive) "Cancel Run" else "Re-run",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (!isActive) {
                    IconButton(
                        onClick = onDelete,
                        enabled = !actionBusy,
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete workflow run",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            if (!isActive && !isSuccess) {
                OutlinedButton(
                    onClick = onRerunFailed,
                    enabled = !actionBusy,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Re-run Failed Jobs Only",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReleasesTagsPane(
    uiState: CommitShipUiState,
    actionBusy: Boolean = false,
    releaseNotesLoading: Boolean = false,
    onRefresh: () -> Unit,
    onUpdateRelease: (
        releaseId: Long,
        tagName: String,
        title: String,
        notes: String,
        draft: Boolean,
        prerelease: Boolean,
    ) -> Unit = { _, _, _, _, _, _ -> },
    onDeleteRelease: (releaseId: Long, tagName: String) -> Unit,
    onDeleteTag: (tagName: String) -> Unit = {},
    onCreateTagRelease: (
        tagName: String,
        title: String,
        notes: String,
        createRelease: Boolean,
        draft: Boolean,
        prerelease: Boolean,
    ) -> Unit,
    onGenerateReleaseNotes: (tagName: String, onResult: (GeneratedReleaseNotes) -> Unit) -> Unit = { _, _ -> },
    onOpenUrl: (String) -> Unit,
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingEditRelease by remember { mutableStateOf<GitHubRelease?>(null) }
    var pendingDeleteRelease by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var pendingDeleteTag by remember { mutableStateOf<String?>(null) }
    var showAllTags by remember { mutableStateOf(false) }

    PullToRefreshBox(
        isRefreshing = uiState.releasesLoading,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "create_release_cta") {
                Button(
                    onClick = { showCreateDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Create Tag & Release")
                }
            }

            item(key = "releases_heading") {
                Text("Releases (${uiState.releases.size})", style = MaterialTheme.typography.titleSmall)
            }
            if (uiState.releases.isEmpty()) {
                item(key = "empty_releases") {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "No GitHub Releases published yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            } else {
                items(uiState.releases, key = { it.id }) { release ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = release.htmlUrl.isNotBlank()) {
                                onOpenUrl(release.htmlUrl)
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${release.tagName} · ${release.name?.ifBlank { null } ?: release.tagName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                val flags = listOfNotNull(
                                    if (release.draft) "Draft" else null,
                                    if (release.prerelease) "Pre-release" else null,
                                ).joinToString(" · ")
                                if (flags.isNotEmpty()) {
                                    Text(
                                        text = flags,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                val releaseBody = release.body?.trim().orEmpty()
                                if (releaseBody.isNotEmpty()) {
                                    Spacer(Modifier.height(6.dp))
                                    ComposeMarkdownView(
                                        markdown = releaseBody,
                                        onOpenUrl = onOpenUrl,
                                        initialCharLimit = 1200,
                                    )
                                }
                            }
                            IconButton(
                                onClick = { pendingEditRelease = release },
                                enabled = !actionBusy,
                            ) {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = "Edit release ${release.tagName}",
                                )
                            }
                            IconButton(
                                onClick = { pendingDeleteRelease = release.id to release.tagName },
                                enabled = !actionBusy,
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Delete release ${release.tagName}",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "tags_heading") {
                Text("Tags (${uiState.tags.size})", style = MaterialTheme.typography.titleSmall)
            }
            if (uiState.tags.isEmpty()) {
                item(key = "empty_tags") {
                    Text(
                        text = "No tags yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                val visibleTags = if (showAllTags) uiState.tags else uiState.tags.take(15)
                items(visibleTags, key = { it.name }) { tag ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Default.LocalOffer,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(tag.name, style = MonoCodeStyle, modifier = Modifier.weight(1f))
                            Text(
                                text = tag.commit.sha.take(7),
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            IconButton(
                                onClick = { pendingDeleteTag = tag.name },
                                enabled = !actionBusy,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Delete tag ${tag.name}",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
                if (uiState.tags.size > 15) {
                    item(key = "toggle_all_tags") {
                        OutlinedButton(
                            onClick = { showAllTags = !showAllTags },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (showAllTags) "Show fewer tags" else "Show all ${uiState.tags.size} tags")
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateTagReleaseDialog(
            releaseNotesLoading = releaseNotesLoading,
            onGenerateNotes = onGenerateReleaseNotes,
            onDismiss = { showCreateDialog = false },
            onConfirm = { tag, title, notes, createRelease, draft, prerelease ->
                showCreateDialog = false
                onCreateTagRelease(tag, title, notes, createRelease, draft, prerelease)
            },
        )
    }

    pendingDeleteRelease?.let { (releaseId, tagName) ->
        AlertDialog(
            onDismissRequest = { pendingDeleteRelease = null },
            title = { Text("Delete Release $tagName?") },
            text = { Text("This deletes the GitHub Release page for $tagName. The Git tag itself remains intact.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteRelease(releaseId, tagName)
                        pendingDeleteRelease = null
                    },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteRelease = null }) { Text("Cancel") }
            },
        )
    }

    pendingEditRelease?.let { rel ->
        var editTitle by remember(rel.id) { mutableStateOf(rel.name.orEmpty()) }
        var editNotes by remember(rel.id) { mutableStateOf(rel.body.orEmpty()) }
        var editDraft by remember(rel.id) { mutableStateOf(rel.draft) }
        var editPrerelease by remember(rel.id) { mutableStateOf(rel.prerelease) }
        AlertDialog(
            onDismissRequest = { pendingEditRelease = null },
            title = { Text("Edit Release ${rel.tagName}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it },
                        label = { Text("Release title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = editNotes,
                        onValueChange = { editNotes = it },
                        label = { Text("Release notes") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Draft")
                        Switch(checked = editDraft, onCheckedChange = { editDraft = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Pre-release")
                        Switch(checked = editPrerelease, onCheckedChange = { editPrerelease = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateRelease(rel.id, rel.tagName, editTitle, editNotes, editDraft, editPrerelease)
                        pendingEditRelease = null
                    },
                    enabled = !actionBusy,
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { pendingEditRelease = null }) { Text("Cancel") }
            },
        )
    }

    pendingDeleteTag?.let { tagName ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTag = null },
            title = { Text("Delete Tag $tagName?") },
            text = { Text("This permanently deletes the Git tag ref 'refs/tags/$tagName' on GitHub.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTag(tagName)
                        pendingDeleteTag = null
                    },
                    enabled = !actionBusy,
                ) { Text("Delete Tag") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTag = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun CreateTagReleaseDialog(
    releaseNotesLoading: Boolean = false,
    onGenerateNotes: (tagName: String, onResult: (GeneratedReleaseNotes) -> Unit) -> Unit = { _, _ -> },
    onDismiss: () -> Unit,
    onConfirm: (
        tagName: String,
        title: String,
        notes: String,
        createRelease: Boolean,
        draft: Boolean,
        prerelease: Boolean,
    ) -> Unit,
) {
    var tagName by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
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
                    label = { Text("Tag name (e.g. v2.3.0)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Also publish GitHub Release")
                    Switch(checked = createRelease, onCheckedChange = { createRelease = it })
                }
                if (createRelease) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Release title (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(
                        onClick = {
                            onGenerateNotes(tagName) { generated ->
                                if (title.isBlank() && generated.name.isNotBlank()) {
                                    title = generated.name
                                }
                                if (generated.body.isNotBlank()) {
                                    notes = generated.body
                                }
                            }
                        },
                        enabled = tagName.isNotBlank() && !releaseNotesLoading,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (releaseNotesLoading) "Generating Notes..." else "Auto-Generate Notes")
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Release notes") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Draft")
                        Switch(checked = draft, onCheckedChange = { draft = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Pre-release")
                        Switch(checked = prerelease, onCheckedChange = { prerelease = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(tagName, title, notes, createRelease, draft, prerelease) },
                enabled = tagName.isNotBlank(),
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
