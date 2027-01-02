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
import io.commitship.core.github.GitHubMilestone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import io.commitship.core.github.PrReviewThreadItem
import io.commitship.core.github.CodeownersRule
import io.commitship.core.github.CommitLineCommentItem
import io.commitship.core.github.CommunityProfileResponse
import io.commitship.core.github.PendingReviewDraftComment
import io.commitship.core.github.PrTimelineEventItem
import io.commitship.core.github.RepoContentEntry
import io.commitship.core.github.SubIssueItem
import io.commitship.core.github.PrMergeQueueInfo
import io.commitship.core.github.extractSuggestionBlock
import io.commitship.core.github.filterPatchHideWhitespace
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.text.style.TextOverflow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IssueDetailSheet(
    detail: IssueDetailState,
    repoLabels: List<GitHubLabel> = emptyList(),
    milestones: List<GitHubMilestone> = emptyList(),
    currentUserLogin: String? = null,
    onDismiss: () -> Unit,
    onComment: (String) -> Unit,
    onEditComment: (commentId: Long, newBody: String) -> Unit = { _, _ -> },
    onDeleteComment: (commentId: Long) -> Unit = {},
    onReactIssue: (content: String) -> Unit = {},
    onReactComment: (commentId: Long, content: String) -> Unit = { _, _ -> },
    onAssignMilestone: (milestoneNumber: Int?) -> Unit = {},
    onEditIssue: (title: String, body: String) -> Unit = { _, _ -> },
    onToggleSelfAssign: (login: String, currentlyAssigned: Boolean) -> Unit = { _, _ -> },
    onToggleLock: (currentlyLocked: Boolean) -> Unit = {},
    issueTemplates: List<RepoContentEntry> = emptyList(),
    subIssues: List<SubIssueItem> = emptyList(),
    communityProfile: CommunityProfileResponse? = null,
    onToggleTaskItem: (Int) -> Unit = {},
    onTransferIssue: (String) -> Unit = {},
    onConvertToDiscussion: () -> Unit = {},
    onMinimizeComment: (commentNodeId: String) -> Unit = {},
    onCreateBranchFromIssue: () -> Unit = {},
    onPinIssue: (pin: Boolean) -> Unit = {},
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
                Spacer(Modifier.height(4.dp))
                MilestonePickerChip(
                    currentMilestone = issue.milestone,
                    availableMilestones = milestones,
                    enabled = !detail.actionBusy,
                    onSelectMilestone = onAssignMilestone,
                )
                val issueBody = issue.body
                if (!issueBody.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    ComposeMarkdownView(markdown = issueBody, onOpenUrl = onOpenUrl, initialCharLimit = 4000)
                }
                Spacer(Modifier.height(6.dp))
                ReactionBar(
                    reactions = issue.reactions,
                    enabled = !detail.actionBusy,
                    onReact = onReactIssue,
                )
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
                    OutlinedButton(
                        onClick = onCreateBranchFromIssue,
                        enabled = !detail.actionBusy,
                    ) { Text("+ Branch") }
                    OutlinedButton(
                        onClick = { onToggleLock(issue.locked) },
                        enabled = !detail.actionBusy,
                    ) { Text(if (issue.locked) "Unlock" else "Lock") }
                    if (issue.nodeId.isNotBlank()) {
                        OutlinedButton(
                            onClick = { onPinIssue(true) },
                            enabled = !detail.actionBusy,
                        ) { Text("Pin") }
                        OutlinedButton(
                            onClick = { onPinIssue(false) },
                            enabled = !detail.actionBusy,
                        ) { Text("Unpin") }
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
                item(key = "issue_extras_panel") {
                    IssueExtrasPanel(
                        body = detail.issue.body.orEmpty(),
                        templates = issueTemplates,
                        subIssues = subIssues,
                        communityProfile = communityProfile,
                        onToggleTask = onToggleTaskItem,
                        onTransferIssue = onTransferIssue,
                        onConvertToDiscussion = onConvertToDiscussion,
                    )
                }
                items(detail.comments, key = { it.id }) { c ->
                    EditableCommentCard(
                        comment = c,
                        currentUserLogin = currentUserLogin,
                        actionBusy = detail.actionBusy,
                        onReact = { onReactComment(c.id, it) },
                        onEdit = { onEditComment(c.id, it) },
                        onDelete = { onDeleteComment(c.id) },
                        onOpenUrl = onOpenUrl,
                    )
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
