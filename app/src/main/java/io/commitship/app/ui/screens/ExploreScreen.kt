package io.commitship.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.commitship.app.ui.ExploreController
import io.commitship.app.ui.ExploreMode
import io.commitship.app.ui.ExploreRepoDetailState
import io.commitship.app.ui.ExploreState
import io.commitship.app.ui.ExploreUserDetailState
import io.commitship.app.ui.components.ComposeMarkdownView
import io.commitship.app.ui.components.StitchSearchBar
import io.commitship.app.ui.theme.MonoCodeStyle
import io.commitship.core.github.GitHubExtendedApi
import io.commitship.core.github.GitHubRepo
import io.commitship.core.github.RepoSearchItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    exploreState: ExploreState,
    explore: ExploreController,
    onOpenInWorkspace: (GitHubRepo) -> Unit,
    onOpenInEditor: (GitHubRepo) -> Unit = onOpenInWorkspace,
    onOpenInHub: (GitHubRepo) -> Unit = onOpenInWorkspace,
    onOpenUrl: (String) -> Unit,
) {
    LaunchedEffect(Unit) {
        explore.ensureInitialLoaded()
    }

    val directTarget = remember(exploreState.query) {
        GitHubExtendedApi.parseOwnerRepoQuery(exploreState.query)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Stitch Explore Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Explore GitHub",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Browse public repos, users, READMEs & stars",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Surface(
                onClick = { explore.refreshCurrentMode() },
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

        // Mode switcher pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ExploreMode.entries.forEach { mode ->
                val selected = exploreState.mode == mode
                Surface(
                    onClick = { explore.setMode(mode) },
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    shape = CircleShape,
                    border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
        }

        if (exploreState.mode != ExploreMode.STARRED) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StitchSearchBar(
                    query = exploreState.query,
                    onQueryChange = explore::updateQuery,
                    placeholder = if (exploreState.mode == ExploreMode.REPOSITORIES) {
                        "Search repos, owner/repo, or URL..."
                    } else {
                        "Search GitHub username or org..."
                    },
                    onClear = { explore.submitSearch("") },
                    onSearch = { explore.submitSearch() },
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(
                    onClick = { explore.submitSearch() },
                    enabled = !exploreState.loading,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    modifier = Modifier.height(44.dp),
                ) {
                    Text("Go", maxLines = 1, softWrap = false)
                }
            }
        }

        if (exploreState.loading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        PullToRefreshBox(
            isRefreshing = exploreState.loading,
            onRefresh = { explore.refreshCurrentMode() },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (directTarget != null && exploreState.mode == ExploreMode.REPOSITORIES) {
                    item(key = "direct_open_banner") {
                        Surface(
                            onClick = { explore.openDirectOwnerRepo(directTarget.first, directTarget.second) },
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Open ${directTarget.first}/${directTarget.second} directly",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Text(
                                        text = "Tap to view README, stats, or browse files",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                                Icon(
                                    Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                }

                if (exploreState.recentRepos.isNotEmpty() && exploreState.mode == ExploreMode.REPOSITORIES) {
                    item(key = "recent_explored") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    Icons.Default.History,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "Recently Viewed",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                exploreState.recentRepos.forEach { recent ->
                                    Surface(
                                        onClick = { explore.openRepoDetail(recent) },
                                        color = MaterialTheme.colorScheme.surface,
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    ) {
                                        Text(
                                            text = recent.fullName,
                                            style = MonoCodeStyle,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (exploreState.mode == ExploreMode.REPOSITORIES) {
                    item(key = "quick_topics_and_sort") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf(
                                    "Popular" to "stars:>5000",
                                    "Kotlin" to "language:kotlin stars:>500",
                                    "Android" to "topic:android stars:>500",
                                    "Python" to "language:python stars:>2000",
                                    "Rust" to "language:rust stars:>1000",
                                    "TypeScript" to "language:typescript stars:>2000",
                                    "FOSS" to "topic:foss stars:>200",
                                ).forEach { (label, topicQuery) ->
                                    val isSelected = if (label == "Popular") {
                                        exploreState.query.isBlank() || exploreState.query.trim().equals(topicQuery, ignoreCase = true)
                                    } else {
                                        exploreState.query.trim().equals(topicQuery, ignoreCase = true)
                                    }
                                    StitchExploreChip(
                                        label = label,
                                        selected = isSelected,
                                        onClick = { explore.applyQuickTopic(topicQuery) },
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf(
                                    "stars" to "Most Stars",
                                    "updated" to "Recently Updated",
                                    "forks" to "Most Forks",
                                    "" to "Best Match",
                                ).forEach { (sortKey, sortLabel) ->
                                    StitchExploreChip(
                                        label = sortLabel,
                                        selected = exploreState.sort == sortKey,
                                        onClick = { explore.setSort(sortKey) },
                                    )
                                }
                            }
                        }
                    }
                }

                exploreState.error?.let { err ->
                    item(key = "explore_error") {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { explore.refreshCurrentMode() }) {
                                    Text("Retry")
                                }
                            }
                        }
                    }
                }

                when (exploreState.mode) {
                    ExploreMode.REPOSITORIES -> {
                        if (exploreState.repos.isNotEmpty()) {
                            item(key = "repo_count") {
                                Text(
                                    text = if (exploreState.query.isBlank()) {
                                        "Popular on GitHub (${exploreState.repos.size} loaded)"
                                    } else {
                                        "${exploreState.repoTotalCount} match(es) — tap any repo to inspect or browse"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            items(exploreState.repos, key = { it.id }) { repo ->
                                ExploreRepoCard(
                                    repo = repo,
                                    onClick = { explore.openRepoDetail(repo) },
                                    onTopicClick = { topic -> explore.applyQuickTopic("topic:$topic") },
                                )
                            }
                            if (exploreState.hasMoreRepos) {
                                item(key = "load_more_repos") {
                                    OutlinedButton(
                                        onClick = explore::loadMoreRepositories,
                                        enabled = !exploreState.loading,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(if (exploreState.loading) "Loading..." else "Load more repositories")
                                    }
                                }
                            }
                        } else if (!exploreState.loading && exploreState.error == null) {
                            item(key = "empty_explore_repos") {
                                ExploreEmptyStateCard(
                                    message = "No repositories found. Try another keyword or tap a topic chip above.",
                                )
                            }
                        }
                    }

                    ExploreMode.USERS -> {
                        if (exploreState.users.isNotEmpty()) {
                            item(key = "user_count") {
                                Text(
                                    text = "${exploreState.userTotalCount} user(s) & org(s) — tap to browse public repos",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            items(exploreState.users, key = { it.login }) { user ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { explore.openUserDetail(user.login) },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                shape = CircleShape,
                                                modifier = Modifier.size(34.dp),
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        Icons.Default.Person,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Column {
                                                Text(
                                                    text = "@${user.login}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                                Text(
                                                    text = user.type,
                                                    style = MonoCodeStyle,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        if (user.htmlUrl.isNotBlank()) {
                                            IconButton(onClick = { onOpenUrl(user.htmlUrl) }) {
                                                Icon(
                                                    Icons.AutoMirrored.Filled.OpenInNew,
                                                    contentDescription = "Open @${user.login} on GitHub",
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (exploreState.hasMoreUsers) {
                                item(key = "load_more_users") {
                                    OutlinedButton(
                                        onClick = explore::loadMoreUsers,
                                        enabled = !exploreState.loading,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(if (exploreState.loading) "Loading..." else "Load more users")
                                    }
                                }
                            }
                        } else if (!exploreState.loading && exploreState.error == null) {
                            item(key = "empty_explore_users") {
                                ExploreEmptyStateCard(
                                    message = "Search any GitHub username or organization above to browse their profile and public repositories.",
                                )
                            }
                        }
                    }

                    ExploreMode.STARRED -> {
                        if (exploreState.starredRepos.isNotEmpty()) {
                            item(key = "starred_count") {
                                Text(
                                    text = "Your starred repositories (${exploreState.starredRepos.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            items(exploreState.starredRepos, key = { it.id }) { repo ->
                                ExploreRepoCard(
                                    repo = repo,
                                    isStarredCard = true,
                                    onClick = { explore.openRepoDetail(repo) },
                                    onTopicClick = { topic -> explore.applyQuickTopic("topic:$topic") },
                                )
                            }
                            if (exploreState.hasMoreStarred) {
                                item(key = "load_more_starred") {
                                    OutlinedButton(
                                        onClick = { explore.loadStarredRepos(reset = false) },
                                        enabled = !exploreState.loading,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(if (exploreState.loading) "Loading..." else "Load more starred")
                                    }
                                }
                            }
                        } else if (!exploreState.loading && exploreState.error == null) {
                            item(key = "empty_starred") {
                                ExploreEmptyStateCard(
                                    message = "No starred repositories found yet. Star any repository in Explore to bookmark it here.",
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    exploreState.selectedRepoDetail?.let { detail ->
        ExploreRepoDetailSheet(
            detail = detail,
            onDismiss = explore::closeRepoDetail,
            onOpenInEditor = {
                val repo = detail.repo.toGitHubRepo()
                explore.closeRepoDetail()
                onOpenInEditor(repo)
            },
            onOpenInHub = {
                val repo = detail.repo.toGitHubRepo()
                explore.closeRepoDetail()
                onOpenInHub(repo)
            },
            onOpenInWorkspace = {
                val repo = detail.repo.toGitHubRepo()
                explore.closeRepoDetail()
                onOpenInWorkspace(repo)
            },
            onOpenOwner = {
                val ownerLogin = detail.repo.owner.login
                explore.closeRepoDetail()
                explore.openUserDetail(ownerLogin)
            },
            onToggleStar = explore::toggleDetailStar,
            onToggleWatch = explore::toggleDetailWatch,
            onFork = explore::forkDetailRepo,
            onSelectTopic = { topic ->
                explore.closeRepoDetail()
                explore.applyQuickTopic("topic:$topic")
            },
            onOpenUrl = onOpenUrl,
        )
    }

    exploreState.selectedUserDetail?.let { userDetail ->
        ExploreUserSheet(
            detail = userDetail,
            onDismiss = explore::closeUserDetail,
            onSelectRepo = { repo ->
                explore.closeUserDetail()
                explore.openRepoDetail(repo)
            },
            onOpenUrl = onOpenUrl,
        )
    }
}

internal fun formatCompactCount(count: Int): String = when {
    count >= 1_000_000 -> "%.1fM".format(count / 1_000_000.0)
    count >= 1_000 -> "%.1fk".format(count / 1_000.0)
    else -> count.toString()
}

internal fun languageDotColor(language: String): Color = when (language.lowercase()) {
    "kotlin" -> Color(0xFFA97BFF)
    "java" -> Color(0xFFB07219)
    "python" -> Color(0xFF3572A5)
    "rust" -> Color(0xFFDEA584)
    "typescript" -> Color(0xFF3178C6)
    "javascript" -> Color(0xFFF1E05A)
    "go" -> Color(0xFF00ADD8)
    "c++" -> Color(0xFFF34B7D)
    "c" -> Color(0xFF555555)
    "swift" -> Color(0xFFF05138)
    "dart" -> Color(0xFF00B4AB)
    "html" -> Color(0xFFE34C26)
    "css" -> Color(0xFF563D7C)
    "shell" -> Color(0xFF89E051)
    else -> Color(0xFF6E7781)
}
