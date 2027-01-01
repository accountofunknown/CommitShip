package io.commitship.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import io.commitship.app.ui.theme.MonoCodeStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.commitship.app.ui.CommitShipUiState
import io.commitship.app.ui.GitHubHubController
import io.commitship.app.ui.GitHubHubState
import io.commitship.app.ui.HubSection

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GitHubHubScreen(
    uiState: CommitShipUiState,
    hubState: GitHubHubState,
    hub: GitHubHubController,
    onSelectBranch: (String) -> Unit,
    onOpenFileInEditor: (String) -> Unit = {},
    onRefreshCiAndReleases: () -> Unit = {},
    onCreateTagRelease: (
        tagName: String,
        title: String,
        notes: String,
        createRelease: Boolean,
        draft: Boolean,
        prerelease: Boolean,
    ) -> Unit = { _, _, _, _, _, _ -> },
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
        // Stitch GitHub Hub header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "GitHub Hub",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = repo.fullName,
                    style = MonoCodeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                onClick = { hub.refreshActiveSection() },
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = "Refresh",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // Pill section switcher with live counts
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HubSection.entries.forEach { section ->
                val selected = hubState.activeSection == section
                val pillLabel = when (section) {
                    HubSection.PULL_REQUESTS -> if (hubState.pullRequests.isNotEmpty()) "PRs (${hubState.pullRequests.size})" else "PRs"
                    HubSection.ISSUES -> if (hubState.issues.isNotEmpty()) "Issues (${hubState.issues.size})" else "Issues"
                    else -> section.label
                }
                Surface(
                    onClick = { hub.setSection(section) },
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    shape = CircleShape,
                    border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        text = pillLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
        }

        if (hubState.loading || hubState.actionBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        when (hubState.activeSection) {
            HubSection.ACTIONS_CI -> ActionsCiPane(
                uiState = uiState,
                workflows = hubState.workflows,
                actionBusy = hubState.actionBusy,
                onRefresh = onRefreshCiAndReleases,
                onDispatchWorkflow = hub::dispatchWorkflow,
                onInspectRun = hub::openRunInspector,
                onRerunRun = hub::rerunWorkflowRun,
                onRerunFailed = hub::rerunFailedJobs,
                onCancelRun = hub::cancelWorkflowRun,
                onOpenUrl = onOpenUrl,
            )
            HubSection.RELEASES_TAGS -> ReleasesTagsPane(
                uiState = uiState,
                actionBusy = hubState.actionBusy,
                onRefresh = onRefreshCiAndReleases,
                onUpdateRelease = hub::updateRelease,
                onDeleteRelease = hub::deleteRelease,
                onDeleteTag = hub::deleteTag,
                onCreateTagRelease = onCreateTagRelease,
                onOpenUrl = onOpenUrl,
            )
            HubSection.BRANCHES_COMMITS -> GitBranchesCommitsPane(
                uiState = uiState,
                hubState = hubState,
                onRefresh = hub::refreshActiveSection,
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
                onRefresh = hub::refreshPullRequests,
                onFilterChange = hub::setPrFilter,
                onCreatePr = { showCreatePrDialog = true },
                onSelectPr = hub::openPullRequestDetail,
                onLoadMore = hub::loadMorePullRequests,
            )
            HubSection.ISSUES -> IssuesPane(
                hubState = hubState,
                onRefresh = hub::refreshIssues,
                onFilterChange = hub::setIssueFilter,
                onCreateIssue = { showCreateIssueDialog = true },
                onSelectIssue = hub::openIssueDetail,
                onLoadMore = hub::loadMoreIssues,
            )
            HubSection.DISCUSSIONS -> DiscussionsPane(
                hubState = hubState,
                onRefresh = hub::refreshDiscussions,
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
                onRefresh = hub::refreshRepoDetailsAndTeam,
                onToggleStar = hub::toggleStar,
                onToggleWatch = hub::toggleWatch,
                onFork = hub::forkCurrentRepo,
                onUpdateRepoInfo = { desc, home, topics -> hub.updateRepoMetadata(desc, home, topics) },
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
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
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
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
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
            onUpdateBranch = { hub.updatePullRequestBranch(prDetail.pr.number, prDetail.pr.head.sha) },
            onEditPr = { title, body -> hub.editPullRequest(prDetail.pr.number, title, body) },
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
            currentUserLogin = uiState.currentUser?.login,
            onDismiss = hub::closeIssueDetail,
            onComment = { hub.commentOnIssue(issueDetail.issue.number, it) },
            onEditIssue = { title, body -> hub.editIssue(issueDetail.issue.number, title, body) },
            onToggleSelfAssign = { login, assigned -> hub.toggleIssueSelfAssign(issueDetail.issue.number, login, assigned) },
            onChangeState = { newState -> hub.updateIssueState(issueDetail.issue.number, newState) },
            onAddLabel = { label -> hub.addLabel(issueDetail.issue.number, label, isPr = false) },
            onRemoveLabel = { label -> hub.removeLabel(issueDetail.issue.number, label, isPr = false) },
            onOpenUrl = onOpenUrl,
        )
    }
}
