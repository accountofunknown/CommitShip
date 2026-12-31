package io.commitship.app.ui

import io.commitship.core.github.GitHubExtendedApi
import io.commitship.core.github.UpdateReleaseRequest
import io.commitship.core.github.UpdateRepoRequest
import io.commitship.core.github.WorkflowRun
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// --- Discussions ---

internal fun GitHubHubController.refreshDiscussionsImpl() {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(loading = true, discussionsMessage = null) }
        try {
            val list = extApi.listDiscussions(repo.owner.login, repo.name)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update {
                it.copy(
                    loading = false,
                    discussions = list,
                    discussionsMessage = if (list.isEmpty()) "No discussions found (or Discussions may be disabled on this repo)." else null,
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update {
                it.copy(
                    loading = false,
                    discussions = emptyList(),
                    discussionsMessage = "Discussions unavailable: ${e.message}",
                )
            }
        }
    }
}

// --- Repo Details, Star, Fork & Collaborators ---

internal fun GitHubHubController.refreshRepoDetailsAndTeamImpl() {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(loading = true, collaboratorsMessage = null) }
        try {
            val detail = extApi.getRepoDetails(repo.owner.login, repo.name)
            val starred = try {
                extApi.isRepoStarred(repo.owner.login, repo.name)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                false
            }
            val watched = try {
                extApi.isRepoWatched(repo.owner.login, repo.name)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                false
            }
            var collabMsg: String? = null
            val collabs = try {
                extApi.listCollaborators(repo.owner.login, repo.name)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                collabMsg = "Collaborators require push/admin access (${e.message})"
                emptyList()
            }
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update {
                it.copy(
                    loading = false,
                    repoDetail = detail,
                    isStarred = starred,
                    isWatched = watched,
                    collaborators = collabs,
                    collaboratorsMessage = collabMsg,
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { it.copy(loading = false) }
            onSnackbar("Repo details error: ${e.message}")
        }
    }
}

internal fun GitHubHubController.toggleStarImpl() {
    val repo = currentRepo() ?: return
    val target = !_state.value.isStarred
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.setRepoStarred(repo.owner.login, repo.name, target)
            onSnackbar(if (target) "Starred ${repo.fullName}" else "Unstarred ${repo.fullName}")
            if (isStillCurrentRepo(repo)) {
                _state.update { it.copy(isStarred = target) }
                refreshRepoDetailsAndTeam()
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Star toggle failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

internal fun GitHubHubController.forkCurrentRepoImpl() {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            val forked = extApi.forkRepository(repo.owner.login, repo.name)
            onSnackbar("Forked to ${forked.fullName}")
            onRefreshRepos()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Fork failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

// --- Workflows, Run Inspector, Re-run, Cancel & Delete Release ---

internal fun GitHubHubController.refreshWorkflowsImpl() {
    val repo = currentRepo() ?: return
    scope.launch {
        val list = try {
            extApi.listWorkflows(repo.owner.login, repo.name)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            emptyList()
        }
        if (!isStillCurrentRepo(repo)) return@launch
        _state.update { it.copy(workflows = list) }
    }
}

internal fun GitHubHubController.dispatchWorkflowImpl(workflowId: Long, workflowName: String) {
    val repo = currentRepo() ?: return
    val ref = currentBranch()
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.dispatchWorkflow(repo.owner.login, repo.name, workflowId, ref)
            onSnackbar("Dispatched '$workflowName' on $ref")
            if (isStillCurrentRepo(repo)) onRefreshReleasesAndCi()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Dispatch failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

internal fun GitHubHubController.openRunInspectorImpl(run: WorkflowRun) {
    val repo = currentRepo() ?: return
    _state.update { it.copy(runInspector = WorkflowRunInspectorState(run = run, loading = true)) }
    scope.launch {
        try {
            val jobs = extApi.listRunJobs(repo.owner.login, repo.name, run.id)
            val artifacts = try {
                extApi.listRunArtifacts(repo.owner.login, repo.name, run.id)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                emptyList()
            }
            if (!isStillCurrentRepo(repo) || _state.value.runInspector?.run?.id != run.id) return@launch
            _state.update {
                it.copy(
                    runInspector = WorkflowRunInspectorState(
                        run = run,
                        loading = false,
                        jobs = jobs,
                        artifacts = artifacts,
                    )
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s -> s.copy(runInspector = s.runInspector?.copy(loading = false)) }
            onSnackbar("Run details failed: ${e.message}")
        }
    }
}

internal fun GitHubHubController.closeRunInspectorImpl() {
    _state.update { it.copy(runInspector = null) }
}

internal fun GitHubHubController.rerunWorkflowRunImpl(runId: Long) {
    val repo = currentRepo() ?: return
    if (_state.value.actionBusy) return
    scope.launch {
        _state.update { s -> s.copy(actionBusy = true, runInspector = s.runInspector?.copy(actionBusy = true)) }
        try {
            extApi.rerunWorkflowRun(repo.owner.login, repo.name, runId)
            onSnackbar("Triggered workflow re-run")
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { it.copy(runInspector = null) }
            onRefreshReleasesAndCi()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s -> s.copy(runInspector = s.runInspector?.copy(actionBusy = false)) }
            onSnackbar("Re-run failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

internal fun GitHubHubController.cancelWorkflowRunImpl(runId: Long) {
    val repo = currentRepo() ?: return
    if (_state.value.actionBusy) return
    scope.launch {
        _state.update { s -> s.copy(actionBusy = true, runInspector = s.runInspector?.copy(actionBusy = true)) }
        try {
            extApi.cancelWorkflowRun(repo.owner.login, repo.name, runId)
            onSnackbar("Cancellation requested")
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { it.copy(runInspector = null) }
            onRefreshReleasesAndCi()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s -> s.copy(runInspector = s.runInspector?.copy(actionBusy = false)) }
            onSnackbar("Cancel failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

internal fun GitHubHubController.deleteReleaseImpl(releaseId: Long, tagName: String) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.deleteRelease(repo.owner.login, repo.name, releaseId)
            onSnackbar("Deleted GitHub Release $tagName")
            if (isStillCurrentRepo(repo)) onRefreshReleasesAndCi()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Delete release failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

// --- Notifications Inbox ---

internal fun GitHubHubController.openNotificationsImpl(open: Boolean) {
    _state.update { it.copy(showNotifications = open) }
    if (open) refreshNotifications()
}

internal fun GitHubHubController.setShowAllNotificationsImpl(showAll: Boolean) {
    _state.update { it.copy(showAllNotifications = showAll) }
    refreshNotifications()
}

internal fun GitHubHubController.refreshNotificationsImpl() {
    val includeRead = _state.value.showAllNotifications
    scope.launch {
        _state.update { it.copy(notificationsLoading = true, notificationsError = null) }
        try {
            val items = extApi.listNotifications(includeRead = includeRead, perPage = 40, page = 1)
            if (_state.value.showAllNotifications != includeRead) return@launch
            _state.update {
                it.copy(
                    notificationsLoading = false,
                    notifications = items,
                    notificationsPage = 1,
                    hasMoreNotifications = items.size >= 40,
                    notificationsError = null,
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            val raw = e.message.orEmpty()
            val friendly = if (raw.contains("403") || raw.contains("Resource not accessible", ignoreCase = true)) {
                "GitHub's Notifications API requires a Classic Personal Access Token with the 'notifications' scope. Fine-grained PATs currently return HTTP 403 for /notifications."
            } else {
                "Notifications unavailable: $raw"
            }
            _state.update {
                it.copy(
                    notificationsLoading = false,
                    hasMoreNotifications = false,
                    notificationsError = friendly,
                )
            }
        }
    }
}

internal fun GitHubHubController.loadMoreNotificationsImpl() {
    val snap = _state.value
    if (snap.notificationsLoading || !snap.hasMoreNotifications) return
    val nextPage = snap.notificationsPage + 1
    val includeRead = snap.showAllNotifications
    scope.launch {
        _state.update { it.copy(notificationsLoading = true) }
        try {
            val more = extApi.listNotifications(includeRead = includeRead, perPage = 40, page = nextPage)
            _state.update { cur ->
                val existingIds = cur.notifications.mapTo(hashSetOf()) { it.id }
                val merged = cur.notifications + more.filter { it.id !in existingIds }
                cur.copy(
                    notificationsLoading = false,
                    notifications = merged,
                    notificationsPage = nextPage,
                    hasMoreNotifications = more.size >= 40,
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _state.update { it.copy(notificationsLoading = false) }
            onSnackbar("Load more notifications error: ${e.message}")
        }
    }
}

internal fun GitHubHubController.markNotificationReadImpl(threadId: String) {
    scope.launch {
        try {
            extApi.markNotificationRead(threadId)
            _state.update { s ->
                s.copy(
                    notifications = s.notifications.map {
                        if (it.id == threadId) it.copy(unread = false) else it
                    }
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Mark read failed: ${e.message}")
        }
    }
}

internal fun GitHubHubController.markAllNotificationsReadImpl() {
    scope.launch {
        try {
            extApi.markAllNotificationsRead()
            _state.update { s ->
                s.copy(notifications = s.notifications.map { it.copy(unread = false) })
            }
            onSnackbar("All notifications marked as read")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Mark all read failed: ${e.message}")
        }
    }
}

// --- Repository Code Search, Labels & Settings Update (v2.1.0) ---

internal fun GitHubHubController.searchCodeImpl(query: String) {
    val repo = currentRepo() ?: return
    val trimmed = query.trim()
    _state.update {
        it.copy(
            codeSearchQuery = query,
            codeSearchLoading = trimmed.isNotEmpty(),
            codeSearchError = null,
            codeSearchResults = if (trimmed.isEmpty()) emptyList() else it.codeSearchResults,
            codeSearchTotal = if (trimmed.isEmpty()) 0 else it.codeSearchTotal,
        )
    }
    codeSearchJob?.cancel()
    if (trimmed.isEmpty()) return
    codeSearchJob = scope.launch {
        try {
            val res = extApi.searchRepositoryCode(repo.owner.login, repo.name, trimmed)
            if (!isStillCurrentRepo(repo) || _state.value.codeSearchQuery.trim() != trimmed) return@launch
            _state.update {
                it.copy(
                    codeSearchLoading = false,
                    codeSearchResults = res.items,
                    codeSearchTotal = res.totalCount,
                    codeSearchError = null,
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo) || _state.value.codeSearchQuery.trim() != trimmed) return@launch
            _state.update {
                it.copy(
                    codeSearchLoading = false,
                    codeSearchError = "Code search failed: ${e.message}",
                )
            }
        }
    }
}

internal fun GitHubHubController.loadRepoLabelsIfNeededImpl() {
    val repo = currentRepo() ?: return
    if (_state.value.repoLabels.isNotEmpty()) return
    scope.launch {
        try {
            val labels = extApi.listRepoLabels(repo.owner.login, repo.name)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { it.copy(repoLabels = labels) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }
    }
}

internal fun GitHubHubController.addLabelImpl(issueNumber: Int, labelName: String, isPr: Boolean) {
    val repo = currentRepo() ?: return
    val clean = labelName.trim()
    if (clean.isEmpty()) return
    scope.launch {
        try {
            val updatedLabels = extApi.addLabels(repo.owner.login, repo.name, issueNumber, listOf(clean))
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s ->
                if (isPr) {
                    val cur = s.selectedPrDetail
                    val updatedPr = if (cur?.pr?.number == issueNumber) cur.copy(pr = cur.pr.copy(labels = updatedLabels)) else cur
                    s.copy(
                        selectedPrDetail = updatedPr,
                        pullRequests = s.pullRequests.map { if (it.number == issueNumber) it.copy(labels = updatedLabels) else it },
                    )
                } else {
                    val cur = s.selectedIssueDetail
                    val updatedIssue = if (cur?.issue?.number == issueNumber) cur.copy(issue = cur.issue.copy(labels = updatedLabels)) else cur
                    s.copy(
                        selectedIssueDetail = updatedIssue,
                        issues = s.issues.map { if (it.number == issueNumber) it.copy(labels = updatedLabels) else it },
                    )
                }
            }
            onSnackbar("Added label '$clean' to #$issueNumber")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            onSnackbar("Add label failed: ${e.message}")
        }
    }
}

internal fun GitHubHubController.removeLabelImpl(issueNumber: Int, labelName: String, isPr: Boolean) {
    val repo = currentRepo() ?: return
    scope.launch {
        try {
            extApi.removeLabel(repo.owner.login, repo.name, issueNumber, labelName)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s ->
                if (isPr) {
                    val cur = s.selectedPrDetail
                    val updatedPr = if (cur?.pr?.number == issueNumber) {
                        cur.copy(pr = cur.pr.copy(labels = cur.pr.labels.filterNot { it.name == labelName }))
                    } else cur
                    s.copy(
                        selectedPrDetail = updatedPr,
                        pullRequests = s.pullRequests.map {
                            if (it.number == issueNumber) it.copy(labels = it.labels.filterNot { l -> l.name == labelName }) else it
                        },
                    )
                } else {
                    val cur = s.selectedIssueDetail
                    val updatedIssue = if (cur?.issue?.number == issueNumber) {
                        cur.copy(issue = cur.issue.copy(labels = cur.issue.labels.filterNot { it.name == labelName }))
                    } else cur
                    s.copy(
                        selectedIssueDetail = updatedIssue,
                        issues = s.issues.map {
                            if (it.number == issueNumber) it.copy(labels = it.labels.filterNot { l -> l.name == labelName }) else it
                        },
                    )
                }
            }
            onSnackbar("Removed label '$labelName' from #$issueNumber")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            onSnackbar("Remove label failed: ${e.message}")
        }
    }
}

internal fun GitHubHubController.updateRepoMetadataImpl(
    description: String,
    homepage: String,
    rawTopics: String? = null,
) {
    val repo = currentRepo() ?: return
    val currentTopics = _state.value.repoDetail?.topics.orEmpty()
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            var updated = extApi.updateRepository(
                owner = repo.owner.login,
                repo = repo.name,
                request = UpdateRepoRequest(
                    description = description.trim(),
                    homepage = homepage.trim(),
                ),
            )
            if (rawTopics != null) {
                val parsed = GitHubExtendedApi.normalizeRepoTopics(rawTopics.split(','))
                if (parsed != currentTopics) {
                    val savedTopics = extApi.replaceRepoTopics(repo.owner.login, repo.name, parsed)
                    updated = updated.copy(topics = savedTopics)
                }
            }
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { it.copy(actionBusy = false, repoDetail = updated) }
            onSnackbar("Updated repository info")
            onRefreshRepos()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { it.copy(actionBusy = false) }
            onSnackbar("Update repo info failed: ${e.message}")
        }
    }
}

// --- v2.3.0 GitHub Actions, Releases/Tags, PR/Issue Editing, Assignees & Watch ---

internal fun GitHubHubController.toggleWatchImpl() {
    val repo = currentRepo() ?: return
    if (_state.value.actionBusy) return
    val target = !_state.value.isWatched
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.setRepoWatched(repo.owner.login, repo.name, target)
            onSnackbar(if (target) "Watching ${repo.fullName}" else "Unwatched ${repo.fullName}")
            if (isStillCurrentRepo(repo)) {
                _state.update { it.copy(isWatched = target) }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Watch toggle failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

internal fun GitHubHubController.rerunFailedJobsImpl(runId: Long) {
    val repo = currentRepo() ?: return
    if (_state.value.actionBusy) return
    scope.launch {
        _state.update { s -> s.copy(actionBusy = true, runInspector = s.runInspector?.copy(actionBusy = true)) }
        try {
            extApi.rerunFailedJobs(repo.owner.login, repo.name, runId)
            onSnackbar("Triggered re-run of failed jobs")
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { it.copy(runInspector = null) }
            onRefreshReleasesAndCi()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s -> s.copy(runInspector = s.runInspector?.copy(actionBusy = false)) }
            onSnackbar("Re-run failed jobs error: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

internal fun GitHubHubController.updateReleaseImpl(
    releaseId: Long,
    tagName: String,
    title: String,
    notes: String,
    draft: Boolean,
    prerelease: Boolean,
) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.updateRelease(
                owner = repo.owner.login,
                repo = repo.name,
                releaseId = releaseId,
                request = UpdateReleaseRequest(
                    name = title.trim().ifBlank { tagName },
                    body = notes.trim(),
                    draft = draft,
                    prerelease = prerelease,
                ),
            )
            onSnackbar("Updated release $tagName")
            if (isStillCurrentRepo(repo)) onRefreshReleasesAndCi()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Update release failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

internal fun GitHubHubController.deleteTagImpl(tagName: String) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.deleteTag(repo.owner.login, repo.name, tagName)
            onSnackbar("Deleted Git tag $tagName")
            if (isStillCurrentRepo(repo)) onRefreshReleasesAndCi()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Delete tag failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

internal fun GitHubHubController.updatePullRequestBranchImpl(number: Int, expectedHeadSha: String?) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = true)) }
        try {
            val res = extApi.updatePullRequestBranch(repo.owner.login, repo.name, number, expectedHeadSha)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = false)) }
            onSnackbar(res.message.ifBlank { "Updated PR #$number branch with base" })
            refreshPullRequests()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = false)) }
            onSnackbar("Update branch failed: ${e.message}")
        }
    }
}

internal fun GitHubHubController.editPullRequestImpl(number: Int, title: String, body: String) {
    val repo = currentRepo() ?: return
    val cleanTitle = title.trim()
    if (cleanTitle.isBlank()) return
    scope.launch {
        _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = true)) }
        try {
            val updated = extApi.editPullRequest(repo.owner.login, repo.name, number, cleanTitle, body)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s ->
                val cur = s.selectedPrDetail
                val nextDetail = if (cur?.pr?.number == number) cur.copy(pr = updated, actionBusy = false) else cur
                s.copy(
                    selectedPrDetail = nextDetail,
                    pullRequests = s.pullRequests.map { if (it.number == number) updated else it },
                )
            }
            onSnackbar("Updated PR #$number")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = false)) }
            onSnackbar("Edit PR failed: ${e.message}")
        }
    }
}

internal fun GitHubHubController.editIssueImpl(number: Int, title: String, body: String) {
    val repo = currentRepo() ?: return
    val cleanTitle = title.trim()
    if (cleanTitle.isBlank()) return
    scope.launch {
        _state.update { s -> s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(actionBusy = true)) }
        try {
            val updated = extApi.editIssue(repo.owner.login, repo.name, number, cleanTitle, body)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s ->
                val cur = s.selectedIssueDetail
                val nextDetail = if (cur?.issue?.number == number) cur.copy(issue = updated, actionBusy = false) else cur
                s.copy(
                    selectedIssueDetail = nextDetail,
                    issues = s.issues.map { if (it.number == number) updated else it },
                )
            }
            onSnackbar("Updated issue #$number")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s -> s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(actionBusy = false)) }
            onSnackbar("Edit issue failed: ${e.message}")
        }
    }
}

internal fun GitHubHubController.toggleIssueSelfAssignImpl(
    number: Int,
    userLogin: String,
    currentlyAssigned: Boolean,
) {
    val repo = currentRepo() ?: return
    val cleanLogin = userLogin.trim()
    if (cleanLogin.isBlank()) return
    scope.launch {
        _state.update { s -> s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(actionBusy = true)) }
        try {
            val updated = if (currentlyAssigned) {
                extApi.removeIssueAssignees(repo.owner.login, repo.name, number, listOf(cleanLogin))
            } else {
                extApi.addIssueAssignees(repo.owner.login, repo.name, number, listOf(cleanLogin))
            }
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s ->
                val cur = s.selectedIssueDetail
                val nextDetail = if (cur?.issue?.number == number) cur.copy(issue = updated, actionBusy = false) else cur
                s.copy(
                    selectedIssueDetail = nextDetail,
                    issues = s.issues.map { if (it.number == number) updated else it },
                )
            }
            onSnackbar(if (currentlyAssigned) "Unassigned @$cleanLogin from #$number" else "Assigned @$cleanLogin to #$number")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s -> s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(actionBusy = false)) }
            onSnackbar("Assignee update failed: ${e.message}")
        }
    }
}
