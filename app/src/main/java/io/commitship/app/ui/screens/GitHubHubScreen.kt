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
    val dialogs = remember { GitHubHubDialogsState() }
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
                        dialogs.showSocialSheet = true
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
                        dialogs.showGistsSheet = true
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
                    dialogs.showDeploymentsSheet = true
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
                onOpenCreateBranch = { dialogs.showCreateBranchDialog = true },
                onOpenMergeBranch = { dialogs.showMergeBranchDialog = true },
                onOpenCompare = { dialogs.showCompareDialog = true },
                onClearCompare = hub::clearCompare,
                onRequestDeleteBranch = { dialogs.pendingDeleteBranch = it },
                onInspectCommit = hub::openCommitDetail,
                onSyncFork = { hub.syncForkWithUpstream(it) },
                onInspectBranchProtection = { hub.inspectBranchProtection(it) },
                onOpenFileHistory = { dialogs.showFileHistorySheet = true },
            )
            HubSection.PULL_REQUESTS -> PullRequestsPane(
                hubState = hubState,
                onRefresh = hub::refreshPullRequests,
                onFilterChange = hub::setPrFilter,
                onCreatePr = { dialogs.showCreatePrDialog = true },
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
                onCreateIssue = { dialogs.showCreateIssueDialog = true },
                onSelectIssue = {
                    hub.refreshMilestones()
                    hub.openIssueDetail(it)
                },
                onOpenMilestones = {
                    hub.refreshMilestones()
                    dialogs.showMilestonesSheet = true
                },
                onOpenLabels = {
                    hub.refreshRepoLabels()
                    dialogs.showLabelsSheet = true
                },
                onOpenProjects = {
                    hub.refreshProjectsV2()
                    dialogs.showProjectsSheet = true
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
                    dialogs.showInsightsSheet = true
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


    GitHubHubSheetHost(
        repo = repo,
        uiState = uiState,
        hubState = hubState,
        hub = hub,
        dialogs = dialogs,
        tokenProvider = tokenProvider,
        onOpenUrl = onOpenUrl,
    )
}
