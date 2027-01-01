package io.commitship.app.ui.screens

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import io.commitship.core.github.GitHubLabel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.commitship.app.ui.IssueDetailState
import io.commitship.app.ui.PullRequestDetailState
import io.commitship.app.ui.theme.LocalDiffColors
import io.commitship.app.ui.components.ComposeMarkdownView
import io.commitship.app.ui.theme.MonoCodeStyle
import io.commitship.core.github.CommitDetailResponse


@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CommitDetailSheet(
    detail: CommitDetailResponse,
    onDismiss: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val diffColors = LocalDiffColors.current
    val clipboard = LocalClipboardManager.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Commit ${detail.sha.take(7)}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { clipboard.setText(AnnotatedString(detail.sha)) }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy full SHA", modifier = Modifier.size(18.dp))
                    }
                    if (detail.htmlUrl.isNotBlank()) {
                        TextButton(onClick = { onOpenUrl(detail.htmlUrl) }) { Text("GitHub") }
                    }
                }
            }
            Text(detail.commit.message, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "+${detail.stats.additions} / -${detail.stats.deletions} across ${detail.files.size} file(s)",
                style = MonoCodeStyle,
                color = MaterialTheme.colorScheme.primary,
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(detail.files, key = { it.filename }) { f ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "${f.status.uppercase()} ${f.filename} (+${f.additions}/-${f.deletions})",
                                style = MonoCodeStyle,
                                color = when (f.status) {
                                    "added" -> diffColors.addedFg
                                    "removed" -> diffColors.deletedFg
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                            )
                            f.patch?.take(1500)?.let { patch ->
                                Text(patch, style = MonoCodeStyle)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PullRequestDetailSheet(
    detail: PullRequestDetailState,
    repoLabels: List<GitHubLabel> = emptyList(),
    onDismiss: () -> Unit,
    onComment: (String) -> Unit,
    onReview: (event: String, body: String) -> Unit,
    onMerge: (method: String) -> Unit,
    onUpdateBranch: () -> Unit = {},
    onEditPr: (title: String, body: String) -> Unit = { _, _ -> },
    onChangeState: (String) -> Unit,
    onAddLabel: (String) -> Unit = {},
    onRemoveLabel: (String) -> Unit = {},
    onOpenUrl: (String) -> Unit,
) {
    val pr = detail.pr
    var commentText by rememberSaveable(pr.number) { mutableStateOf("") }
    var mergeMethod by rememberSaveable(pr.number) { mutableStateOf("squash") }
    var showMergeConfirm by remember(pr.number) { mutableStateOf(false) }
    var showEditPrDialog by remember(pr.number) { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("#${pr.number} ${pr.title}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { showEditPrDialog = true },
                            enabled = !detail.actionBusy,
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit pull request", modifier = Modifier.size(18.dp))
                        }
                        if (pr.htmlUrl.isNotBlank()) {
                            TextButton(onClick = { onOpenUrl(pr.htmlUrl) }) { Text("GitHub") }
                        }
                    }
                }
                Text(
                    text = "${pr.head.ref} → ${pr.base.ref} · ${pr.state}",
                    style = MonoCodeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                EditableLabelsRow(currentLabels = pr.labels, availableLabels = repoLabels, onAdd = onAddLabel, onRemove = onRemoveLabel)
                val prBody = pr.body
                if (!prBody.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    ComposeMarkdownView(markdown = prBody, onOpenUrl = onOpenUrl, initialCharLimit = 4000)
                }
            }

            if (pr.state == "open") {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("squash", "merge", "rebase").forEach { m ->
                            FilterChip(
                                selected = mergeMethod == m,
                                onClick = { mergeMethod = m },
                                label = { Text(m.replaceFirstChar { it.uppercase() }) },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { showMergeConfirm = true },
                            enabled = !detail.actionBusy,
                        ) { Text("Merge ($mergeMethod)") }
                        FilledTonalButton(
                            onClick = { onReview("APPROVE", commentText.ifBlank { "Approved via CommitShip" }) },
                            enabled = !detail.actionBusy,
                        ) { Text("Approve") }
                        OutlinedButton(
                            onClick = { onReview("REQUEST_CHANGES", commentText.ifBlank { "Changes requested" }) },
                            enabled = !detail.actionBusy,
                        ) { Text("Request Changes") }
                        OutlinedButton(
                            onClick = onUpdateBranch,
                            enabled = !detail.actionBusy,
                        ) { Text("Update branch") }
                        OutlinedButton(
                            onClick = { onChangeState("closed") },
                            enabled = !detail.actionBusy,
                        ) { Text("Close") }
                    }
                }
            } else if (!pr.merged) {
                item {
                    OutlinedButton(
                        onClick = { onChangeState("open") },
                        enabled = !detail.actionBusy,
                    ) { Text("Reopen PR") }
                }
            }

            if (detail.loading) {
                item {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else {
                item {
                    Text("Changed Files (${detail.files.size})", style = MaterialTheme.typography.titleSmall)
                }
                items(detail.files, key = { it.filename }) { f ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${f.status.uppercase()} ${f.filename} (+${f.additions}/-${f.deletions})", style = MonoCodeStyle)
                            f.patch?.take(800)?.let { Text(it, style = MonoCodeStyle) }
                        }
                    }
                }

                item {
                    Text("Comments (${detail.comments.size})", style = MaterialTheme.typography.titleSmall)
                }
                items(detail.comments, key = { it.id }) { c ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("@${c.user?.login ?: "unknown"}", style = MonoCodeStyle, color = MaterialTheme.colorScheme.primary)
                            ComposeMarkdownView(markdown = c.body, onOpenUrl = onOpenUrl, initialCharLimit = 2500)
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = commentText,
                    onValueChange = { commentText = it },
                    label = { Text("Add a comment or review note") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                )
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = {
                        onComment(commentText)
                        commentText = ""
                    },
                    enabled = commentText.isNotBlank() && !detail.actionBusy,
                ) { Text("Post Comment") }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showMergeConfirm) {
        AlertDialog(
            onDismissRequest = { showMergeConfirm = false },
            title = { Text("Merge Pull Request #${pr.number}?") },
            text = {
                Text(
                    "Merge '${pr.head.ref}' into '${pr.base.ref}' using $mergeMethod? This updates the remote branch immediately."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showMergeConfirm = false
                        onMerge(mergeMethod)
                    },
                    enabled = !detail.actionBusy,
                ) { Text("Confirm Merge") }
            },
            dismissButton = {
                TextButton(onClick = { showMergeConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (showEditPrDialog) {
        var editTitle by remember(pr.number, pr.title) { mutableStateOf(pr.title) }
        var editBody by remember(pr.number, pr.body) { mutableStateOf(pr.body.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showEditPrDialog = false },
            title = { Text("Edit Pull Request #${pr.number}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = editBody,
                        onValueChange = { editBody = it },
                        label = { Text("Description") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onEditPr(editTitle, editBody)
                        showEditPrDialog = false
                    },
                    enabled = editTitle.isNotBlank() && !detail.actionBusy,
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditPrDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IssueDetailSheet(
    detail: IssueDetailState,
    repoLabels: List<GitHubLabel> = emptyList(),
    currentUserLogin: String? = null,
    onDismiss: () -> Unit,
    onComment: (String) -> Unit,
    onEditIssue: (title: String, body: String) -> Unit = { _, _ -> },
    onToggleSelfAssign: (login: String, currentlyAssigned: Boolean) -> Unit = { _, _ -> },
    onChangeState: (String) -> Unit,
    onAddLabel: (String) -> Unit = {},
    onRemoveLabel: (String) -> Unit = {},
    onOpenUrl: (String) -> Unit,
) {
    val issue = detail.issue
    var commentText by rememberSaveable(issue.number) { mutableStateOf("") }
    var showEditIssueDialog by remember(issue.number) { mutableStateOf(false) }
    val selfAssigned = !currentUserLogin.isNullOrBlank() &&
        issue.assignees.any { it.login.equals(currentUserLogin, ignoreCase = true) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("#${issue.number} ${issue.title}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { showEditIssueDialog = true },
                            enabled = !detail.actionBusy,
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit issue", modifier = Modifier.size(18.dp))
                        }
                        if (issue.htmlUrl.isNotBlank()) {
                            TextButton(onClick = { onOpenUrl(issue.htmlUrl) }) { Text("GitHub") }
                        }
                    }
                }
                Text(
                    text = "${issue.state} · @${issue.user?.login ?: "unknown"}",
                    style = MonoCodeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                EditableLabelsRow(currentLabels = issue.labels, availableLabels = repoLabels, onAdd = onAddLabel, onRemove = onRemoveLabel)
                val issueBody = issue.body
                if (!issueBody.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    ComposeMarkdownView(markdown = issueBody, onOpenUrl = onOpenUrl, initialCharLimit = 4000)
                }
                Spacer(Modifier.height(8.dp))
                if (issue.assignees.isNotEmpty()) {
                    Text(
                        text = "Assignees: ${issue.assignees.joinToString(", ") { "@${it.login}" }}",
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(6.dp))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { onChangeState(if (issue.state == "open") "closed" else "open") },
                        enabled = !detail.actionBusy,
                    ) {
                        Text(if (issue.state == "open") "Close Issue" else "Reopen Issue")
                    }
                    if (!currentUserLogin.isNullOrBlank()) {
                        FilledTonalButton(
                            onClick = { onToggleSelfAssign(currentUserLogin, selfAssigned) },
                            enabled = !detail.actionBusy,
                        ) {
                            Text(if (selfAssigned) "Unassign me" else "Assign to me")
                        }
                    }
                }
            }

            if (detail.loading) {
                item {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else {
                item {
                    Text("Comments (${detail.comments.size})", style = MaterialTheme.typography.titleSmall)
                }
                items(detail.comments, key = { it.id }) { c ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("@${c.user?.login ?: "unknown"}", style = MonoCodeStyle, color = MaterialTheme.colorScheme.primary)
                            ComposeMarkdownView(markdown = c.body, onOpenUrl = onOpenUrl, initialCharLimit = 2500)
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = commentText,
                    onValueChange = { commentText = it },
                    label = { Text("Write a comment") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                )
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = {
                        onComment(commentText)
                        commentText = ""
                    },
                    enabled = commentText.isNotBlank() && !detail.actionBusy,
                ) { Text("Post Comment") }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showEditIssueDialog) {
        var editTitle by remember(issue.number, issue.title) { mutableStateOf(issue.title) }
        var editBody by remember(issue.number, issue.body) { mutableStateOf(issue.body.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showEditIssueDialog = false },
            title = { Text("Edit Issue #${issue.number}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = editBody,
                        onValueChange = { editBody = it },
                        label = { Text("Description") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onEditIssue(editTitle, editBody)
                        showEditIssueDialog = false
                    },
                    enabled = editTitle.isNotBlank() && !detail.actionBusy,
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditIssueDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun EditableLabelsRow(
    currentLabels: List<GitHubLabel>,
    availableLabels: List<GitHubLabel>,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    var showPicker by remember { mutableStateOf(false) }
    val currentNames = remember(currentLabels) { currentLabels.map { it.name }.toSet() }
    val addable = remember(availableLabels, currentNames) {
        availableLabels.filter { it.name !in currentNames }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        currentLabels.forEach { label ->
            AssistChip(
                onClick = { onRemove(label.name) },
                label = { Text(label.name) },
                trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Remove ${label.name}", modifier = Modifier.size(14.dp)) },
            )
        }
        Box {
            AssistChip(
                onClick = { showPicker = true },
                enabled = addable.isNotEmpty(),
                label = { Text("+ Label") },
            )
            DropdownMenu(expanded = showPicker, onDismissRequest = { showPicker = false }) {
                addable.forEach { label ->
                    DropdownMenuItem(
                        text = { Text(label.name) },
                        onClick = {
                            showPicker = false
                            onAdd(label.name)
                        },
                    )
                }
            }
        }
    }
}
