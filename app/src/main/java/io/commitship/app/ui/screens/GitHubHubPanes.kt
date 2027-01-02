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
