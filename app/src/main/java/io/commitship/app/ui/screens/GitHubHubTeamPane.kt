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
