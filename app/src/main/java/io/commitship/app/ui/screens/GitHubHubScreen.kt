package io.commitship.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.commitship.app.ui.CommitShipUiState
import io.commitship.app.ui.GitHubHubController
import io.commitship.app.ui.GitHubHubState
import io.commitship.app.ui.HubSection
import io.commitship.app.ui.IssueDetailState
import io.commitship.app.ui.PullRequestDetailState
import io.commitship.app.ui.theme.LocalDiffColors
import io.commitship.app.ui.theme.MonoCodeStyle
import io.commitship.core.github.CommitDetailResponse

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GitHubHubScreen(
    uiState: CommitShipUiState,
    hubState: GitHubHubState,
    hub: GitHubHubController,
    onSelectBranch: (String) -> Unit,
    onOpenFileInEditor: (String) -> Unit = {},
    onOpenUrl: (String) -> Unit,
) {
    val repo = uiState.selectedRepo
    if (repo == null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                text = "Select a repository from the Repos tab to manage Branches, PRs, Issues, Discussions, and Team settings.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    var showCreateBranchDialog by remember { mutableStateOf(false) }
    var showMergeBranchDialog by remember { mutableStateOf(false) }
    var showCompareDialog by remember { mutableStateOf(false) }
    var pendingDeleteBranch by remember { mutableStateOf<String?>(null) }
    var showCreatePrDialog by remember { mutableStateOf(false) }
    var showCreateIssueDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Section switcher + Refresh
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HubSection.entries.forEach { section ->
                    FilterChip(
                        selected = hubState.activeSection == section,
                        onClick = { hub.setSection(section) },
                        label = { Text(section.label) },
                    )
                }
            }
            IconButton(onClick = { hub.refreshActiveSection() }) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh")
            }
        }

        if (hubState.loading || hubState.actionBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        when (hubState.activeSection) {
            HubSection.BRANCHES_COMMITS -> GitBranchesCommitsPane(
                uiState = uiState,
                hubState = hubState,
                onSelectBranch = onSelectBranch,
                onOpenCreateBranch = { showCreateBranchDialog = true },
                onOpenMergeBranch = { showMergeBranchDialog = true },
                onOpenCompare = { showCompareDialog = true },
                onClearCompare = hub::clearCompare,
                onRequestDeleteBranch = { pendingDeleteBranch = it },
                onInspectCommit = hub::openCommitDetail,
            )
            HubSection.PULL_REQUESTS -> PullRequestsPane(
                hubState = hubState,
                onFilterChange = hub::setPrFilter,
                onCreatePr = { showCreatePrDialog = true },
                onSelectPr = hub::openPullRequestDetail,
                onLoadMore = hub::loadMorePullRequests,
            )
            HubSection.ISSUES -> IssuesPane(
                hubState = hubState,
                onFilterChange = hub::setIssueFilter,
                onCreateIssue = { showCreateIssueDialog = true },
                onSelectIssue = hub::openIssueDetail,
                onLoadMore = hub::loadMoreIssues,
            )
            HubSection.DISCUSSIONS -> DiscussionsPane(
                hubState = hubState,
                onOpenUrl = onOpenUrl,
            )
            HubSection.CODE_SEARCH -> CodeSearchPane(
                hubState = hubState,
                onSearch = hub::searchCode,
                onOpenFileInEditor = onOpenFileInEditor,
                onOpenUrl = onOpenUrl,
            )
            HubSection.REPO_TEAM -> RepoTeamPane(
                uiState = uiState,
                hubState = hubState,
                onToggleStar = hub::toggleStar,
                onFork = hub::forkCurrentRepo,
                onUpdateRepoInfo = hub::updateRepoMetadata,
                onOpenUrl = onOpenUrl,
            )
        }
    }

    // --- Dialogs & Detail Sheets ---

    if (showCreateBranchDialog) {
        var name by remember { mutableStateOf("") }
        var fromBranch by remember { mutableStateOf(uiState.selectedBranch) }
        AlertDialog(
            onDismissRequest = { showCreateBranchDialog = false },
            title = { Text("Create Branch") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("New branch name") },
                        placeholder = { Text("feature/my-change") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = fromBranch,
                        onValueChange = { fromBranch = it },
                        label = { Text("Source branch") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        hub.createBranch(name, fromBranch)
                        showCreateBranchDialog = false
                    },
                    enabled = name.isNotBlank() && fromBranch.isNotBlank(),
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateBranchDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showMergeBranchDialog) {
        var base by remember { mutableStateOf(uiState.selectedBranch) }
        var head by remember { mutableStateOf("") }
        var message by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showMergeBranchDialog = false },
            title = { Text("Merge Branches") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = base,
                        onValueChange = { base = it },
                        label = { Text("Base (target) branch") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = head,
                        onValueChange = { head = it },
                        label = { Text("Head (source) branch") },
                        placeholder = { Text("feature/my-change") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = message,
                        onValueChange = { message = it },
                        label = { Text("Merge commit message (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        hub.mergeBranches(base, head, message)
                        showMergeBranchDialog = false
                    },
                    enabled = base.isNotBlank() && head.isNotBlank() && base != head,
                ) { Text("Merge") }
            },
            dismissButton = {
                TextButton(onClick = { showMergeBranchDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showCompareDialog) {
        var base by remember { mutableStateOf(repo.defaultBranch) }
        var head by remember { mutableStateOf(uiState.selectedBranch) }
        AlertDialog(
            onDismissRequest = { showCompareDialog = false },
            title = { Text("Compare Branches / Refs") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = base,
                        onValueChange = { base = it },
                        label = { Text("Base ref") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = head,
                        onValueChange = { head = it },
                        label = { Text("Head ref") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        hub.compareBranches(base.trim(), head.trim())
                        showCompareDialog = false
                    },
                    enabled = base.isNotBlank() && head.isNotBlank(),
                ) { Text("Compare") }
            },
            dismissButton = {
                TextButton(onClick = { showCompareDialog = false }) { Text("Cancel") }
            },
        )
    }

    pendingDeleteBranch?.let { branchToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteBranch = null },
            title = { Text("Delete branch '$branchToDelete'?") },
            text = { Text("This deletes the remote branch ref on GitHub. The default branch (${repo.defaultBranch}) is protected.") },
            confirmButton = {
                Button(
                    onClick = {
                        hub.deleteBranch(branchToDelete)
                        pendingDeleteBranch = null
                    },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteBranch = null }) { Text("Cancel") }
            },
        )
    }

    if (showCreatePrDialog) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var head by remember { mutableStateOf(uiState.selectedBranch) }
        var base by remember { mutableStateOf(repo.defaultBranch) }
        AlertDialog(
            onDismissRequest = { showCreatePrDialog = false },
            title = { Text("New Pull Request") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = head,
                        onValueChange = { head = it },
                        label = { Text("Head branch (your changes)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = base,
                        onValueChange = { base = it },
                        label = { Text("Base branch (merge into)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("Description") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        hub.createPullRequest(title, body, head, base)
                        showCreatePrDialog = false
                    },
                    enabled = title.isNotBlank() && head.isNotBlank() && base.isNotBlank() && head != base,
                ) { Text("Open PR") }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePrDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showCreateIssueDialog) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var labels by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateIssueDialog = false },
            title = { Text("New Issue") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("Description") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = labels,
                        onValueChange = { labels = it },
                        label = { Text("Labels (comma-separated)") },
                        placeholder = { Text("bug, enhancement") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        hub.createIssue(title, body, labels)
                        showCreateIssueDialog = false
                    },
                    enabled = title.isNotBlank(),
                ) { Text("Create Issue") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateIssueDialog = false }) { Text("Cancel") }
            },
        )
    }

    hubState.commitDetail?.let { detail ->
        CommitDetailSheet(
            detail = detail,
            onDismiss = hub::closeCommitDetail,
            onOpenUrl = onOpenUrl,
        )
    }

    hubState.selectedPrDetail?.let { prDetail ->
        PullRequestDetailSheet(
            detail = prDetail,
            repoLabels = hubState.repoLabels,
            onDismiss = hub::closePullRequestDetail,
            onComment = { hub.commentOnPullRequest(prDetail.pr.number, it) },
            onReview = { event, body -> hub.submitPullRequestReview(prDetail.pr.number, event, body) },
            onMerge = { method -> hub.mergePullRequest(prDetail.pr.number, method, null) },
            onChangeState = { newState -> hub.updatePullRequestState(prDetail.pr.number, newState) },
            onAddLabel = { label -> hub.addLabel(prDetail.pr.number, label, isPr = true) },
            onRemoveLabel = { label -> hub.removeLabel(prDetail.pr.number, label, isPr = true) },
            onOpenUrl = onOpenUrl,
        )
    }

    hubState.selectedIssueDetail?.let { issueDetail ->
        IssueDetailSheet(
            detail = issueDetail,
            repoLabels = hubState.repoLabels,
            onDismiss = hub::closeIssueDetail,
            onComment = { hub.commentOnIssue(issueDetail.issue.number, it) },
            onChangeState = { newState -> hub.updateIssueState(issueDetail.issue.number, newState) },
            onAddLabel = { label -> hub.addLabel(issueDetail.issue.number, label, isPr = false) },
            onRemoveLabel = { label -> hub.removeLabel(issueDetail.issue.number, label, isPr = false) },
            onOpenUrl = onOpenUrl,
        )
    }
}
