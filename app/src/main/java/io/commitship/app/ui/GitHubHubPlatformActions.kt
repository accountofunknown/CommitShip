package io.commitship.app.ui

import io.commitship.core.github.PendingReviewDraftComment
import io.commitship.core.github.addProjectV2DraftIssue
import io.commitship.core.github.convertIssueToDiscussion
import io.commitship.core.github.createAutolink
import io.commitship.core.github.createCommitComment
import io.commitship.core.github.createDraftSecurityAdvisory
import io.commitship.core.github.createLightweightTag
import io.commitship.core.github.deleteDiscussion
import io.commitship.core.github.deleteReleaseAsset
import io.commitship.core.github.exportCodespaceToBranch
import io.commitship.core.github.getCommunityProfile
import io.commitship.core.github.getGitHubPagesInfo
import io.commitship.core.github.getMyContributionCalendar
import io.commitship.core.github.getTopTrafficPaths
import io.commitship.core.github.getTopTrafficReferrers
import io.commitship.core.github.listAutolinks
import io.commitship.core.github.listCheckRunAnnotations
import io.commitship.core.github.listCommitComments
import io.commitship.core.github.listGistRevisions
import io.commitship.core.github.listIssueTemplates
import io.commitship.core.github.listMyEmails
import io.commitship.core.github.listMyOrganizations
import io.commitship.core.github.listPrTimelineEvents
import io.commitship.core.github.listRepoCustomProperties
import io.commitship.core.github.listRepoDeployKeys
import io.commitship.core.github.listRepoWebhooks
import io.commitship.core.github.listSecurityAdvisories
import io.commitship.core.github.listSubIssues
import io.commitship.core.github.listTagProtection
import io.commitship.core.github.listUserActivityFeed
import io.commitship.core.github.listUserContainerPackages
import io.commitship.core.github.loadCodeownersRules
import io.commitship.core.github.loadRepoSubmodulesAndLfs
import io.commitship.core.github.markDiscussionCommentAsAnswer
import io.commitship.core.github.markNotificationDone
import io.commitship.core.github.minimizeComment
import io.commitship.core.github.pinDiscussion
import io.commitship.core.github.redeliverLatestWebhook
import io.commitship.core.github.renameRepository
import io.commitship.core.github.revertPullRequest
import io.commitship.core.github.searchCommits
import io.commitship.core.github.searchTopics
import io.commitship.core.github.submitBatchedPrReview
import io.commitship.core.github.toggleMarkdownTaskItem
import io.commitship.core.github.transferIssue
import io.commitship.core.github.transferRepository
import io.commitship.core.github.updateIssueBody
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// --- Full Stitch 15-Screen Completion Actions ---

fun GitHubHubController.loadPrReviewExtras(prNumber: Int) {
    val repo = currentRepo() ?: return
    scope.launch {
        val timeline = try {
            extApi.listPrTimelineEvents(repo.owner.login, repo.name, prNumber)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            emptyList()
        }
        val codeowners = try {
            extApi.loadCodeownersRules(repo.owner.login, repo.name)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            emptyList()
        }
        _state.update { it.copy(prTimelineEvents = timeline, prCodeowners = codeowners) }
    }
}

fun GitHubHubController.queuePendingReviewComment(path: String, line: Int, body: String) {
    if (body.isBlank()) return
    val draft = PendingReviewDraftComment(path = path, line = maxOf(1, line), body = body.trim())
    _state.update { it.copy(pendingReviewDrafts = it.pendingReviewDrafts + draft) }
    onSnackbar("Added comment to batched pending review")
}

fun GitHubHubController.submitBatchedReviewAction(prNumber: Int, event: String, body: String) {
    val repo = currentRepo() ?: return
    val drafts = _state.value.pendingReviewDrafts
    scope.launch {
        try {
            extApi.submitBatchedPrReview(repo.owner.login, repo.name, prNumber, event, body, drafts)
            _state.update { it.copy(pendingReviewDrafts = emptyList()) }
            onSnackbar("Submitted batched review (${drafts.size} inline comment(s))")
            _state.value.selectedPrDetail?.pr?.let { openPullRequestDetail(it) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Review submit failed: ${e.message}")
        }
    }
}

fun GitHubHubController.revertPrAction(prNodeId: String, prNumber: Int) {
    if (prNodeId.isBlank()) {
        onSnackbar("PR node ID unavailable for revert")
        return
    }
    scope.launch {
        try {
            extApi.revertPullRequest(prNodeId, "Revert PR #$prNumber")
            onSnackbar("Revert PR created for #$prNumber")
            refreshPullRequests()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Revert PR failed: ${e.message}")
        }
    }
}

fun GitHubHubController.loadIssueExtras(issueNumber: Int) {
    val repo = currentRepo() ?: return
    scope.launch {
        val templates = try {
            extApi.listIssueTemplates(repo.owner.login, repo.name)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            emptyList()
        }
        val subs = try {
            extApi.listSubIssues(repo.owner.login, repo.name, issueNumber)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            emptyList()
        }
        val community = try {
            extApi.getCommunityProfile(repo.owner.login, repo.name)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        }
        _state.update {
            it.copy(issueTemplates = templates, issueSubIssues = subs, communityProfile = community)
        }
    }
}

fun GitHubHubController.toggleIssueTaskItem(issueNumber: Int, currentBody: String, taskIndex: Int) {
    val repo = currentRepo() ?: return
    val updatedBody = toggleMarkdownTaskItem(currentBody, taskIndex)
    scope.launch {
        try {
            extApi.updateIssueBody(repo.owner.login, repo.name, issueNumber, updatedBody)
            onSnackbar("Updated tasklist item")
            _state.value.selectedIssueDetail?.issue?.let { openIssueDetail(it) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Tasklist update failed: ${e.message}")
        }
    }
}

fun GitHubHubController.transferIssueAction(issueNodeId: String, targetRepoNodeId: String) {
    if (issueNodeId.isBlank() || targetRepoNodeId.isBlank()) return
    scope.launch {
        try {
            extApi.transferIssue(issueNodeId, targetRepoNodeId)
            onSnackbar("Issue transferred")
            refreshIssues()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Transfer failed: ${e.message}")
        }
    }
}

fun GitHubHubController.convertIssueToDiscussionAction(issueNodeId: String, categoryId: String) {
    if (issueNodeId.isBlank() || categoryId.isBlank()) return
    scope.launch {
        try {
            extApi.convertIssueToDiscussion(issueNodeId, categoryId)
            onSnackbar("Issue converted to discussion")
            refreshIssues()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Convert to discussion failed: ${e.message}")
        }
    }
}

fun GitHubHubController.minimizeCommentAction(commentNodeId: String, reason: String = "OFF_TOPIC") {
    if (commentNodeId.isBlank()) return
    scope.launch {
        try {
            extApi.minimizeComment(commentNodeId, reason)
            onSnackbar("Comment hidden ($reason)")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Hide comment failed: ${e.message}")
        }
    }
}

fun GitHubHubController.addProjectV2DraftAction(projectId: String, title: String, body: String = "") {
    if (projectId.isBlank() || title.isBlank()) return
    scope.launch {
        try {
            extApi.addProjectV2DraftIssue(projectId, title.trim(), body.trim())
            onSnackbar("Added draft item to project")
            refreshProjectsV2()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Add draft item failed: ${e.message}")
        }
    }
}

fun GitHubHubController.loadActionsPlatformExtras(checkRunId: Long? = null) {
    val repo = currentRepo() ?: return
    scope.launch {
        val annotations = if (checkRunId != null) {
            try {
                extApi.listCheckRunAnnotations(repo.owner.login, repo.name, checkRunId)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                emptyList()
            }
        } else emptyList()
        val pages = try {
            extApi.getGitHubPagesInfo(repo.owner.login, repo.name)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        }
        val pkgs = try {
            extApi.listUserContainerPackages()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            emptyList()
        }
        _state.update {
            it.copy(checkRunAnnotations = annotations, githubPagesInfo = pages, ghcrPackages = pkgs)
        }
    }
}

fun GitHubHubController.deleteReleaseAssetAction(assetId: Long) {
    val repo = currentRepo() ?: return
    scope.launch {
        try {
            extApi.deleteReleaseAsset(repo.owner.login, repo.name, assetId)
            onSnackbar("Release asset deleted")
            onRefreshReleasesAndCi()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Delete asset failed: ${e.message}")
        }
    }
}

fun GitHubHubController.loadSecurityAdminExtras() {
    val repo = currentRepo() ?: return
    scope.launch {
        val advisories = try { extApi.listSecurityAdvisories(repo.owner.login, repo.name) } catch (e: Exception) { if (e is CancellationException) throw e; emptyList() }
        val tagProts = try { extApi.listTagProtection(repo.owner.login, repo.name) } catch (e: Exception) { if (e is CancellationException) throw e; emptyList() }
        val autolinks = try { extApi.listAutolinks(repo.owner.login, repo.name) } catch (e: Exception) { if (e is CancellationException) throw e; emptyList() }
        val referrers = try { extApi.getTopTrafficReferrers(repo.owner.login, repo.name) } catch (e: Exception) { if (e is CancellationException) throw e; emptyList() }
        val paths = try { extApi.getTopTrafficPaths(repo.owner.login, repo.name) } catch (e: Exception) { if (e is CancellationException) throw e; emptyList() }
        val hooks = try { extApi.listRepoWebhooks(repo.owner.login, repo.name) } catch (e: Exception) { if (e is CancellationException) throw e; emptyList() }
        val keys = try { extApi.listRepoDeployKeys(repo.owner.login, repo.name) } catch (e: Exception) { if (e is CancellationException) throw e; emptyList() }
        val props = try { extApi.listRepoCustomProperties(repo.owner.login, repo.name) } catch (e: Exception) { if (e is CancellationException) throw e; emptyList() }
        val (subs, lfs) = try { extApi.loadRepoSubmodulesAndLfs(repo.owner.login, repo.name) } catch (e: Exception) { if (e is CancellationException) throw e; emptyList<io.commitship.core.github.GitSubmoduleItem>() to emptyList() }
        _state.update {
            it.copy(
                securityAdvisories = advisories,
                tagProtections = tagProts,
                repoAutolinks = autolinks,
                topTrafficReferrers = referrers,
                topTrafficPaths = paths,
                repoWebhooks = hooks,
                repoDeployKeys = keys,
                repoCustomProperties = props,
                repoSubmodules = subs,
                repoLfsPatterns = lfs,
            )
        }
    }
}

fun GitHubHubController.createDraftAdvisoryAction(summary: String, description: String, severity: String) {
    val repo = currentRepo() ?: return
    if (summary.isBlank()) return
    scope.launch {
        try {
            extApi.createDraftSecurityAdvisory(repo.owner.login, repo.name, summary.trim(), description.trim(), severity)
            onSnackbar("Draft security advisory created")
            loadSecurityAdminExtras()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Advisory failed: ${e.message}")
        }
    }
}

fun GitHubHubController.createAutolinkAction(prefix: String, urlTemplate: String) {
    val repo = currentRepo() ?: return
    if (prefix.isBlank() || urlTemplate.isBlank()) return
    scope.launch {
        try {
            extApi.createAutolink(repo.owner.login, repo.name, prefix.trim(), urlTemplate.trim())
            onSnackbar("Autolink added")
            loadSecurityAdminExtras()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Autolink failed: ${e.message}")
        }
    }
}

fun GitHubHubController.redeliverWebhookAction(hookId: Long) {
    val repo = currentRepo() ?: return
    scope.launch {
        try {
            val ok = extApi.redeliverLatestWebhook(repo.owner.login, repo.name, hookId)
            onSnackbar(if (ok) "Webhook redelivery triggered" else "No prior deliveries found for webhook")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Redeliver failed: ${e.message}")
        }
    }
}

fun GitHubHubController.transferRepoAction(newOwner: String) {
    val repo = currentRepo() ?: return
    if (newOwner.isBlank()) return
    scope.launch {
        try {
            extApi.transferRepository(repo.owner.login, repo.name, newOwner.trim())
            onSnackbar("Repository transfer requested to $newOwner")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Transfer repo failed: ${e.message}")
        }
    }
}

fun GitHubHubController.renameRepoAction(newName: String) {
    val repo = currentRepo() ?: return
    if (newName.isBlank()) return
    scope.launch {
        try {
            extApi.renameRepository(repo.owner.login, repo.name, newName.trim())
            onSnackbar("Repository renamed to $newName")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Rename repo failed: ${e.message}")
        }
    }
}

fun GitHubHubController.pinRepoDiscussion(discussionId: String) {
    scope.launch {
        try {
            extApi.pinDiscussion(discussionId)
            onSnackbar("Discussion pinned")
            refreshDiscussions()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Pin discussion failed: ${e.message}")
        }
    }
}

fun GitHubHubController.deleteRepoDiscussion(discussionId: String) {
    scope.launch {
        try {
            extApi.deleteDiscussion(discussionId)
            onSnackbar("Discussion deleted")
            refreshDiscussions()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Delete discussion failed: ${e.message}")
        }
    }
}

fun GitHubHubController.markDiscussionAnswer(commentNodeId: String) {
    scope.launch {
        try {
            extApi.markDiscussionCommentAsAnswer(commentNodeId)
            onSnackbar("Marked as accepted answer")
            refreshDiscussions()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Mark answer failed: ${e.message}")
        }
    }
}

fun GitHubHubController.loadCommitCommentsAction(sha: String) {
    val repo = currentRepo() ?: return
    scope.launch {
        val list = try {
            extApi.listCommitComments(repo.owner.login, repo.name, sha)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            emptyList()
        }
        _state.update { it.copy(commitComments = list) }
    }
}

fun GitHubHubController.postCommitCommentAction(sha: String, body: String, path: String? = null, line: Int? = null) {
    val repo = currentRepo() ?: return
    if (body.isBlank()) return
    scope.launch {
        try {
            extApi.createCommitComment(repo.owner.login, repo.name, sha, body.trim(), path, line)
            onSnackbar("Commit comment posted")
            loadCommitCommentsAction(sha)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Commit comment failed: ${e.message}")
        }
    }
}

fun GitHubHubController.tagCommitAction(sha: String, tagName: String) {
    val repo = currentRepo() ?: return
    if (tagName.isBlank()) return
    scope.launch {
        try {
            extApi.createLightweightTag(repo.owner.login, repo.name, tagName.trim(), sha)
            onSnackbar("Created tag ${tagName.trim()}")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Tag creation failed: ${e.message}")
        }
    }
}

fun GitHubHubController.loadGistRevisionsAction(gistId: String) {
    scope.launch {
        val revs = try {
            extApi.listGistRevisions(gistId)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            emptyList()
        }
        _state.update { it.copy(gistRevisions = revs) }
    }
}

fun GitHubHubController.exportCodespaceBranchAction(name: String) {
    scope.launch {
        try {
            extApi.exportCodespaceToBranch(name)
            onSnackbar("Exported codespace changes to branch")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Codespace export failed: ${e.message}")
        }
    }
}

fun GitHubHubController.markNotificationDoneAction(threadId: String) {
    scope.launch {
        try {
            extApi.markNotificationDone(threadId)
            _state.update { st -> st.copy(notifications = st.notifications.filterNot { it.id == threadId }) }
            onSnackbar("Notification marked done")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Mark done failed: ${e.message}")
        }
    }
}

fun GitHubHubController.loadAccountSocialExtras(username: String) {
    scope.launch {
        val emails = try { extApi.listMyEmails() } catch (e: Exception) { if (e is CancellationException) throw e; emptyList() }
        val orgs = try { extApi.listMyOrganizations() } catch (e: Exception) { if (e is CancellationException) throw e; emptyList() }
        val feed = if (username.isNotBlank()) {
            try { extApi.listUserActivityFeed(username) } catch (e: Exception) { if (e is CancellationException) throw e; emptyList() }
        } else emptyList()
        val contribs = try { extApi.getMyContributionCalendar() } catch (e: Exception) { if (e is CancellationException) throw e; io.commitship.core.github.ContributionCalendarSummary() }
        _state.update {
            it.copy(
                myEmails = emails,
                myOrganizations = orgs,
                myActivityFeed = feed,
                myContributions = contribs,
            )
        }
    }
}

fun GitHubHubController.searchCommitsAndTopics(query: String) {
    if (query.isBlank()) return
    scope.launch {
        val commits = try { extApi.searchCommits(query.trim()) } catch (e: Exception) { if (e is CancellationException) throw e; emptyList() }
        val topics = try { extApi.searchTopics(query.trim()) } catch (e: Exception) { if (e is CancellationException) throw e; emptyList() }
        _state.update { it.copy(commitSearchResults = commits, topicSearchResults = topics) }
    }
}
