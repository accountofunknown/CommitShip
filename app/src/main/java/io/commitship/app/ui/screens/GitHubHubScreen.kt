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
import io.commitship.app.ui.addCommentReaction
import io.commitship.app.ui.addIssueReaction
import io.commitship.app.ui.assignMilestone
import io.commitship.app.ui.createMilestone
import io.commitship.app.ui.createRepoLabel
import io.commitship.app.ui.deleteComment
import io.commitship.app.ui.deleteMilestone
import io.commitship.app.ui.deleteRepoLabel
import io.commitship.app.ui.editComment
import io.commitship.app.ui.generateReleaseNotes
import io.commitship.app.ui.refreshMilestones
import io.commitship.app.ui.refreshRepoLabels
import io.commitship.app.ui.syncForkWithUpstream
import io.commitship.app.ui.toggleMilestoneState
import io.commitship.app.ui.closeGistDetail
import io.commitship.app.ui.createGist
import io.commitship.app.ui.deleteActionsVariable
import io.commitship.app.ui.deleteGist
import io.commitship.app.ui.openGistDetail
import io.commitship.app.ui.refreshDeploymentsAndVariables
import io.commitship.app.ui.refreshGists
import io.commitship.app.ui.refreshRepoInsightsAndSecurity
import io.commitship.app.ui.requestPrReviewers
import io.commitship.app.ui.saveActionsVariable
import io.commitship.app.ui.closeBranchProtection
import io.commitship.app.ui.inspectBranchProtection
import io.commitship.app.ui.inviteRepoCollaborator
import io.commitship.app.ui.lookupFollowStatus
import io.commitship.app.ui.refreshSocialGraph
import io.commitship.app.ui.removeRepoCollaborator
import io.commitship.app.ui.toggleFollowUser
import io.commitship.app.ui.archiveCurrentRepo
import io.commitship.app.ui.createBranchFromIssue
import io.commitship.app.ui.deleteWorkflowRunById
import io.commitship.app.ui.loadRepoSbom
import io.commitship.app.ui.refreshKeysAndCodespaces
import io.commitship.app.ui.setRepoVisibility
import io.commitship.app.ui.toggleCodespace
import io.commitship.app.ui.toggleIssueLock
import io.commitship.app.ui.togglePrAutoMerge
import io.commitship.app.ui.togglePrDraft
import io.commitship.app.ui.toggleWorkflowEnabled
import io.commitship.app.ui.updateMyProfile
import io.commitship.app.ui.updateRepoLabel
import io.commitship.app.ui.createRepoDiscussion
import io.commitship.app.ui.dismissCodeScanningAlertById
import io.commitship.app.ui.dismissDependabotAlertById
import io.commitship.app.ui.editExistingGist
import io.commitship.app.ui.forkExistingGist
import io.commitship.app.ui.loadDiscussionMeta
import io.commitship.app.ui.loadFileHistoryAndBlame
import io.commitship.app.ui.pinOrUnpinIssue
import io.commitship.app.ui.postPrInlineComment
import io.commitship.app.ui.refreshBlockedUsers
import io.commitship.app.ui.refreshProjectsV2
import io.commitship.app.ui.replyToDiscussion
import io.commitship.app.ui.toggleBlockUser
import io.commitship.app.ui.closeRepoDiscussion
import io.commitship.app.ui.deleteActionsCacheById
import io.commitship.app.ui.loadPrReviewThreads
import io.commitship.app.ui.lockRepoDiscussion
import io.commitship.app.ui.refreshActionsInfraAndPending
import io.commitship.app.ui.refreshSecurityExtras
import io.commitship.app.ui.reviewPendingDeploymentAction
import io.commitship.app.ui.togglePrReviewThreadResolved
import io.commitship.app.ui.updateMyUserStatus
import io.commitship.app.ui.upvoteRepoDiscussion
import androidx.compose.ui.platform.LocalContext
import io.commitship.app.os.CommitShipNotificationChannels
import io.commitship.app.os.OfflineDraftStore
import io.commitship.app.widget.CommitShipAppWidgetProvider
import io.commitship.app.ui.addProjectV2DraftAction
import io.commitship.app.ui.createAutolinkAction
import io.commitship.app.ui.createDraftAdvisoryAction
import io.commitship.app.ui.exportCodespaceBranchAction
import io.commitship.app.ui.loadAccountSocialExtras
import io.commitship.app.ui.loadActionsPlatformExtras
import io.commitship.app.ui.loadCommitCommentsAction
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import io.commitship.app.ui.deleteActionsSecretAction
import io.commitship.app.ui.loadRepoWiki
import io.commitship.app.ui.putActionsSecretAction
import io.commitship.app.ui.refreshActionsSecrets
import io.commitship.app.ui.saveRepoWikiPage
import io.commitship.app.ui.uploadReleaseAssetAction
import io.commitship.app.ui.cherryPickOrRevertCommitAction
import io.commitship.app.ui.commitPrSuggestionAction
import io.commitship.app.ui.checkReleaseAttestationsAction
import io.commitship.app.ui.createDependabotBumpPrAction
import io.commitship.app.ui.deleteCurrentRepoAction
import io.commitship.app.ui.deleteEnvironmentSecretAction
import io.commitship.app.ui.deleteOrgSecretAction
import io.commitship.app.ui.enqueuePrMergeQueueAction
import io.commitship.app.ui.exportBranchArchiveAction
import io.commitship.app.ui.exportCommitPatchOrDiffAction
import io.commitship.app.ui.exportPrPatchOrDiffAction
import io.commitship.app.ui.loadEnvironmentSecretsAction
import io.commitship.app.ui.loadGistRevisionsAction
import io.commitship.app.ui.loadOrgSecretsAction
import io.commitship.app.ui.loadPrMergeQueueAction
import io.commitship.app.ui.loadStarListsAction
import io.commitship.app.ui.upsertEnvironmentSecretAction
import io.commitship.app.ui.upsertOrgSecretAction
import io.commitship.app.ui.rememberFoldablePosture
import io.commitship.app.ui.loadSecurityAdminExtras
import io.commitship.app.ui.postCommitCommentAction
import io.commitship.app.ui.queuePendingReviewComment
import io.commitship.app.ui.redeliverWebhookAction
import io.commitship.app.ui.renameRepoAction
import io.commitship.app.ui.revertPrAction
import io.commitship.app.ui.submitBatchedReviewAction
import io.commitship.app.ui.tagCommitAction
import io.commitship.app.ui.transferRepoAction
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.LaunchedEffect

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GitHubHubScreen(
    uiState: CommitShipUiState,
    isTwoPane: Boolean = false,
    tokenProvider: () -> String? = { null },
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

    val context = LocalContext.current
    val foldablePosture by rememberFoldablePosture()
    val effectiveTwoPane = isTwoPane || foldablePosture.isBookPosture
    val offlineDraftStore = remember(context) { OfflineDraftStore(context) }
    var offlineDrafts by remember { mutableStateOf(offlineDraftStore.listDrafts()) }
    var poll15mEnabled by remember { mutableStateOf(CommitShipNotificationChannels.isBackgroundPollEnabled(context)) }
    var showCreateBranchDialog by remember { mutableStateOf(false) }
    var showMergeBranchDialog by remember { mutableStateOf(false) }
    var showCompareDialog by remember { mutableStateOf(false) }
    var pendingDeleteBranch by remember { mutableStateOf<String?>(null) }
    var showCreatePrDialog by remember { mutableStateOf(false) }
    var showCreateIssueDialog by remember { mutableStateOf(false) }
    var showMilestonesSheet by remember { mutableStateOf(false) }
    var showLabelsSheet by remember { mutableStateOf(false) }
    var showDeploymentsSheet by remember { mutableStateOf(false) }
    var showInsightsSheet by remember { mutableStateOf(false) }
    var showGistsSheet by remember { mutableStateOf(false) }
    var showSocialSheet by remember { mutableStateOf(false) }
    var showProjectsSheet by remember { mutableStateOf(false) }
    var showWikiSheet by remember { mutableStateOf(false) }
    val releaseAssetLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val relId = uiState.releases.firstOrNull()?.id ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            val bytes = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            if (bytes != null) {
                val fname = uri.lastPathSegment?.substringAfterLast('/') ?: "asset.bin"
                val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
                hub.uploadReleaseAssetAction(tokenProvider, relId, fname, mime, bytes)
            }
        }
    }
    var showFileHistorySheet by remember { mutableStateOf(false) }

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
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    onClick = {
                        uiState.currentUser?.login?.let { hub.refreshSocialGraph(it) }
                        hub.refreshKeysAndCodespaces()
                        hub.refreshBlockedUsers()
                        showSocialSheet = true
                    },
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        text = "Social",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 9.dp),
                    )
                }
                Surface(
                    onClick = {
                        hub.refreshGists()
                        showGistsSheet = true
                    },
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        text = "Gists",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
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

        Row(
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(modifier = Modifier.weight(if (effectiveTwoPane) 0.58f else 1f)) {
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
                onDeleteRun = { hub.deleteWorkflowRunById(it) },
                onOpenDeploymentsAndVars = {
                    hub.refreshDeploymentsAndVariables()
                    val waitingId = uiState.workflowRuns.firstOrNull { it.status == "waiting" }?.id
                    hub.refreshActionsInfraAndPending(waitingId); hub.loadActionsPlatformExtras(); hub.refreshActionsSecrets()
                    showDeploymentsSheet = true
                },
                onOpenUrl = onOpenUrl,
            )
            HubSection.RELEASES_TAGS -> ReleasesTagsPane(
                uiState = uiState,
                actionBusy = hubState.actionBusy,
                releaseNotesLoading = hubState.releaseNotesLoading,
                onRefresh = onRefreshCiAndReleases,
                onUpdateRelease = hub::updateRelease,
                onDeleteRelease = hub::deleteRelease,
                onDeleteTag = hub::deleteTag,
                onCreateTagRelease = onCreateTagRelease,
                onGenerateReleaseNotes = { tag, onResult -> hub.generateReleaseNotes(tag, onResult) },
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
                onSyncFork = { hub.syncForkWithUpstream(it) },
                onInspectBranchProtection = { hub.inspectBranchProtection(it) },
                onOpenFileHistory = { showFileHistorySheet = true },
            )
            HubSection.PULL_REQUESTS -> PullRequestsPane(
                hubState = hubState,
                onRefresh = hub::refreshPullRequests,
                onFilterChange = hub::setPrFilter,
                onCreatePr = { showCreatePrDialog = true },
                onSelectPr = {
                    hub.refreshMilestones()
                    hub.openPullRequestDetail(it)
                    hub.loadPrReviewThreads(it.number)
                },
                onLoadMore = hub::loadMorePullRequests,
            )
            HubSection.ISSUES -> IssuesPane(
                hubState = hubState,
                onRefresh = hub::refreshIssues,
                onFilterChange = hub::setIssueFilter,
                onCreateIssue = { showCreateIssueDialog = true },
                onSelectIssue = {
                    hub.refreshMilestones()
                    hub.openIssueDetail(it)
                },
                onOpenMilestones = {
                    hub.refreshMilestones()
                    showMilestonesSheet = true
                },
                onOpenLabels = {
                    hub.refreshRepoLabels()
                    showLabelsSheet = true
                },
                onOpenProjects = {
                    hub.refreshProjectsV2()
                    showProjectsSheet = true
                },
                onLoadMore = hub::loadMoreIssues,
            )
            HubSection.DISCUSSIONS -> DiscussionsPane(
                hubState = hubState,
                onRefresh = hub::refreshDiscussions,
                onLoadCategories = { hub.loadDiscussionMeta() },
                onCreateDiscussion = { catId, title, body -> hub.createRepoDiscussion(catId, title, body) },
                onReplyDiscussion = { discId, body -> hub.replyToDiscussion(discId, body) },
                onUpvoteDiscussion = { hub.upvoteRepoDiscussion(it) },
                onLockDiscussion = { id, lock -> hub.lockRepoDiscussion(id, lock) },
                onCloseDiscussion = { hub.closeRepoDiscussion(it) },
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
                onSyncFork = { hub.syncForkWithUpstream(it) },
                onOpenInsightsAndSecurity = {
                    hub.refreshRepoInsightsAndSecurity()
                    hub.refreshSecurityExtras(); hub.loadSecurityAdminExtras()
                    showInsightsSheet = true
                },
                onInviteCollaborator = { user, perm -> hub.inviteRepoCollaborator(user, perm) },
                onRemoveCollaborator = { user -> hub.removeRepoCollaborator(user) },
                onSetVisibility = { makePriv -> hub.setRepoVisibility(makePriv) },
                onArchiveRepo = { hub.archiveCurrentRepo() },
                onDeleteRepo = { hub.deleteCurrentRepoAction() },
                onLoadStarLists = { hub.loadStarListsAction() },
                onExportBranchArchive = { ref, tarball -> hub.exportBranchArchiveAction(context, ref, tarball) },
                onCheckAttestations = { digest -> hub.checkReleaseAttestationsAction(digest) },
                onUpdateRepoInfo = { desc, home, topics -> hub.updateRepoMetadata(desc, home, topics) },
                onOpenUrl = onOpenUrl,
            )
        }
            }
            if (effectiveTwoPane) {
                Card(
                    modifier = Modifier.weight(0.42f).fillMaxSize(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            "Split Detail · ${foldablePosture.label}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            "${repo.fullName} · ${uiState.selectedBranch}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        val latestRun = uiState.workflowRuns.firstOrNull()
                        Text(
                            "CI: ${latestRun?.conclusion ?: latestRun?.status ?: "Idle"} · PRs: ${hubState.pullRequests.size} · Issues: ${hubState.issues.size}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        hubState.pullRequests.firstOrNull()?.let { topPr ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Active PR #${topPr.number}", style = MaterialTheme.typography.labelMedium)
                                    Text(topPr.title, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                    TextButton(onClick = { hub.openPullRequestDetail(topPr) }) {
                                        Text("Open Full PR Review")
                                    }
                                }
                            }
                        }
                        hubState.issues.firstOrNull()?.let { topIssue ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Latest Issue #${topIssue.number}", style = MaterialTheme.typography.labelMedium)
                                    Text(topIssue.title, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                    TextButton(onClick = { hub.openIssueDetail(topIssue) }) {
                                        Text("Open Issue")
                                    }
                                }
                            }
                        }
                    }
                }
            }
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
        LaunchedEffect(detail.sha) { hub.loadCommitCommentsAction(detail.sha) }
        CommitDetailSheet(
            detail = detail,
            commitComments = hubState.commitComments,
            onPostCommitComment = { body -> hub.postCommitCommentAction(detail.sha, body) },
            defaultBranch = uiState.selectedBranch,
            onCreateTag = { tag -> hub.tagCommitAction(detail.sha, tag) },
            onCherryPick = { br -> hub.cherryPickOrRevertCommitAction(br, detail.sha, isRevert = false) },
            onRevertCommit = { br -> hub.cherryPickOrRevertCommitAction(br, detail.sha, isRevert = true) },
            onExportPatch = { hub.exportCommitPatchOrDiffAction(detail.sha, false) },
            onExportDiff = { hub.exportCommitPatchOrDiffAction(detail.sha, true) },
            exportedPatchPreview = hubState.exportedPatchPreview,
            onDismiss = hub::closeCommitDetail,
            onOpenUrl = onOpenUrl,
        )
    }

    hubState.selectedPrDetail?.let { prDetail ->
        PullRequestDetailSheet(
            detail = prDetail,
            repoLabels = hubState.repoLabels,
            milestones = hubState.milestones,
            reviewThreads = hubState.prReviewThreads,
            codeowners = hubState.prCodeowners,
            timelineEvents = hubState.prTimelineEvents,
            pendingReviewDrafts = hubState.pendingReviewDrafts,
            onQueuePendingReview = { path, line, body -> hub.queuePendingReviewComment(path, line, body) },
            onSubmitBatchedReview = { ev, body -> hub.submitBatchedReviewAction(prDetail.pr.number, ev, body) },
            onRevertPr = { hub.revertPrAction(prDetail.pr.nodeId, prDetail.pr.number) },
            mergeQueueInfo = hubState.prMergeQueue,
            onLoadMergeQueue = { hub.loadPrMergeQueueAction(prDetail.pr.number) },
            onEnqueueMergeQueue = { hub.enqueuePrMergeQueueAction(prDetail.pr.number) },
            onExportPatch = { hub.exportPrPatchOrDiffAction(prDetail.pr.number, false) },
            onExportDiff = { hub.exportPrPatchOrDiffAction(prDetail.pr.number, true) },
            onCommitSuggestion = { path, sLine, eLine, rep ->
                hub.commitPrSuggestionAction(
                    prNumber = prDetail.pr.number,
                    branch = prDetail.pr.head.ref,
                    path = path,
                    startLine = sLine,
                    endLine = eLine,
                    replacement = rep,
                )
            },
            currentUserLogin = uiState.currentUser?.login,
            onDismiss = hub::closePullRequestDetail,
            onComment = { hub.commentOnPullRequest(prDetail.pr.number, it) },
            onEditComment = { id, body -> hub.editComment(id, body, isPr = true) },
            onDeleteComment = { id -> hub.deleteComment(id, isPr = true) },
            onReactIssue = { content -> hub.addIssueReaction(prDetail.pr.number, content, isPr = true) },
            onReactComment = { id, content -> hub.addCommentReaction(id, content, isPr = true) },
            onAssignMilestone = { ms -> hub.assignMilestone(prDetail.pr.number, ms, isPr = true) },
            onRequestReviewers = { raw -> hub.requestPrReviewers(prDetail.pr.number, raw) },
            onToggleDraft = { toDraft -> hub.togglePrDraft(prDetail.pr.number, prDetail.pr.nodeId, toDraft) },
            onToggleAutoMerge = { en, method -> hub.togglePrAutoMerge(prDetail.pr.nodeId, en, method) },
            onPostInlineComment = { path, line, body -> hub.postPrInlineComment(prDetail.pr.number, prDetail.pr.head.sha, path, line, body) },
            onToggleThreadResolved = { id, resolved -> hub.togglePrReviewThreadResolved(id, resolved) },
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
            milestones = hubState.milestones,
            currentUserLogin = uiState.currentUser?.login,
            onDismiss = hub::closeIssueDetail,
            onComment = { hub.commentOnIssue(issueDetail.issue.number, it) },
            onEditComment = { id, body -> hub.editComment(id, body, isPr = false) },
            onDeleteComment = { id -> hub.deleteComment(id, isPr = false) },
            onReactIssue = { content -> hub.addIssueReaction(issueDetail.issue.number, content, isPr = false) },
            onReactComment = { id, content -> hub.addCommentReaction(id, content, isPr = false) },
            onAssignMilestone = { ms -> hub.assignMilestone(issueDetail.issue.number, ms, isPr = false) },
            onEditIssue = { title, body -> hub.editIssue(issueDetail.issue.number, title, body) },
            onToggleSelfAssign = { login, assigned -> hub.toggleIssueSelfAssign(issueDetail.issue.number, login, assigned) },
            onToggleLock = { locked -> hub.toggleIssueLock(issueDetail.issue.number, locked) },
            onCreateBranchFromIssue = { hub.createBranchFromIssue(issueDetail.issue.number, issueDetail.issue.title) },
            onPinIssue = { pin -> hub.pinOrUnpinIssue(issueDetail.issue.nodeId, pin) },
            onChangeState = { newState -> hub.updateIssueState(issueDetail.issue.number, newState) },
            onAddLabel = { label -> hub.addLabel(issueDetail.issue.number, label, isPr = false) },
            onRemoveLabel = { label -> hub.removeLabel(issueDetail.issue.number, label, isPr = false) },
            onOpenUrl = onOpenUrl,
        )
    }

    if (showMilestonesSheet) {
        MilestonesManagerSheet(
            milestones = hubState.milestones,
            loading = hubState.milestonesLoading,
            actionBusy = hubState.actionBusy,
            onDismiss = { showMilestonesSheet = false },
            onRefresh = { hub.refreshMilestones() },
            onCreateMilestone = { title, desc, due -> hub.createMilestone(title, desc, due) },
            onToggleState = { num, st -> hub.toggleMilestoneState(num, st) },
            onDeleteMilestone = { num -> hub.deleteMilestone(num) },
        )
    }

    if (showLabelsSheet) {
        LabelsManagerSheet(
            labels = hubState.repoLabels,
            actionBusy = hubState.actionBusy,
            onDismiss = { showLabelsSheet = false },
            onRefresh = { hub.refreshRepoLabels() },
            onCreateLabel = { name, color, desc -> hub.createRepoLabel(name, color, desc) },
            onUpdateLabel = { cur, newName, color, desc -> hub.updateRepoLabel(cur, newName, color, desc) },
            onDeleteLabel = { name -> hub.deleteRepoLabel(name) },
        )
    }

    if (showDeploymentsSheet) {
        DeploymentsAndVarsSheet(
            workflows = hubState.workflows,
            variables = hubState.actionsVariables,
            environments = hubState.environments,
            deployments = hubState.deployments,
            caches = hubState.actionsCaches,
            runners = hubState.actionsRunners,
            checkRunAnnotations = hubState.checkRunAnnotations,
            pagesInfo = hubState.githubPagesInfo,
            ghcrPackages = hubState.ghcrPackages,
            secrets = hubState.actionsSecrets,
            onPutSecret = { n, v -> hub.putActionsSecretAction(n, v) },
            onDeleteSecret = { n -> hub.deleteActionsSecretAction(n) },
            onLoadRepoSecrets = { hub.refreshActionsSecrets() },
            onLoadEnvSecrets = { env -> hub.loadEnvironmentSecretsAction(env) },
            onPutEnvSecret = { env, n, v -> hub.upsertEnvironmentSecretAction(env, n, v) },
            onDeleteEnvSecret = { env, n -> hub.deleteEnvironmentSecretAction(env, n) },
            onLoadOrgSecrets = { org -> hub.loadOrgSecretsAction(org) },
            onPutOrgSecret = { org, n, v -> hub.upsertOrgSecretAction(org, n, v) },
            onDeleteOrgSecret = { org, n -> hub.deleteOrgSecretAction(org, n) },
            pendingDeploymentRunId = hubState.pendingDeploymentRunId,
            pendingDeployments = hubState.pendingDeployments,
            loading = hubState.deploymentsLoading,
            actionBusy = hubState.actionBusy,
            onDismiss = { showDeploymentsSheet = false },
            onRefresh = {
                hub.refreshDeploymentsAndVariables()
                val waitingId = uiState.workflowRuns.firstOrNull { it.status == "waiting" }?.id
                hub.refreshActionsInfraAndPending(waitingId)
            },
            onToggleWorkflow = { id, name, active -> hub.toggleWorkflowEnabled(id, name, active) },
            onDeleteCache = { hub.deleteActionsCacheById(it) },
            onReviewPendingDeployment = { runId, envId, approve -> hub.reviewPendingDeploymentAction(runId, envId, approve) },
            onSaveVariable = { name, value, isEdit -> hub.saveActionsVariable(name, value, isEdit) },
            onDeleteVariable = { name -> hub.deleteActionsVariable(name) },
        )
    }

    if (showInsightsSheet) {
        RepoInsightsSecuritySheet(
            languages = hubState.repoLanguages,
            trafficViews = hubState.trafficViews,
            trafficClones = hubState.trafficClones,
            contributors = hubState.contributors,
            dependabotAlerts = hubState.dependabotAlerts,
            codeScanningAlerts = hubState.codeScanningAlerts,
            secretScanningAlerts = hubState.secretScanningAlerts,
            rulesets = hubState.repoRulesets,
            securityAdvisories = hubState.securityAdvisories,
            tagProtections = hubState.tagProtections,
            autolinks = hubState.repoAutolinks,
            topReferrers = hubState.topTrafficReferrers,
            topPaths = hubState.topTrafficPaths,
            webhooks = hubState.repoWebhooks,
            deployKeys = hubState.repoDeployKeys,
            customProperties = hubState.repoCustomProperties,
            submodules = hubState.repoSubmodules,
            lfsPatterns = hubState.repoLfsPatterns,
            onCreateDraftAdvisory = { s, d, sev -> hub.createDraftAdvisoryAction(s, d, sev) },
            onCreateAutolink = { p, u -> hub.createAutolinkAction(p, u) },
            onRedeliverWebhook = { id -> hub.redeliverWebhookAction(id) },
            onRenameRepo = { n -> hub.renameRepoAction(n) },
            onTransferRepo = { o -> hub.transferRepoAction(o) },
            sbomDocument = hubState.sbomDocument,
            sbomLoading = hubState.sbomLoading,
            loading = hubState.insightsLoading,
            actionBusy = hubState.actionBusy,
            note = hubState.insightsNote,
            onDismiss = { showInsightsSheet = false },
            onRefresh = { hub.refreshRepoInsightsAndSecurity(); hub.refreshSecurityExtras() },
            onLoadSbom = { hub.loadRepoSbom() },
            onDismissDependabot = { hub.dismissDependabotAlertById(it) },
            onCreateBumpPr = { num, pkg, ver -> hub.createDependabotBumpPrAction(num, pkg, ver) },
            onDismissCodeScan = { hub.dismissCodeScanningAlertById(it) },
            onOpenUrl = onOpenUrl,
        )
    }

    if (showGistsSheet) {
        GistsManagerSheet(
            gists = hubState.gists,
            selectedGist = hubState.selectedGistDetail,
            loading = hubState.gistsLoading,
            actionBusy = hubState.actionBusy,
            onDismiss = { showGistsSheet = false },
            onRefresh = { hub.refreshGists() },
            onSelectGist = { id -> hub.openGistDetail(id) },
            onClearSelectedGist = { hub.closeGistDetail() },
            onCreateGist = { file, content, desc, pub -> hub.createGist(file, content, desc, pub) },
            onEditGist = { id, file, content, desc -> hub.editExistingGist(id, file, content, desc) },
            onForkGist = { id -> hub.forkExistingGist(id) },
            onDeleteGist = { id -> hub.deleteGist(id) },
            gistRevisions = hubState.gistRevisions,
            onLoadGistRevisions = { id -> hub.loadGistRevisionsAction(id) },
            onOpenUrl = onOpenUrl,
        )
    }

    if (showSocialSheet) {
        LaunchedEffect(showSocialSheet) { hub.loadAccountSocialExtras(uiState.currentUser?.login.orEmpty()) }
        SocialProfileSheet(
            currentUserLogin = uiState.currentUser?.login,
            followers = hubState.followers,
            following = hubState.following,
            sshKeys = hubState.sshKeys,
            gpgKeys = hubState.gpgKeys,
            codespaces = hubState.codespaces,
            blockedUsers = hubState.blockedUsers,
            contributions = hubState.myContributions,
            organizations = hubState.myOrganizations,
            activityFeed = hubState.myActivityFeed,
            emails = hubState.myEmails,
            offlineDrafts = offlineDrafts,
            cacheSizeKb = offlineDraftStore.approxCacheSizeKb(),
            poll15mEnabled = poll15mEnabled,
            onTogglePoll15m = { enabled ->
                poll15mEnabled = enabled
                CommitShipNotificationChannels.setBackgroundPollEnabled(context, enabled)
            },
            onClearOfflineDrafts = {
                offlineDraftStore.clearAll()
                offlineDrafts = emptyList()
            },
            onSyncWidget = {
                CommitShipAppWidgetProvider.updateSnapshot(
                    context = context,
                    repoName = uiState.selectedRepo?.fullName ?: "CommitShip",
                    ciStatus = uiState.workflowRuns.firstOrNull()?.conclusion ?: "Ready",
                    unreadCount = hubState.unreadNotificationCount,
                    contributionsTotal = hubState.myContributions.totalContributions,
                )
            },
            onExportCodespaceBranch = { name -> hub.exportCodespaceBranchAction(name) },
            checkedTarget = hubState.checkedFollowTarget,
            checkedFollowing = hubState.checkedFollowState,
            loading = hubState.socialLoading || hubState.accountExtrasLoading,
            actionBusy = hubState.actionBusy,
            onDismiss = { showSocialSheet = false },
            onRefresh = {
                uiState.currentUser?.login?.let { hub.refreshSocialGraph(it) }
                hub.refreshKeysAndCodespaces()
                hub.refreshBlockedUsers()
            },
            onLookupUser = { hub.lookupFollowStatus(it) },
            onToggleFollow = { user, following ->
                hub.toggleFollowUser(user, following, uiState.currentUser?.login)
            },
            onUpdateProfile = { name, bio, company, loc, blog -> hub.updateMyProfile(name, bio, company, loc, blog) },
            onToggleCodespace = { name, start -> hub.toggleCodespace(name, start) },
            onToggleBlockUser = { user, block -> hub.toggleBlockUser(user, block) },
            onChangeUserStatus = { emoji, msg, busy -> hub.updateMyUserStatus(emoji, msg, busy) },
            onOpenUrl = onOpenUrl,
        )
    }

    hubState.branchProtectionTarget?.let { targetBranch ->
        BranchProtectionSheet(
            branchName = targetBranch,
            info = hubState.branchProtectionInfo,
            message = hubState.branchProtectionMessage,
            onDismiss = { hub.closeBranchProtection() },
        )
    }

    if (showWikiSheet) {
        RepoWikiSheet(
            snapshot = hubState.wikiSnapshot,
            loading = hubState.wikiLoading,
            error = hubState.wikiError,
            onDismiss = { showWikiSheet = false },
            onRefresh = { hub.loadRepoWiki(tokenProvider) },
            onSavePage = { fname, content, msg ->
                hub.saveRepoWikiPage(
                    tokenProvider = tokenProvider,
                    filename = fname,
                    content = content,
                    commitMessage = msg,
                    authorName = uiState.currentUser?.login.orEmpty(),
                    authorEmail = "${uiState.currentUser?.login ?: "user"}@users.noreply.github.com",
                )
            },
        )
    }

    if (showProjectsSheet) {
        ProjectsV2Sheet(
            projects = hubState.projectsV2,
            onAddDraftItem = { pid, title -> hub.addProjectV2DraftAction(pid, title) },
            loading = hubState.projectsV2Loading,
            onDismiss = { showProjectsSheet = false },
            onRefresh = { hub.refreshProjectsV2() },
            onOpenUrl = onOpenUrl,
        )
    }

    if (showFileHistorySheet) {
        FileHistoryBlameSheet(
            initialPath = hubState.fileHistoryPath,
            commits = hubState.fileHistoryCommits,
            blameRanges = hubState.fileBlameRanges,
            loading = hubState.fileHistoryLoading,
            onDismiss = { showFileHistorySheet = false },
            onLoadPath = { hub.loadFileHistoryAndBlame(it) },
            onInspectCommit = { sha ->
                showFileHistorySheet = false
                hub.openCommitDetail(sha)
            },
        )
    }
}
