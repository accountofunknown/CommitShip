package io.commitship.app.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.commitship.app.ui.ExploreController
import io.commitship.app.ui.ExploreMode
import io.commitship.app.ui.ExploreRepoDetailState
import io.commitship.app.ui.ExploreState
import io.commitship.app.ui.ExploreUserDetailState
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
                OutlinedTextField(
                    value = exploreState.query,
                    onValueChange = explore::updateQuery,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    placeholder = {
                        Text(
                            text = if (exploreState.mode == ExploreMode.REPOSITORIES) {
                                "Search repos, owner/repo, or GitHub URL..."
                            } else {
                                "Search GitHub username or org..."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    trailingIcon = {
                        if (exploreState.query.isNotEmpty()) {
                            IconButton(onClick = { explore.submitSearch("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search", modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { explore.submitSearch() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                )
                FilledTonalButton(
                    onClick = { explore.submitSearch() },
                    enabled = !exploreState.loading,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text("Go")
                }
            }
        }

        if (exploreState.loading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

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
                        shape = RoundedCornerShape(10.dp),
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
                                    text = "Tap to view README, stats, or open in Workspace",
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
                                FilterChip(
                                    selected = exploreState.query.trim().equals(topicQuery, ignoreCase = true),
                                    onClick = { explore.applyQuickTopic(topicQuery) },
                                    label = { Text(label) },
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
                                FilterChip(
                                    selected = exploreState.sort == sortKey,
                                    onClick = { explore.setSort(sortKey) },
                                    label = { Text(sortLabel) },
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
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp),
                        )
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
                                    "${exploreState.repoTotalCount} match(es) — tap any repo to inspect or open"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        items(exploreState.repos, key = { it.id }) { repo ->
                            ExploreRepoCard(repo = repo, onClick = { explore.openRepoDetail(repo) })
                        }
                        if (exploreState.hasMoreRepos) {
                            item(key = "load_more_repos") {
                                OutlinedButton(
                                    onClick = explore::loadMoreRepositories,
                                    enabled = !exploreState.loading,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(if (exploreState.loading) "Loading..." else "Load more repositories")
                                }
                            }
                        }
                    } else if (!exploreState.loading && exploreState.error == null) {
                        item(key = "empty_explore_repos") {
                            Text(
                                text = "No repositories found. Try another keyword or tap a topic chip above.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                        Icon(
                                            Icons.Default.Person,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Spacer(Modifier.width(10.dp))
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
                                                Icons.Default.OpenInNew,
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
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(if (exploreState.loading) "Loading..." else "Load more users")
                                }
                            }
                        }
                    } else if (!exploreState.loading && exploreState.error == null) {
                        item(key = "empty_explore_users") {
                            Text(
                                text = "Search any GitHub username or organization above to browse their profile and public repositories.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            ExploreRepoCard(repo = repo, onClick = { explore.openRepoDetail(repo) })
                        }
                        if (exploreState.hasMoreStarred) {
                            item(key = "load_more_starred") {
                                OutlinedButton(
                                    onClick = { explore.loadStarredRepos(reset = false) },
                                    enabled = !exploreState.loading,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(if (exploreState.loading) "Loading..." else "Load more starred")
                                }
                            }
                        }
                    } else if (!exploreState.loading && exploreState.error == null) {
                        item(key = "empty_starred") {
                            Text(
                                text = "No starred repositories found yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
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

@Composable
private fun ExploreRepoCard(
    repo: RepoSearchItem,
    onClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = repo.fullName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val cardDesc = repo.description
            if (!cardDesc.isNullOrBlank()) {
                Text(
                    text = cardDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val cardLang = repo.language
            val meta = buildList {
                if (!cardLang.isNullOrBlank()) add(cardLang)
                add("★ ${formatCompactCount(repo.stargazersCount)}")
                add("Forks ${formatCompactCount(repo.forksCount)}")
                if (repo.archived) add("Archived")
            }.joinToString(" · ")
            Text(
                text = meta,
                style = MonoCodeStyle,
                color = MaterialTheme.colorScheme.primary,
            )
            if (repo.topics.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    repo.topics.take(5).forEach { topic ->
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Text(
                                text = "#$topic",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExploreRepoDetailSheet(
    detail: ExploreRepoDetailState,
    onDismiss: () -> Unit,
    onOpenInWorkspace: () -> Unit,
    onOpenOwner: () -> Unit,
    onToggleStar: () -> Unit,
    onToggleWatch: () -> Unit,
    onFork: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val repo = detail.repo
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = repo.fullName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    if (repo.htmlUrl.isNotBlank()) {
                        TextButton(onClick = { onOpenUrl(repo.htmlUrl) }) { Text("GitHub") }
                    }
                }
                val detailDesc = repo.description
                if (!detailDesc.isNullOrBlank()) {
                    Text(detailDesc, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(4.dp))
                }
                Text(
                    text = "★ ${formatCompactCount(repo.stargazersCount)} · Forks ${formatCompactCount(repo.forksCount)} · Issues ${repo.openIssuesCount} · ${repo.defaultBranch}",
                    style = MonoCodeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item {
                Button(
                    onClick = onOpenInWorkspace,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open in Workspace (Browse Files, PRs & CI)")
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(onClick = onToggleStar, enabled = !detail.actionBusy) {
                        Icon(
                            if (detail.isStarred) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (detail.isStarred) "Starred" else "Star")
                    }
                    OutlinedButton(onClick = onToggleWatch, enabled = !detail.actionBusy) {
                        Icon(
                            if (detail.isWatched) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (detail.isWatched) "Watching" else "Watch")
                    }
                    OutlinedButton(onClick = onFork, enabled = !detail.actionBusy) {
                        Icon(Icons.Default.AccountTree, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Fork")
                    }
                    OutlinedButton(onClick = onOpenOwner) {
                        Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("@${repo.owner.login}")
                    }
                }
            }

            item {
                Text("README", style = MaterialTheme.typography.titleSmall)
            }
            if (detail.loading) {
                item {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else {
                item {
                    val readmeText = detail.readme?.trim().orEmpty()
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (readmeText.isEmpty()) {
                                "No README found for this repository."
                            } else {
                                readmeText.take(6000)
                            },
                            style = MonoCodeStyle,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExploreUserSheet(
    detail: ExploreUserDetailState,
    onDismiss: () -> Unit,
    onSelectRepo: (RepoSearchItem) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = detail.profile?.name?.ifBlank { null } ?: "@${detail.login}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "@${detail.login} · ${detail.profile?.type ?: "User"}",
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val profileUrl = detail.profile?.htmlUrl.orEmpty()
                    if (profileUrl.isNotBlank()) {
                        TextButton(onClick = { onOpenUrl(profileUrl) }) { Text("GitHub") }
                    }
                }
                detail.profile?.let { p ->
                    val userBio = p.bio
                    if (!userBio.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(userBio, style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${p.publicRepos} repos · ${formatCompactCount(p.followers)} followers · ${p.following} following",
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    val metaLine = listOfNotNull(
                        p.company?.ifBlank { null },
                        p.location?.ifBlank { null },
                    ).joinToString(" · ")
                    if (metaLine.isNotBlank()) {
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (detail.loading) {
                item {
                    Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else if (detail.error != null) {
                item {
                    Text(detail.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            } else {
                item {
                    Text("Public Repositories (${detail.repos.size})", style = MaterialTheme.typography.titleSmall)
                }
                items(detail.repos, key = { it.id }) { repo ->
                    ExploreRepoCard(repo = repo, onClick = { onSelectRepo(repo) })
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

private fun formatCompactCount(count: Int): String = when {
    count >= 1_000_000 -> "%.1fM".format(count / 1_000_000.0)
    count >= 1_000 -> "%.1fk".format(count / 1_000.0)
    else -> count.toString()
}
