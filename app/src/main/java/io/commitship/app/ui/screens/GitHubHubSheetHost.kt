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


internal class GitHubHubDialogsState {
    var showCreateBranchDialog by mutableStateOf(false)
    var showMergeBranchDialog by mutableStateOf(false)
    var showCompareDialog by mutableStateOf(false)
    var pendingDeleteBranch by mutableStateOf<String?>(null)
    var showCreatePrDialog by mutableStateOf(false)
    var showCreateIssueDialog by mutableStateOf(false)
    var showMilestonesSheet by mutableStateOf(false)
    var showLabelsSheet by mutableStateOf(false)
    var showDeploymentsSheet by mutableStateOf(false)
    var showInsightsSheet by mutableStateOf(false)
    var showGistsSheet by mutableStateOf(false)
    var showSocialSheet by mutableStateOf(false)
    var showProjectsSheet by mutableStateOf(false)
    var showWikiSheet by mutableStateOf(false)
    var showFileHistorySheet by mutableStateOf(false)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GitHubHubSheetHost(
    repo: io.commitship.core.github.GitHubRepo,
    uiState: CommitShipUiState,
    hubState: GitHubHubState,
    hub: GitHubHubController,
    dialogs: GitHubHubDialogsState,
    tokenProvider: () -> String?,
    onOpenUrl: (String) -> Unit,
) {
    val context = LocalContext.current
    val offlineDraftStore = remember(context) { OfflineDraftStore(context) }
    var offlineDrafts by remember { mutableStateOf(offlineDraftStore.listDrafts()) }
    var poll15mEnabled by remember { mutableStateOf(CommitShipNotificationChannels.isBackgroundPollEnabled(context)) }

    // --- Dialogs & Detail Sheets ---

    if (dialogs.showCreateBranchDialog) {
        var name by remember { mutableStateOf("") }
        var fromBranch by remember { mutableStateOf(uiState.selectedBranch) }
        AlertDialog(
            onDismissRequest = { dialogs.showCreateBranchDialog = false },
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
                        dialogs.showCreateBranchDialog = false
                    },
                    enabled = name.isNotBlank() && fromBranch.isNotBlank(),
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { dialogs.showCreateBranchDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (dialogs.showMergeBranchDialog) {
        var base by remember { mutableStateOf(uiState.selectedBranch) }
        var head by remember { mutableStateOf("") }
        var message by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { dialogs.showMergeBranchDialog = false },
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
                        dialogs.showMergeBranchDialog = false
                    },
                    enabled = base.isNotBlank() && head.isNotBlank() && base != head,
                ) { Text("Merge") }
            },
            dismissButton = {
                TextButton(onClick = { dialogs.showMergeBranchDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (dialogs.showCompareDialog) {
        var base by remember { mutableStateOf(repo.defaultBranch) }
        var head by remember { mutableStateOf(uiState.selectedBranch) }
        AlertDialog(
            onDismissRequest = { dialogs.showCompareDialog = false },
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
                        dialogs.showCompareDialog = false
                    },
                    enabled = base.isNotBlank() && head.isNotBlank(),
                ) { Text("Compare") }
            },
            dismissButton = {
                TextButton(onClick = { dialogs.showCompareDialog = false }) { Text("Cancel") }
            },
        )
    }

    dialogs.pendingDeleteBranch?.let { branchToDelete ->
        AlertDialog(
            onDismissRequest = { dialogs.pendingDeleteBranch = null },
            title = { Text("Delete branch '$branchToDelete'?") },
            text = { Text("This deletes the remote branch ref on GitHub. The default branch (${repo.defaultBranch}) is protected.") },
            confirmButton = {
                Button(
                    onClick = {
                        hub.deleteBranch(branchToDelete)
                        dialogs.pendingDeleteBranch = null
                    },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { dialogs.pendingDeleteBranch = null }) { Text("Cancel") }
            },
        )
    }

    if (dialogs.showCreatePrDialog) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var head by remember { mutableStateOf(uiState.selectedBranch) }
        var base by remember { mutableStateOf(repo.defaultBranch) }
        AlertDialog(
            onDismissRequest = { dialogs.showCreatePrDialog = false },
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
                        dialogs.showCreatePrDialog = false
                    },
                    enabled = title.isNotBlank() && head.isNotBlank() && base.isNotBlank() && head != base,
                ) { Text("Open PR") }
            },
            dismissButton = {
                TextButton(onClick = { dialogs.showCreatePrDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (dialogs.showCreateIssueDialog) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var labels by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { dialogs.showCreateIssueDialog = false },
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
                        dialogs.showCreateIssueDialog = false
                    },
                    enabled = title.isNotBlank(),
                ) { Text("Create Issue") }
            },
            dismissButton = {
                TextButton(onClick = { dialogs.showCreateIssueDialog = false }) { Text("Cancel") }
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

    if (dialogs.showMilestonesSheet) {
        MilestonesManagerSheet(
            milestones = hubState.milestones,
            loading = hubState.milestonesLoading,
            actionBusy = hubState.actionBusy,
            onDismiss = { dialogs.showMilestonesSheet = false },
            onRefresh = { hub.refreshMilestones() },
            onCreateMilestone = { title, desc, due -> hub.createMilestone(title, desc, due) },
            onToggleState = { num, st -> hub.toggleMilestoneState(num, st) },
            onDeleteMilestone = { num -> hub.deleteMilestone(num) },
        )
    }

    if (dialogs.showLabelsSheet) {
        LabelsManagerSheet(
            labels = hubState.repoLabels,
            actionBusy = hubState.actionBusy,
            onDismiss = { dialogs.showLabelsSheet = false },
            onRefresh = { hub.refreshRepoLabels() },
            onCreateLabel = { name, color, desc -> hub.createRepoLabel(name, color, desc) },
            onUpdateLabel = { cur, newName, color, desc -> hub.updateRepoLabel(cur, newName, color, desc) },
            onDeleteLabel = { name -> hub.deleteRepoLabel(name) },
        )
    }

    if (dialogs.showDeploymentsSheet) {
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
            onDismiss = { dialogs.showDeploymentsSheet = false },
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

    if (dialogs.showInsightsSheet) {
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
            onDismiss = { dialogs.showInsightsSheet = false },
            onRefresh = { hub.refreshRepoInsightsAndSecurity(); hub.refreshSecurityExtras() },
            onLoadSbom = { hub.loadRepoSbom() },
            onDismissDependabot = { hub.dismissDependabotAlertById(it) },
            onCreateBumpPr = { num, pkg, ver -> hub.createDependabotBumpPrAction(num, pkg, ver) },
            onDismissCodeScan = { hub.dismissCodeScanningAlertById(it) },
            onOpenUrl = onOpenUrl,
        )
    }

    if (dialogs.showGistsSheet) {
        GistsManagerSheet(
            gists = hubState.gists,
            selectedGist = hubState.selectedGistDetail,
            loading = hubState.gistsLoading,
            actionBusy = hubState.actionBusy,
            onDismiss = { dialogs.showGistsSheet = false },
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

    if (dialogs.showSocialSheet) {
        LaunchedEffect(dialogs.showSocialSheet) { hub.loadAccountSocialExtras(uiState.currentUser?.login.orEmpty()) }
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
            onDismiss = { dialogs.showSocialSheet = false },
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

    if (dialogs.showWikiSheet) {
        RepoWikiSheet(
            snapshot = hubState.wikiSnapshot,
            loading = hubState.wikiLoading,
            error = hubState.wikiError,
            onDismiss = { dialogs.showWikiSheet = false },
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

    if (dialogs.showProjectsSheet) {
        ProjectsV2Sheet(
            projects = hubState.projectsV2,
            onAddDraftItem = { pid, title -> hub.addProjectV2DraftAction(pid, title) },
            loading = hubState.projectsV2Loading,
            onDismiss = { dialogs.showProjectsSheet = false },
            onRefresh = { hub.refreshProjectsV2() },
            onOpenUrl = onOpenUrl,
        )
    }

    if (dialogs.showFileHistorySheet) {
        FileHistoryBlameSheet(
            initialPath = hubState.fileHistoryPath,
            commits = hubState.fileHistoryCommits,
            blameRanges = hubState.fileBlameRanges,
            loading = hubState.fileHistoryLoading,
            onDismiss = { dialogs.showFileHistorySheet = false },
            onLoadPath = { hub.loadFileHistoryAndBlame(it) },
            onInspectCommit = { sha ->
                dialogs.showFileHistorySheet = false
                hub.openCommitDetail(sha)
            },
        )
    }
}
