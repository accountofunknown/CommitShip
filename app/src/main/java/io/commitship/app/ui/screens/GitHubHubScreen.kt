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
            HubSection.REPO_TEAM -> RepoTeamPane(
                uiState = uiState,
                hubState = hubState,
                onToggleStar = hub::toggleStar,
                onFork = hub::forkCurrentRepo,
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
            onDismiss = hub::closePullRequestDetail,
            onComment = { hub.commentOnPullRequest(prDetail.pr.number, it) },
            onReview = { event, body -> hub.submitPullRequestReview(prDetail.pr.number, event, body) },
            onMerge = { method -> hub.mergePullRequest(prDetail.pr.number, method, null) },
            onChangeState = { newState -> hub.updatePullRequestState(prDetail.pr.number, newState) },
            onOpenUrl = onOpenUrl,
        )
    }

    hubState.selectedIssueDetail?.let { issueDetail ->
        IssueDetailSheet(
            detail = issueDetail,
            onDismiss = hub::closeIssueDetail,
            onComment = { hub.commentOnIssue(issueDetail.issue.number, it) },
            onChangeState = { newState -> hub.updateIssueState(issueDetail.issue.number, newState) },
            onOpenUrl = onOpenUrl,
        )
    }
}

@Composable
private fun GitBranchesCommitsPane(
    uiState: CommitShipUiState,
    hubState: GitHubHubState,
    onSelectBranch: (String) -> Unit,
    onOpenCreateBranch: () -> Unit,
    onOpenMergeBranch: () -> Unit,
    onOpenCompare: () -> Unit,
    onClearCompare: () -> Unit,
    onRequestDeleteBranch: (String) -> Unit,
    onInspectCommit: (String) -> Unit,
) {
    val repo = uiState.selectedRepo ?: return
    val diffColors = LocalDiffColors.current
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(onClick = onOpenCreateBranch) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Branch")
                }
                OutlinedButton(onClick = onOpenMergeBranch) {
                    Icon(Icons.Default.CallMerge, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Merge")
                }
                OutlinedButton(onClick = onOpenCompare) {
                    Icon(Icons.Default.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Compare")
                }
            }
        }

        hubState.compareResult?.let { cmp ->
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${hubState.compareBase}...${hubState.compareHead}",
                                style = MonoCodeStyle,
                                fontWeight = FontWeight.SemiBold,
                            )
                            TextButton(onClick = onClearCompare) { Text("Clear") }
                        }
                        Text(
                            text = "Status: ${cmp.status} · Ahead ${cmp.aheadBy} · Behind ${cmp.behindBy} · ${cmp.files.size} file(s)",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        cmp.files.take(8).forEach { f ->
                            Text(
                                text = "${f.status.take(1).uppercase()} ${f.filename} (+${f.additions}/-${f.deletions})",
                                style = MonoCodeStyle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        item {
            Text("Branches (${uiState.branches.size})", style = MaterialTheme.typography.titleSmall)
        }
        items(uiState.branches, key = { it.name }) { branch ->
            val isCurrent = branch.name == uiState.selectedBranch
            val isDefault = branch.name == repo.defaultBranch
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { if (!isCurrent) onSelectBranch(branch.name) },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.AccountTree, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = branch.name + if (isDefault) " (default)" else "",
                            style = MonoCodeStyle,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        )
                        Text(
                            text = branch.commit.sha.take(7) + if (branch.protected) " · protected" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!isDefault && !branch.protected) {
                        IconButton(onClick = { onRequestDeleteBranch(branch.name) }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete branch",
                                tint = diffColors.deletedFg,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text("Recent Commits on ${uiState.selectedBranch} (tap to inspect)", style = MaterialTheme.typography.titleSmall)
        }
        items(uiState.commits, key = { it.sha }) { commit ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onInspectCommit(commit.sha) },
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = commit.commit.message.lineSequence().firstOrNull().orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${commit.sha.take(7)} · ${commit.commit.author?.name ?: "unknown"}",
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun PullRequestsPane(
    hubState: GitHubHubState,
    onFilterChange: (String) -> Unit,
    onCreatePr: () -> Unit,
    onSelectPr: (io.commitship.core.github.GitHubPullRequestItem) -> Unit,
    onLoadMore: () -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("open", "closed", "all").forEach { st ->
                        FilterChip(
                            selected = hubState.prFilterState == st,
                            onClick = { onFilterChange(st) },
                            label = { Text(st.replaceFirstChar { it.uppercase() }) },
                        )
                    }
                }
                FilledTonalButton(onClick = onCreatePr) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PR")
                }
            }
        }
        if (hubState.pullRequests.isEmpty() && !hubState.loading) {
            item {
                Text(
                    text = "No ${hubState.prFilterState} pull requests.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(hubState.pullRequests, key = { it.number }) { pr ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectPr(pr) },
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "#${pr.number} ${pr.title}",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${pr.head.ref} → ${pr.base.ref} · ${pr.state}${if (pr.draft) " (draft)" else ""} · @${pr.user?.login ?: "unknown"}",
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (hubState.hasMorePrs) {
            item {
                OutlinedButton(
                    onClick = onLoadMore,
                    enabled = !hubState.loading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (hubState.loading) "Loading..." else "Load more pull requests")
                }
            }
        }
    }
}

@Composable
private fun IssuesPane(
    hubState: GitHubHubState,
    onFilterChange: (String) -> Unit,
    onCreateIssue: () -> Unit,
    onSelectIssue: (io.commitship.core.github.GitHubIssueItem) -> Unit,
    onLoadMore: () -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("open", "closed", "all").forEach { st ->
                        FilterChip(
                            selected = hubState.issueFilterState == st,
                            onClick = { onFilterChange(st) },
                            label = { Text(st.replaceFirstChar { it.uppercase() }) },
                        )
                    }
                }
                FilledTonalButton(onClick = onCreateIssue) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Issue")
                }
            }
        }
        if (hubState.issues.isEmpty() && !hubState.loading) {
            item {
                Text(
                    text = "No ${hubState.issueFilterState} issues.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(hubState.issues, key = { it.number }) { issue ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectIssue(issue) },
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "#${issue.number} ${issue.title}",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${issue.state} · @${issue.user?.login ?: "unknown"} · ${issue.comments} comment(s)",
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (issue.labels.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            issue.labels.forEach { lbl ->
                                AssistChip(onClick = {}, label = { Text(lbl.name) })
                            }
                        }
                    }
                }
            }
        }
        if (hubState.hasMoreIssues) {
            item {
                OutlinedButton(
                    onClick = onLoadMore,
                    enabled = !hubState.loading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (hubState.loading) "Loading..." else "Load more issues")
                }
            }
        }
    }
}

@Composable
private fun DiscussionsPane(
    hubState: GitHubHubState,
    onOpenUrl: (String) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        hubState.discussionsMessage?.let { msg ->
            item {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(hubState.discussions, key = { it.number }) { disc ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { if (disc.url.isNotBlank()) onOpenUrl(disc.url) },
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "#${disc.number} ${disc.title}",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (disc.categoryName.isNotBlank()) {
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Text(
                                    text = disc.categoryName,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    if (disc.bodyText.isNotBlank()) {
                        Text(
                            text = disc.bodyText,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = "@${disc.authorLogin} · ${disc.commentCount} comment(s)",
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun RepoTeamPane(
    uiState: CommitShipUiState,
    hubState: GitHubHubState,
    onToggleStar: () -> Unit,
    onFork: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val detail = hubState.repoDetail
    val repo = uiState.selectedRepo ?: return
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(repo.fullName, style = MaterialTheme.typography.titleMedium)
                    val desc = detail?.description ?: repo.description
                    if (!desc.isNullOrBlank()) {
                        Text(desc, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (detail != null) {
                        Text(
                            text = "★ ${detail.stargazersCount}  ·  Forks ${detail.forksCount}  ·  Open Issues ${detail.openIssuesCount}",
                            style = MonoCodeStyle,
                        )
                        Text(
                            text = "Visibility: ${if (detail.isPrivate) "Private" else "Public"} · License: ${detail.license?.spdxId ?: "None"} · Default: ${detail.defaultBranch}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        detail.permissions?.let { p ->
                            val roles = buildList {
                                if (p.admin) add("Admin")
                                if (p.maintain) add("Maintain")
                                if (p.push) add("Push")
                                if (p.triage) add("Triage")
                                if (p.pull) add("Pull")
                            }.joinToString(", ")
                            Text(
                                text = "Your permissions: ${roles.ifBlank { "Read" }}",
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = onToggleStar, enabled = !hubState.actionBusy) {
                            Icon(
                                if (hubState.isStarred) Icons.Default.Star else Icons.Default.StarBorder,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (hubState.isStarred) "Starred" else "Star")
                        }
                        OutlinedButton(onClick = onFork, enabled = !hubState.actionBusy) {
                            Text("Fork")
                        }
                        val url = detail?.htmlUrl?.ifBlank { repo.htmlUrl } ?: repo.htmlUrl
                        if (url.isNotBlank()) {
                            OutlinedButton(onClick = { onOpenUrl(url) }) {
                                Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        item {
            Text("Collaborators (${hubState.collaborators.size})", style = MaterialTheme.typography.titleSmall)
        }
        hubState.collaboratorsMessage?.let { msg ->
            item {
                Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(hubState.collaborators, key = { it.login }) { c ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("@${c.login}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(
                        text = c.roleName ?: when {
                            c.permissions?.admin == true -> "admin"
                            c.permissions?.push == true -> "write"
                            else -> "read"
                        },
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommitDetailSheet(
    detail: CommitDetailResponse,
    onDismiss: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val diffColors = LocalDiffColors.current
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
                Text("Commit ${detail.sha.take(7)}", style = MaterialTheme.typography.titleMedium)
                if (detail.htmlUrl.isNotBlank()) {
                    TextButton(onClick = { onOpenUrl(detail.htmlUrl) }) { Text("GitHub") }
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
private fun PullRequestDetailSheet(
    detail: PullRequestDetailState,
    onDismiss: () -> Unit,
    onComment: (String) -> Unit,
    onReview: (event: String, body: String) -> Unit,
    onMerge: (method: String) -> Unit,
    onChangeState: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val pr = detail.pr
    var commentText by remember(pr.number) { mutableStateOf("") }
    var mergeMethod by remember(pr.number) { mutableStateOf("squash") }
    var showMergeConfirm by remember(pr.number) { mutableStateOf(false) }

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
                    if (pr.htmlUrl.isNotBlank()) {
                        TextButton(onClick = { onOpenUrl(pr.htmlUrl) }) { Text("GitHub") }
                    }
                }
                Text(
                    text = "${pr.head.ref} → ${pr.base.ref} · ${pr.state}",
                    style = MonoCodeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val prBody = pr.body
                if (!prBody.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(prBody, style = MaterialTheme.typography.bodyMedium)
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
                            Text(c.body, style = MaterialTheme.typography.bodySmall)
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IssueDetailSheet(
    detail: IssueDetailState,
    onDismiss: () -> Unit,
    onComment: (String) -> Unit,
    onChangeState: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val issue = detail.issue
    var commentText by remember(issue.number) { mutableStateOf("") }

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
                    if (issue.htmlUrl.isNotBlank()) {
                        TextButton(onClick = { onOpenUrl(issue.htmlUrl) }) { Text("GitHub") }
                    }
                }
                Text(
                    text = "${issue.state} · @${issue.user?.login ?: "unknown"}",
                    style = MonoCodeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val issueBody = issue.body
                if (!issueBody.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(issueBody, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onChangeState(if (issue.state == "open") "closed" else "open") },
                    enabled = !detail.actionBusy,
                ) {
                    Text(if (issue.state == "open") "Close Issue" else "Reopen Issue")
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
                            Text(c.body, style = MaterialTheme.typography.bodySmall)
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
}
