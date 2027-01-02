package io.commitship.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.ViewKanban
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import io.commitship.app.security.BiometricAuthHelper
import io.commitship.app.ui.CommitShipUiState
import io.commitship.app.ui.components.StitchSearchBar
import io.commitship.app.ui.GitHubHubState
import io.commitship.app.ui.theme.LocalDiffColors
import io.commitship.app.ui.theme.MonoCodeStyle
import io.commitship.core.github.DiscussionItem


@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GitBranchesCommitsPane(
    uiState: CommitShipUiState,
    hubState: GitHubHubState,
    onRefresh: () -> Unit = {},
    onSelectBranch: (String) -> Unit,
    onOpenCreateBranch: () -> Unit,
    onOpenMergeBranch: () -> Unit,
    onOpenCompare: () -> Unit,
    onClearCompare: () -> Unit,
    onRequestDeleteBranch: (String) -> Unit,
    onInspectCommit: (String) -> Unit,
    onSyncFork: (String) -> Unit = {},
    onInspectBranchProtection: (String) -> Unit = {},
    onOpenFileHistory: () -> Unit = {},
) {
    val repo = uiState.selectedRepo ?: return
    val diffColors = LocalDiffColors.current
    val clipboard = LocalClipboardManager.current
    var commitFilter by remember { mutableStateOf("") }
    val filteredCommits = remember(uiState.commits, commitFilter) {
        val q = commitFilter.trim()
        if (q.isEmpty()) uiState.commits
        else uiState.commits.filter { c ->
            c.sha.contains(q, ignoreCase = true) ||
                c.commit.message.contains(q, ignoreCase = true) ||
                (c.commit.author?.name?.contains(q, ignoreCase = true) == true)
        }
    }
    PullToRefreshBox(
        isRefreshing = uiState.workspaceLoading || hubState.loading,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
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
                    Icon(Icons.AutoMirrored.Filled.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Compare")
                }
                OutlinedButton(onClick = onOpenFileHistory) {
                    Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("History / Blame")
                }
            }
        }

        if (hubState.repoDetail?.fork == true) {
            item(key = "sync_fork_banner_branches") {
                SyncForkBanner(
                    detail = hubState.repoDetail,
                    selectedBranch = uiState.selectedBranch,
                    actionBusy = hubState.actionBusy,
                    onSyncFork = onSyncFork,
                )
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
                    if (branch.protected) {
                        IconButton(onClick = { onInspectBranchProtection(branch.name) }) {
                            Icon(
                                Icons.Default.Shield,
                                contentDescription = "Inspect branch protection",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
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
            Spacer(Modifier.height(6.dp))
            StitchSearchBar(
                query = commitFilter,
                onQueryChange = { commitFilter = it },
                placeholder = "Filter commits by message, author, or SHA...",
                modifier = Modifier.fillMaxWidth(),
            )
        }
        items(filteredCommits, key = { it.sha }) { commit ->
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${commit.sha.take(7)} · ${commit.commit.author?.name ?: "unknown"}",
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { clipboard.setText(AnnotatedString(commit.sha)) },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = "Copy full SHA",
                                modifier = Modifier.size(15.dp),
                            )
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
internal fun PullRequestsPane(
    hubState: GitHubHubState,
    onRefresh: () -> Unit = {},
    onFilterChange: (String) -> Unit,
    onCreatePr: () -> Unit,
    onSelectPr: (io.commitship.core.github.GitHubPullRequestItem) -> Unit,
    onLoadMore: () -> Unit,
) {
    val diffColors = LocalDiffColors.current
    var prFilter by remember { mutableStateOf("") }
    val filteredPrs = remember(hubState.pullRequests, prFilter) {
        val q = prFilter.trim()
        if (q.isEmpty()) hubState.pullRequests
        else hubState.pullRequests.filter { pr ->
            "#${pr.number}".contains(q, ignoreCase = true) ||
                pr.title.contains(q, ignoreCase = true) ||
                pr.head.ref.contains(q, ignoreCase = true) ||
                pr.base.ref.contains(q, ignoreCase = true) ||
                (pr.user?.login?.contains(q, ignoreCase = true) == true) ||
                pr.labels.any { it.name.contains(q, ignoreCase = true) } ||
                (pr.milestone?.title?.contains(q, ignoreCase = true) == true)
        }
    }
    PullToRefreshBox(
        isRefreshing = hubState.loading,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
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
            Spacer(Modifier.height(8.dp))
            StitchSearchBar(
                query = prFilter,
                onQueryChange = { prFilter = it },
                placeholder = "Filter PRs by #number, title, branch, label...",
                modifier = Modifier.fillMaxWidth(),
            )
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
        items(filteredPrs, key = { it.number }) { pr ->
            val (pillLabel, pillBg, pillFg) = when {
                pr.merged -> Triple("Merged", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                pr.draft -> Triple("Draft", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                pr.state == "open" -> Triple("Open", diffColors.ciPassBg, diffColors.ciPass)
                else -> Triple("Closed", diffColors.ciFailBg, diffColors.ciFail)
            }
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectPr(pr) },
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "#${pr.number} ${pr.title}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(8.dp))
                        Surface(color = pillBg, shape = CircleShape) {
                            Text(
                                text = pillLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = pillFg,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    Text(
                        text = "${pr.head.ref} → ${pr.base.ref} · @${pr.user?.login ?: "unknown"}",
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (pr.labels.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            pr.labels.forEach { lbl ->
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = CircleShape,
                                ) {
                                    Text(
                                        text = lbl.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    }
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IssuesPane(
    hubState: GitHubHubState,
    onRefresh: () -> Unit = {},
    onFilterChange: (String) -> Unit,
    onCreateIssue: () -> Unit,
    onSelectIssue: (io.commitship.core.github.GitHubIssueItem) -> Unit,
    onOpenMilestones: () -> Unit = {},
    onOpenLabels: () -> Unit = {},
    onOpenProjects: () -> Unit = {},
    onLoadMore: () -> Unit,
) {
    val diffColors = LocalDiffColors.current
    var issueFilter by remember { mutableStateOf("") }
    val filteredIssues = remember(hubState.issues, issueFilter) {
        val q = issueFilter.trim()
        if (q.isEmpty()) hubState.issues
        else hubState.issues.filter { issue ->
            "#${issue.number}".contains(q, ignoreCase = true) ||
                issue.title.contains(q, ignoreCase = true) ||
                (issue.user?.login?.contains(q, ignoreCase = true) == true) ||
                issue.assignees.any { it.login.contains(q, ignoreCase = true) } ||
                issue.labels.any { it.name.contains(q, ignoreCase = true) } ||
                (issue.milestone?.title?.contains(q, ignoreCase = true) == true)
        }
    }
    PullToRefreshBox(
        isRefreshing = hubState.loading,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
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
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = onOpenMilestones) {
                    Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Milestones")
                }
                OutlinedButton(onClick = onOpenLabels) {
                    Icon(Icons.Default.Label, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Labels")
                }
                OutlinedButton(onClick = onOpenProjects) {
                    Icon(Icons.Default.ViewKanban, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Projects")
                }
            }
            Spacer(Modifier.height(8.dp))
            StitchSearchBar(
                query = issueFilter,
                onQueryChange = { issueFilter = it },
                placeholder = "Filter issues by #number, title, label, milestone...",
                modifier = Modifier.fillMaxWidth(),
            )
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
        items(filteredIssues, key = { it.number }) { issue ->
            val isOpen = issue.state == "open"
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectIssue(issue) },
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "#${issue.number} ${issue.title}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = if (isOpen) diffColors.ciPassBg else diffColors.ciFailBg,
                            shape = CircleShape,
                        ) {
                            Text(
                                text = if (isOpen) "Open" else "Closed",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isOpen) diffColors.ciPass else diffColors.ciFail,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    val milestoneTag = issue.milestone?.title?.let { " · ⚑ $it" }.orEmpty()
                    Text(
                        text = "@${issue.user?.login ?: "unknown"} · ${issue.comments} comment(s)$milestoneTag" +
                            if (issue.assignees.isNotEmpty()) " · → ${issue.assignees.joinToString(", ") { "@${it.login}" }}" else "",
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (issue.labels.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            issue.labels.forEach { lbl ->
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = CircleShape,
                                ) {
                                    Text(
                                        text = lbl.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DiscussionsPane(
    hubState: GitHubHubState,
    onRefresh: () -> Unit = {},
    onLoadCategories: () -> Unit = {},
    onCreateDiscussion: (categoryId: String, title: String, body: String) -> Unit = { _, _, _ -> },
    onReplyDiscussion: (discussionId: String, body: String) -> Unit = { _, _ -> },
    onUpvoteDiscussion: (discussionId: String) -> Unit = {},
    onLockDiscussion: (discussionId: String, lock: Boolean) -> Unit = { _, _ -> },
    onCloseDiscussion: (discussionId: String) -> Unit = {},
    onPinDiscussion: (discussionId: String) -> Unit = {},
    onDeleteDiscussion: (discussionId: String) -> Unit = {},
    onOpenUrl: (String) -> Unit,
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var replyTarget by remember { mutableStateOf<DiscussionItem?>(null) }

    PullToRefreshBox(
        isRefreshing = hubState.loading,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "disc_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                FilledTonalButton(
                    onClick = {
                        onLoadCategories()
                        showCreateDialog = true
                    },
                    enabled = !hubState.actionBusy,
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New Discussion")
                }
            }
        }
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
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "@${disc.authorLogin} · ${disc.commentCount} comment(s)",
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        if (disc.id.isNotBlank()) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                TextButton(
                                    onClick = { onUpvoteDiscussion(disc.id) },
                                    enabled = !hubState.actionBusy,
                                ) { Text("▲ Upvote") }
                                TextButton(
                                    onClick = { onLockDiscussion(disc.id, true) },
                                    enabled = !hubState.actionBusy,
                                ) { Text("Lock") }
                                TextButton(
                                    onClick = { onCloseDiscussion(disc.id) },
                                    enabled = !hubState.actionBusy,
                                ) { Text("Close") }
                                TextButton(
                                    onClick = { replyTarget = disc },
                                    enabled = !hubState.actionBusy,
                                ) { Text("Reply") }
                                TextButton(
                                    onClick = { onPinDiscussion(disc.id) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                ) { Text("Pin") }
                                TextButton(
                                    onClick = { onDeleteDiscussion(disc.id) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                ) { Text("Delete") }
                            }
                        }
                    }
                }
            }
        }
    }
    }

    if (showCreateDialog) {
        var selectedCatId by remember(hubState.discussionCategories) {
            mutableStateOf(hubState.discussionCategories.firstOrNull()?.id.orEmpty())
        }
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Discussion") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hubState.discussionCategories.isEmpty()) {
                        Text(
                            text = "Loading categories (ensure Discussions are enabled on this repo)...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            hubState.discussionCategories.forEach { cat ->
                                FilterChip(
                                    selected = selectedCatId == cat.id,
                                    onClick = { selectedCatId = cat.id },
                                    label = { Text(cat.name) },
                                )
                            }
                        }
                    }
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
                        label = { Text("Body") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateDiscussion(selectedCatId, title, body)
                        showCreateDialog = false
                    },
                    enabled = selectedCatId.isNotBlank() && title.isNotBlank() && body.isNotBlank() && !hubState.actionBusy,
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") } },
        )
    }

    replyTarget?.let { disc ->
        var replyBody by remember(disc.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { replyTarget = null },
            title = { Text("Reply to #${disc.number}") },
            text = {
                OutlinedTextField(
                    value = replyBody,
                    onValueChange = { replyBody = it },
                    label = { Text("Your reply") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onReplyDiscussion(disc.id, replyBody)
                        replyTarget = null
                    },
                    enabled = replyBody.isNotBlank() && !hubState.actionBusy,
                ) { Text("Post Reply") }
            },
            dismissButton = { TextButton(onClick = { replyTarget = null }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RepoTeamPane(
    uiState: CommitShipUiState,
    hubState: GitHubHubState,
    onRefresh: () -> Unit = {},
    onToggleStar: () -> Unit,
    onToggleWatch: () -> Unit = {},
    onFork: () -> Unit,
    onSyncFork: (String) -> Unit = {},
    onOpenInsightsAndSecurity: () -> Unit = {},
    onInviteCollaborator: (username: String, permission: String) -> Unit = { _, _ -> },
    onRemoveCollaborator: (username: String) -> Unit = {},
    onSetVisibility: (makePrivate: Boolean) -> Unit = {},
    onArchiveRepo: () -> Unit = {},
    onDeleteRepo: () -> Unit = {},
    onLoadStarLists: () -> Unit = {},
    onExportBranchArchive: (ref: String, tarball: Boolean) -> Unit = { _, _ -> },
    onCheckAttestations: (digest: String) -> Unit = {},
    onUpdateRepoInfo: (description: String, homepage: String, rawTopics: String) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val detail = hubState.repoDetail
    val repo = uiState.selectedRepo ?: return
    var showEditRepoDialog by remember { mutableStateOf(false) }
    var showInviteDialog by remember { mutableStateOf(false) }
    var pendingRemoveCollab by remember { mutableStateOf<String?>(null) }
    var showVisibilityConfirm by remember { mutableStateOf(false) }
    var showArchiveConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var deleteBioError by remember { mutableStateOf<String?>(null) }
    var attestDigestInput by remember { mutableStateOf("") }
    val paneContext = LocalContext.current
    PullToRefreshBox(
        isRefreshing = hubState.loading,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(repo.fullName, style = MaterialTheme.typography.titleMedium)
                    val desc = detail?.description ?: repo.description
                    if (!desc.isNullOrBlank()) {
                        Text(desc, style = MaterialTheme.typography.bodyMedium)
                    }
                    val homepageUrl = detail?.homepage?.trim()
                    if (!homepageUrl.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.clickable { onOpenUrl(homepageUrl) },
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = homepageUrl,
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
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
                        if (detail.topics.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                detail.topics.forEach { topic ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        shape = MaterialTheme.shapes.small,
                                    ) {
                                        Text(
                                            text = "#$topic",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(onClick = onToggleStar, enabled = !hubState.actionBusy) {
                            Icon(
                                if (hubState.isStarred) Icons.Default.Star else Icons.Default.StarBorder,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (hubState.isStarred) "Starred" else "Star")
                        }
                        OutlinedButton(onClick = onToggleWatch, enabled = !hubState.actionBusy) {
                            Icon(
                                if (hubState.isWatched) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (hubState.isWatched) "Watching" else "Watch")
                        }
                        OutlinedButton(onClick = onFork, enabled = !hubState.actionBusy) {
                            Text("Fork")
                        }
                        OutlinedButton(
                            onClick = { showEditRepoDialog = true },
                            enabled = !hubState.actionBusy,
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Edit Info")
                        }
                        OutlinedButton(
                            onClick = onOpenInsightsAndSecurity,
                            enabled = !hubState.actionBusy,
                        ) {
                            Text("Insights & Security")
                        }
                        if (detail?.permissions?.admin == true) {
                            OutlinedButton(
                                onClick = { showVisibilityConfirm = true },
                                enabled = !hubState.actionBusy,
                            ) {
                                Text(if (detail.isPrivate) "Make Public" else "Make Private")
                            }
                            if (!detail.archived) {
                                OutlinedButton(
                                    onClick = { showArchiveConfirm = true },
                                    enabled = !hubState.actionBusy,
                                ) {
                                    Text("Archive", color = MaterialTheme.colorScheme.error)
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    deleteBioError = null
                                    showDeleteConfirm = true
                                },
                                enabled = !hubState.actionBusy,
                            ) {
                                Text("Delete Repo", color = MaterialTheme.colorScheme.error)
                            }
                        }
                        val url = detail?.htmlUrl?.ifBlank { repo.htmlUrl } ?: repo.htmlUrl
                        if (url.isNotBlank()) {
                            OutlinedButton(onClick = { onOpenUrl(url) }) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open repository on GitHub", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        if (detail?.fork == true) {
            item(key = "sync_fork_banner_repo") {
                SyncForkBanner(
                    detail = detail,
                    selectedBranch = uiState.selectedBranch,
                    actionBusy = hubState.actionBusy,
                    onSyncFork = onSyncFork,
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Collaborators (${hubState.collaborators.size})", style = MaterialTheme.typography.titleSmall)
                FilledTonalButton(
                    onClick = { showInviteDialog = true },
                    enabled = !hubState.actionBusy,
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Invite")
                }
            }
        }
        hubState.collaboratorsMessage?.let { msg ->
            item {
                Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(hubState.collaborators, key = { it.login }) { c ->
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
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
                    if (!c.login.equals(repo.owner.login, ignoreCase = true)) {
                        IconButton(
                            onClick = { pendingRemoveCollab = c.login },
                            enabled = !hubState.actionBusy,
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Remove collaborator",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
        item(key = "repo_archives_attestations_star_lists") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Archives, Attestations & Star Lists", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onExportBranchArchive(uiState.selectedBranch, false) }) {
                            Text("Archive .zip")
                        }
                        OutlinedButton(onClick = { onExportBranchArchive(uiState.selectedBranch, true) }) {
                            Text("Archive .tar.gz")
                        }
                    }
                    hubState.exportedArchiveNote?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = attestDigestInput,
                            onValueChange = { attestDigestInput = it },
                            label = { Text("Release SHA-256 digest") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(onClick = {
                            if (attestDigestInput.isNotBlank()) onCheckAttestations(attestDigestInput.trim())
                        }) { Text("Verify") }
                    }
                    if (hubState.releaseAttestations.isNotEmpty()) {
                        Text(
                            text = "Attested (${hubState.releaseAttestations.size}): ${hubState.releaseAttestations.first().predicateType}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Star Lists (${hubState.starLists.size})", style = MaterialTheme.typography.labelLarge)
                        TextButton(onClick = onLoadStarLists) { Text("Load Lists") }
                    }
                    hubState.starLists.forEach { sl ->
                        Text(
                            text = "${sl.name} · ${sl.itemCount} repos${if (sl.isPrivate) " · Private" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
    }

    if (showInviteDialog) {
        var username by remember { mutableStateOf("") }
        var permission by remember { mutableStateOf("push") }
        AlertDialog(
            onDismissRequest = { showInviteDialog = false },
            title = { Text("Invite Collaborator") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("GitHub username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf("pull", "triage", "push", "maintain", "admin").forEach { perm ->
                            FilterChip(
                                selected = permission == perm,
                                onClick = { permission = perm },
                                label = { Text(perm) },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onInviteCollaborator(username, permission)
                        showInviteDialog = false
                    },
                    enabled = username.isNotBlank() && !hubState.actionBusy,
                ) { Text("Invite") }
            },
            dismissButton = {
                TextButton(onClick = { showInviteDialog = false }) { Text("Cancel") }
            },
        )
    }

    pendingRemoveCollab?.let { login ->
        AlertDialog(
            onDismissRequest = { pendingRemoveCollab = null },
            title = { Text("Remove @$login?") },
            text = { Text("This revokes @$login's collaborator access to ${repo.fullName}.") },
            confirmButton = {
                Button(
                    onClick = {
                        onRemoveCollaborator(login)
                        pendingRemoveCollab = null
                    },
                    enabled = !hubState.actionBusy,
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoveCollab = null }) { Text("Cancel") }
            },
        )
    }

    if (showVisibilityConfirm && detail != null) {
        val targetPrivate = !detail.isPrivate
        AlertDialog(
            onDismissRequest = { showVisibilityConfirm = false },
            title = { Text(if (targetPrivate) "Make Repository Private?" else "Make Repository Public?") },
            text = {
                Text(
                    if (targetPrivate) "This restricts ${repo.fullName} to collaborators only."
                    else "This makes ${repo.fullName} publicly visible to everyone on GitHub."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSetVisibility(targetPrivate)
                        showVisibilityConfirm = false
                    },
                    enabled = !hubState.actionBusy,
                ) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { showVisibilityConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (showArchiveConfirm) {
        AlertDialog(
            onDismissRequest = { showArchiveConfirm = false },
            title = { Text("Archive ${repo.fullName}?") },
            text = { Text("Archiving makes this repository read-only on GitHub.") },
            confirmButton = {
                Button(
                    onClick = {
                        onArchiveRepo()
                        showArchiveConfirm = false
                    },
                    enabled = !hubState.actionBusy,
                ) { Text("Archive") }
            },
            dismissButton = {
                TextButton(onClick = { showArchiveConfirm = false }) { Text("Cancel") }
            },
        )
    }
    if (showEditRepoDialog) {
        var description by remember(detail, repo) { mutableStateOf(detail?.description ?: repo.description.orEmpty()) }
        var homepage by remember(detail) { mutableStateOf(detail?.homepage.orEmpty()) }
        var topicsText by remember(detail) { mutableStateOf(detail?.topics?.joinToString(", ").orEmpty()) }
        AlertDialog(
            onDismissRequest = { showEditRepoDialog = false },
            title = { Text("Edit Repository Info") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = homepage,
                        onValueChange = { homepage = it },
                        label = { Text("Homepage URL (https://...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = topicsText,
                        onValueChange = { topicsText = it },
                        label = { Text("Topics (comma-separated)") },
                        placeholder = { Text("android, kotlin, foss") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateRepoInfo(description, homepage, topicsText)
                        showEditRepoDialog = false
                    },
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditRepoDialog = false }) { Text("Cancel") }
            },
        )
    }
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete ${repo.fullName}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("This permanently deletes the repository, issues, PRs, and releases. Biometric unlock is required when enrolled on this device.")
                    deleteBioError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val activity = paneContext as? FragmentActivity
                        if (activity != null && BiometricAuthHelper.canAuthenticate(paneContext)) {
                            BiometricAuthHelper.authenticate(
                                activity = activity,
                                title = "Confirm Repository Deletion",
                                subtitle = "Authenticate to permanently delete ${repo.fullName}",
                                onSuccess = {
                                    showDeleteConfirm = false
                                    onDeleteRepo()
                                },
                                onError = { err -> deleteBioError = err },
                            )
                        } else {
                            showDeleteConfirm = false
                            onDeleteRepo()
                        }
                    },
                ) { Text("Delete Permanently", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
internal fun CodeSearchPane(
    hubState: GitHubHubState,
    onSearch: (String) -> Unit,
    onSearchCommitsAndTopics: (String) -> Unit = {},
    onOpenFileInEditor: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    var query by remember(hubState.codeSearchQuery) { mutableStateOf(hubState.codeSearchQuery) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StitchSearchBar(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = "Search code in repository...",
                    onSearch = { if (query.isNotBlank() && !hubState.codeSearchLoading) onSearch(query) },
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(
                    onClick = { onSearch(query); onSearchCommitsAndTopics(query) },
                    enabled = query.isNotBlank() && !hubState.codeSearchLoading,
                    modifier = Modifier.height(44.dp),
                ) {
                    Text("Find", maxLines = 1, softWrap = false)
                }
            }
        }
        if (hubState.codeSearchLoading) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }
        hubState.codeSearchError?.let { err ->
            item {
                Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
        if (!hubState.codeSearchLoading && hubState.codeSearchQuery.isNotBlank() && hubState.codeSearchResults.isEmpty() && hubState.codeSearchError == null) {
            item {
                Text("No matching files found.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (hubState.codeSearchResults.isNotEmpty()) {
            item {
                Text(
                    "Showing ${hubState.codeSearchResults.size} of ${hubState.codeSearchTotal} match(es) — tap to open in Editor",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(hubState.codeSearchResults, key = { "${it.path}:${it.sha}" }) { item ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenFileInEditor(item.path) },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(item.path, style = MonoCodeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        if (item.htmlUrl.isNotBlank()) {
                            IconButton(onClick = { onOpenUrl(item.htmlUrl) }) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open on GitHub", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
