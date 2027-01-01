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
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Visibility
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
import io.commitship.app.ui.CommitShipUiState
import io.commitship.app.ui.components.StitchSearchBar
import io.commitship.app.ui.GitHubHubState
import io.commitship.app.ui.theme.LocalDiffColors
import io.commitship.app.ui.theme.MonoCodeStyle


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
    onLoadMore: () -> Unit,
) {
    val diffColors = LocalDiffColors.current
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
                    Text(
                        text = "@${issue.user?.login ?: "unknown"} · ${issue.comments} comment(s)" +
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
    onOpenUrl: (String) -> Unit,
) {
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
    onUpdateRepoInfo: (description: String, homepage: String, rawTopics: String) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val detail = hubState.repoDetail
    val repo = uiState.selectedRepo ?: return
    var showEditRepoDialog by remember { mutableStateOf(false) }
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
                                Icons.Default.OpenInNew,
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
                        val url = detail?.htmlUrl?.ifBlank { repo.htmlUrl } ?: repo.htmlUrl
                        if (url.isNotBlank()) {
                            OutlinedButton(onClick = { onOpenUrl(url) }) {
                                Icon(Icons.Default.OpenInNew, contentDescription = "Open repository on GitHub", modifier = Modifier.size(16.dp))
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
}

@Composable
internal fun CodeSearchPane(
    hubState: GitHubHubState,
    onSearch: (String) -> Unit,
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
                    onClick = { onSearch(query) },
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
                                Icon(Icons.Default.OpenInNew, contentDescription = "Open on GitHub", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
