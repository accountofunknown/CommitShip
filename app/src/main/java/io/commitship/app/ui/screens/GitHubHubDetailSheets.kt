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
internal fun CommitDetailSheet(
    detail: CommitDetailResponse,
    commitComments: List<CommitLineCommentItem> = emptyList(),
    onPostCommitComment: (String) -> Unit = {},
    defaultBranch: String = "main",
    onCreateTag: (String) -> Unit = {},
    onCherryPick: (String) -> Unit = {},
    onRevertCommit: (String) -> Unit = {},
    onExportPatch: () -> Unit = {},
    onExportDiff: () -> Unit = {},
    exportedPatchPreview: String? = null,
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onExportPatch) { Text("Export .patch") }
                OutlinedButton(onClick = onExportDiff) { Text("Export .diff") }
            }
            if (!exportedPatchPreview.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Patch / Diff Export", style = MaterialTheme.typography.labelMedium)
                            TextButton(onClick = { clipboard.setText(AnnotatedString(exportedPatchPreview)) }) { Text("Copy") }
                        }
                        Text(exportedPatchPreview.take(900), style = MonoCodeStyle, maxLines = 6, overflow = TextOverflow.Ellipsis)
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
                item(key = "commit_tools_panel") {
                    CommitToolsPanel(
                        sha = detail.sha,
                        defaultBranch = defaultBranch,
                        comments = commitComments,
                        onPostComment = onPostCommitComment,
                        onCreateTag = onCreateTag,
                        onCherryPick = onCherryPick,
                        onRevertCommit = onRevertCommit,
                    )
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
    milestones: List<GitHubMilestone> = emptyList(),
    reviewThreads: List<PrReviewThreadItem> = emptyList(),
    codeowners: List<CodeownersRule> = emptyList(),
    timelineEvents: List<PrTimelineEventItem> = emptyList(),
    pendingReviewDrafts: List<PendingReviewDraftComment> = emptyList(),
    onQueuePendingReview: (path: String, line: Int, body: String) -> Unit = { _, _, _ -> },
    onSubmitBatchedReview: (event: String, body: String) -> Unit = { _, _ -> },
    onRevertPr: () -> Unit = {},
    onCommitSuggestion: (path: String, startLine: Int, endLine: Int, replacement: String) -> Unit = { _, _, _, _ -> },
    mergeQueueInfo: PrMergeQueueInfo? = null,
    onLoadMergeQueue: () -> Unit = {},
    onEnqueueMergeQueue: () -> Unit = {},
    onExportPatch: () -> Unit = {},
    onExportDiff: () -> Unit = {},
    currentUserLogin: String? = null,
    onDismiss: () -> Unit,
    onComment: (String) -> Unit,
    onEditComment: (commentId: Long, newBody: String) -> Unit = { _, _ -> },
    onDeleteComment: (commentId: Long) -> Unit = {},
    onReactIssue: (content: String) -> Unit = {},
    onReactComment: (commentId: Long, content: String) -> Unit = { _, _ -> },
    onAssignMilestone: (milestoneNumber: Int?) -> Unit = {},
    onRequestReviewers: (rawUsernames: String) -> Unit = {},
    onToggleDraft: (convertToDraft: Boolean) -> Unit = {},
    onToggleAutoMerge: (enable: Boolean, mergeMethod: String) -> Unit = { _, _ -> },
    onPostInlineComment: (path: String, line: Int, body: String) -> Unit = { _, _, _ -> },
    onToggleThreadResolved: (threadId: String, currentlyResolved: Boolean) -> Unit = { _, _ -> },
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
    var showReviewersDialog by remember(pr.number) { mutableStateOf(false) }
    var hideWhitespace by remember(pr.number) { mutableStateOf(false) }
    var sideBySideDiff by remember(pr.number) { mutableStateOf(false) }
    var showFileTree by remember(pr.number) { mutableStateOf(false) }
    var jumpFileFilter by remember(pr.number) { mutableStateOf<String?>(null) }
    var inlineCommentTarget by remember(pr.number) { mutableStateOf<String?>(null) }
    var viewedFiles by remember(pr.number) { mutableStateOf(emptySet<String>()) }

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
                Spacer(Modifier.height(4.dp))
                MilestonePickerChip(
                    currentMilestone = pr.milestone,
                    availableMilestones = milestones,
                    enabled = !detail.actionBusy,
                    onSelectMilestone = onAssignMilestone,
                )
                val prBody = pr.body
                if (!prBody.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    ComposeMarkdownView(markdown = prBody, onOpenUrl = onOpenUrl, initialCharLimit = 4000)
                }
                Spacer(Modifier.height(6.dp))
                ReactionBar(
                    reactions = null,
                    enabled = !detail.actionBusy,
                    onReact = onReactIssue,
                )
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
                            onClick = { showReviewersDialog = true },
                            enabled = !detail.actionBusy,
                        ) { Text("Reviewers") }
                        OutlinedButton(
                            onClick = onUpdateBranch,
                            enabled = !detail.actionBusy,
                        ) { Text("Update branch") }
                        if (pr.nodeId.isNotBlank()) {
                            OutlinedButton(
                                onClick = { onToggleDraft(!pr.draft) },
                                enabled = !detail.actionBusy,
                            ) { Text(if (pr.draft) "Mark Ready" else "Convert to Draft") }
                            OutlinedButton(
                                onClick = { onToggleAutoMerge(true, mergeMethod) },
                                enabled = !detail.actionBusy,
                            ) { Text("Auto-Merge") }
                        }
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
                if (detail.checkRuns.isNotEmpty()) {
                    item(key = "pr_check_runs") {
                        PrCheckRunsStrip(checkRuns = detail.checkRuns, onOpenUrl = onOpenUrl)
                    }
                }
                if (reviewThreads.isNotEmpty()) {
                    item(key = "pr_extras_panel") {
                    PrExtrasPanel(
                        codeowners = codeowners,
                        timelineEvents = timelineEvents,
                        pendingDrafts = pendingReviewDrafts,
                        onSubmitBatchedReview = onSubmitBatchedReview,
                        onRevertPr = onRevertPr,
                    )
                }
                item(key = "pr_threads_header") {
                        Text("Review Threads (${reviewThreads.size})", style = MaterialTheme.typography.titleSmall)
                    }
                    items(reviewThreads, key = { "rt_${it.id}" }) { th ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${th.path}${th.line?.let { ":$it" }.orEmpty()} · ${if (th.isResolved) "Resolved" else "Open"}",
                                        style = MonoCodeStyle,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(
                                        onClick = { onToggleThreadResolved(th.id, th.isResolved) },
                                        enabled = !detail.actionBusy,
                                    ) { Text(if (th.isResolved) "Unresolve" else "Resolve") }
                                }
                                if (th.previewBody.isNotBlank()) {
                                    Text(
                                        text = "@${th.authorLogin.ifBlank { "reviewer" }}: ${th.previewBody.take(180)}",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                    }
                }
                item(key = "pr_queue_export_bar") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val mqLabel = when {
                            mergeQueueInfo?.enqueued == true -> "Queue #${mergeQueueInfo.position ?: "?"} · ${mergeQueueInfo.state}"
                            else -> "Check Queue"
                        }
                        OutlinedButton(onClick = onLoadMergeQueue) { Text(mqLabel) }
                        if (mergeQueueInfo?.enqueued != true) {
                            OutlinedButton(onClick = onEnqueueMergeQueue) { Text("Enqueue") }
                        }
                        TextButton(onClick = onExportPatch) { Text(".patch") }
                        TextButton(onClick = onExportDiff) { Text(".diff") }
                    }
                }
                if (detail.reviewComments.isNotEmpty()) {
                    item(key = "pr_review_comments_header") {
                        Text("Inline Review Comments (${detail.reviewComments.size})", style = MaterialTheme.typography.titleSmall)
                    }
                    items(detail.reviewComments, key = { "rc_${it.id}" }) { rc ->
                        PrInlineReviewCommentCard(comment = rc, onOpenUrl = onOpenUrl)
                        val suggestion = remember(rc.body) { extractSuggestionBlock(rc.body) }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        ) {
                            TextButton(
                                onClick = {
                                    val quoted = rc.body.lines().joinToString("\n") { "> $it" }
                                    commentText = if (commentText.isBlank()) "$quoted\n\n" else "$commentText\n$quoted\n\n"
                                },
                            ) { Text("Quote") }
                            if (suggestion != null) {
                                Button(
                                    onClick = {
                                        val ln = rc.line ?: rc.originalLine ?: 1
                                        onCommitSuggestion(rc.path, ln, ln, suggestion)
                                    },
                                ) { Text("Commit Suggestion") }
                            }
                        }
                    }
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Changed Files (${viewedFiles.size}/${detail.files.size} viewed)",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        FilterChip(
                            selected = hideWhitespace,
                            onClick = { hideWhitespace = !hideWhitespace },
                            label = { Text("Hide WS") },
                        )
                        FilterChip(
                            selected = sideBySideDiff,
                            onClick = { sideBySideDiff = !sideBySideDiff },
                            label = { Text(if (sideBySideDiff) "Side-by-Side" else "Unified") },
                        )
                        FilterChip(
                            selected = showFileTree,
                            onClick = { showFileTree = !showFileTree },
                            label = { Text("Tree") },
                        )
                    }
                }
                if (showFileTree) {
                    item(key = "pr_file_tree_jump") {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Jump to file (${detail.files.size})", style = MaterialTheme.typography.labelMedium)
                                    if (jumpFileFilter != null) {
                                        TextButton(onClick = { jumpFileFilter = null }) { Text("All files") }
                                    }
                                }
                                detail.files.forEach { tf ->
                                    TextButton(
                                        onClick = { jumpFileFilter = tf.filename; showFileTree = false },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = "${tf.filename} (+${tf.additions} -${tf.deletions})",
                                            style = MonoCodeStyle,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                val visiblePrFiles = if (jumpFileFilter == null) detail.files else detail.files.filter { it.filename == jumpFileFilter }
                items(visiblePrFiles, key = { it.filename }) { f ->
                    val isViewed = f.filename in viewedFiles
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = isViewed,
                                    onCheckedChange = { checked ->
                                        viewedFiles = if (checked) viewedFiles + f.filename else viewedFiles - f.filename
                                    },
                                )
                                Text(
                                    text = "${f.status.uppercase()} ${f.filename} (+${f.additions}/-${f.deletions})",
                                    style = MonoCodeStyle,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = { inlineCommentTarget = f.filename },
                                    enabled = !detail.actionBusy,
                                ) { Text("+ Inline") }
                            }
                            if (!isViewed) {
                                val rawPatch = f.patch
                                if (!rawPatch.isNullOrBlank()) {
                                    val displayPatch = if (hideWhitespace) filterPatchHideWhitespace(rawPatch) else rawPatch
                                    if (sideBySideDiff) {
                                        SideBySideDiffPanel(displayPatch)
                                    } else {
                                        Text(displayPatch.take(800), style = MonoCodeStyle)
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Text("Comments (${detail.comments.size})", style = MaterialTheme.typography.titleSmall)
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

    if (showReviewersDialog) {
        var usernames by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReviewersDialog = false },
            title = { Text("Request Reviewers") },
            text = {
                OutlinedTextField(
                    value = usernames,
                    onValueChange = { usernames = it },
                    label = { Text("GitHub usernames (comma-separated)") },
                    placeholder = { Text("octocat, reviewer2") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRequestReviewers(usernames)
                        showReviewersDialog = false
                    },
                    enabled = usernames.isNotBlank() && !detail.actionBusy,
                ) { Text("Request") }
            },
            dismissButton = {
                TextButton(onClick = { showReviewersDialog = false }) { Text("Cancel") }
            },
        )
    }

    inlineCommentTarget?.let { targetPath ->
        var lineText by remember(targetPath) { mutableStateOf("1") }
        var bodyText by remember(targetPath) { mutableStateOf("") }
        val parsedLine = lineText.trim().toIntOrNull()
        AlertDialog(
            onDismissRequest = { inlineCommentTarget = null },
            title = { Text("Inline Comment") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(targetPath, style = MonoCodeStyle, color = MaterialTheme.colorScheme.primary)
                    OutlinedTextField(
                        value = lineText,
                        onValueChange = { lineText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Diff line number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = bodyText,
                        onValueChange = { bodyText = it },
                        label = { Text("Review comment") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (parsedLine != null && parsedLine > 0) {
                            onPostInlineComment(targetPath, parsedLine, bodyText)
                            inlineCommentTarget = null
                        }
                    },
                    enabled = parsedLine != null && parsedLine > 0 && bodyText.isNotBlank() && !detail.actionBusy,
                ) { Text("Post") }
            },
            dismissButton = {
                TextButton(onClick = { inlineCommentTarget = null }) { Text("Cancel") }
            },
        )
    }
}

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
