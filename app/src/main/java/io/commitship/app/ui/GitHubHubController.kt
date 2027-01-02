package io.commitship.app.ui

import io.commitship.core.github.CreateRepoRequest
import io.commitship.core.github.GitHubApiClient
import io.commitship.core.github.GitHubExtendedApi
import io.commitship.core.github.GitHubIssueItem
import io.commitship.core.github.GitHubPullRequestItem
import io.commitship.core.github.GitHubRepo
import io.commitship.core.github.WorkflowRun
import io.commitship.core.github.listCommitCheckRuns
import io.commitship.core.github.listPullRequestReviewComments
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Modular controller for all Git & GitHub Hub operations (Repositories, Branches/Merges/Compare,
 * Commit Details, Pull Requests, Issues, Discussions, Workflows/Jobs/Artifacts, Notifications,
 * Stars/Forks/Collaborators) without bloating [CommitShipViewModel].
 */
class GitHubHubController(
    internal val scope: CoroutineScope,
    internal val api: GitHubApiClient,
    internal val extApi: GitHubExtendedApi,
    internal val currentRepo: () -> GitHubRepo?,
    internal val currentBranch: () -> String,
    internal val onSnackbar: (String) -> Unit,
    internal val onRefreshRepos: () -> Unit,
    internal val onRefreshBranchesAndTree: () -> Unit,
    internal val onRefreshReleasesAndCi: () -> Unit,
) {
    internal val _state = MutableStateFlow(GitHubHubState())
    val state: StateFlow<GitHubHubState> = _state.asStateFlow()
    internal var codeSearchJob: Job? = null

    internal fun isStillCurrentRepo(repo: GitHubRepo): Boolean =
        currentRepo()?.fullName == repo.fullName

    fun resetForRepoChange() {
        codeSearchJob?.cancel()
        _state.update {
            GitHubHubState(
                activeSection = it.activeSection,
                notifications = it.notifications,
                showAllNotifications = it.showAllNotifications,
                notificationsPage = it.notificationsPage,
                hasMoreNotifications = it.hasMoreNotifications,
                notificationsError = it.notificationsError,
            )
        }
    }

    fun resetAll() {
        codeSearchJob?.cancel()
        _state.value = GitHubHubState()
    }

    fun setSection(section: HubSection) {
        _state.update { it.copy(activeSection = section) }
        refreshActiveSection()
    }

    fun refreshActiveSection() {
        when (_state.value.activeSection) {
            HubSection.ACTIONS_CI -> {
                onRefreshReleasesAndCi()
                refreshWorkflows()
            }
            HubSection.RELEASES_TAGS -> onRefreshReleasesAndCi()
            HubSection.BRANCHES_COMMITS -> onRefreshBranchesAndTree()
            HubSection.PULL_REQUESTS -> refreshPullRequests()
            HubSection.ISSUES -> refreshIssues()
            HubSection.DISCUSSIONS -> refreshDiscussions()
            HubSection.CODE_SEARCH -> Unit
            HubSection.REPO_TEAM -> refreshRepoDetailsAndTeam()
        }
    }

    // --- Create Repository ---

    fun createRepository(name: String, description: String, isPrivate: Boolean, autoInit: Boolean) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            onSnackbar("Repository name cannot be empty")
            return
        }
        scope.launch {
            _state.update { it.copy(actionBusy = true) }
            try {
                val created = extApi.createRepository(
                    CreateRepoRequest(
                        name = cleanName,
                        description = description.trim(),
                        isPrivate = isPrivate,
                        autoInit = autoInit,
                    )
                )
                onSnackbar("Created repository ${created.fullName}")
                onRefreshRepos()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                onSnackbar("Create repo failed: ${e.message}")
            } finally {
                _state.update { it.copy(actionBusy = false) }
            }
        }
    }

    // --- Branches, Merge, Compare & Commit Details ---

    fun createBranch(newBranchName: String, fromBranch: String) {
        val repo = currentRepo() ?: return
        val clean = newBranchName.trim()
        if (clean.isBlank()) return
        scope.launch {
            _state.update { it.copy(actionBusy = true) }
            try {
                val sha = api.getBranchHeadSha(repo.owner.login, repo.name, fromBranch)
                api.createBranchRef(repo.owner.login, repo.name, clean, sha)
                onSnackbar("Created branch $clean from $fromBranch")
                if (isStillCurrentRepo(repo)) onRefreshBranchesAndTree()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                onSnackbar("Create branch failed: ${e.message}")
            } finally {
                _state.update { it.copy(actionBusy = false) }
            }
        }
    }

    fun deleteBranch(branchName: String) {
        val repo = currentRepo() ?: return
        scope.launch {
            _state.update { it.copy(actionBusy = true) }
            try {
                extApi.deleteBranch(repo.owner.login, repo.name, branchName, repo.defaultBranch)
                onSnackbar("Deleted branch $branchName")
                if (isStillCurrentRepo(repo)) onRefreshBranchesAndTree()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                onSnackbar("Delete branch failed: ${e.message}")
            } finally {
                _state.update { it.copy(actionBusy = false) }
            }
        }
    }

    fun mergeBranches(base: String, head: String, message: String) {
        val repo = currentRepo() ?: return
        scope.launch {
            _state.update { it.copy(actionBusy = true) }
            try {
                val res = extApi.mergeBranches(
                    owner = repo.owner.login,
                    repo = repo.name,
                    base = base,
                    head = head,
                    commitMessage = message.trim().ifBlank { null },
                )
                onSnackbar("Merged $head into $base (${res.sha.take(7)})")
                if (isStillCurrentRepo(repo)) onRefreshBranchesAndTree()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                onSnackbar("Merge failed: ${e.message}")
            } finally {
                _state.update { it.copy(actionBusy = false) }
            }
        }
    }

    fun compareBranches(base: String, head: String) {
        val repo = currentRepo() ?: return
        scope.launch {
            _state.update { it.copy(loading = true, compareBase = base, compareHead = head) }
            try {
                val result = extApi.compareBranches(repo.owner.login, repo.name, base, head)
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update { it.copy(loading = false, compareResult = result) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update { it.copy(loading = false) }
                onSnackbar("Compare failed: ${e.message}")
            }
        }
    }

    fun clearCompare() {
        _state.update { it.copy(compareResult = null, compareBase = null, compareHead = null) }
    }

    fun openCommitDetail(sha: String) {
        val repo = currentRepo() ?: return
        scope.launch {
            _state.update { it.copy(commitDetailLoading = true, commitDetail = null) }
            try {
                val detail = extApi.getCommitDetail(repo.owner.login, repo.name, sha)
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update { it.copy(commitDetailLoading = false, commitDetail = detail) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update { it.copy(commitDetailLoading = false) }
                onSnackbar("Commit details failed: ${e.message}")
            }
        }
    }

    fun closeCommitDetail() {
        _state.update { it.copy(commitDetail = null, commitDetailLoading = false) }
    }

    // --- Pull Requests ---

    fun setPrFilter(filterState: String) {
        _state.update { it.copy(prFilterState = filterState) }
        refreshPullRequests()
    }

    fun refreshPullRequests() {
        val repo = currentRepo() ?: return
        val filter = _state.value.prFilterState
        scope.launch {
            _state.update { it.copy(loading = true) }
            try {
                val prs = extApi.listPullRequests(repo.owner.login, repo.name, state = filter, perPage = 40, page = 1)
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update {
                    it.copy(
                        loading = false,
                        pullRequests = prs,
                        prPage = 1,
                        hasMorePrs = prs.size >= 40,
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update { it.copy(loading = false) }
                onSnackbar("Pull requests error: ${e.message}")
            }
        }
    }

    fun loadMorePullRequests() {
        val repo = currentRepo() ?: return
        val snap = _state.value
        if (snap.loading || !snap.hasMorePrs) return
        val nextPage = snap.prPage + 1
        val filter = snap.prFilterState
        scope.launch {
            _state.update { it.copy(loading = true) }
            try {
                val more = extApi.listPullRequests(repo.owner.login, repo.name, state = filter, perPage = 40, page = nextPage)
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update { cur ->
                    val existingNums = cur.pullRequests.mapTo(hashSetOf()) { it.number }
                    val merged = cur.pullRequests + more.filter { it.number !in existingNums }
                    cur.copy(
                        loading = false,
                        pullRequests = merged,
                        prPage = nextPage,
                        hasMorePrs = more.size >= 40,
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update { it.copy(loading = false) }
                onSnackbar("Load more PRs error: ${e.message}")
            }
        }
    }

    fun createPullRequest(title: String, body: String, head: String, base: String) {
        val repo = currentRepo() ?: return
        scope.launch {
            _state.update { it.copy(actionBusy = true) }
            try {
                val created = api.createPullRequest(
                    owner = repo.owner.login,
                    repo = repo.name,
                    title = title.trim(),
                    body = body.trim(),
                    head = head.trim(),
                    base = base.trim(),
                )
                onSnackbar("Opened PR #${created.number}")
                if (isStillCurrentRepo(repo)) refreshPullRequests()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                onSnackbar("Create PR failed: ${e.message}")
            } finally {
                _state.update { it.copy(actionBusy = false) }
            }
        }
    }

    fun openPullRequestDetail(pr: GitHubPullRequestItem) {
        val repo = currentRepo() ?: return
        loadRepoLabelsIfNeeded()
        _state.update { it.copy(selectedPrDetail = PullRequestDetailState(pr = pr, loading = true)) }
        scope.launch {
            try {
                val files = extApi.getPullRequestFiles(repo.owner.login, repo.name, pr.number)
                val comments = extApi.listIssueComments(repo.owner.login, repo.name, pr.number)
                val checkRuns = if (pr.head.sha.isNotBlank()) {
                    try {
                        extApi.listCommitCheckRuns(repo.owner.login, repo.name, pr.head.sha)
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        emptyList()
                    }
                } else emptyList()
                val reviewComments = try {
                    extApi.listPullRequestReviewComments(repo.owner.login, repo.name, pr.number)
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    emptyList()
                }
                if (!isStillCurrentRepo(repo) || _state.value.selectedPrDetail?.pr?.number != pr.number) return@launch
                _state.update {
                    it.copy(
                        selectedPrDetail = PullRequestDetailState(
                            pr = pr,
                            loading = false,
                            files = files,
                            comments = comments,
                            checkRuns = checkRuns,
                            reviewComments = reviewComments,
                        )
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update { s ->
                    s.copy(selectedPrDetail = s.selectedPrDetail?.copy(loading = false))
                }
                onSnackbar("PR details error: ${e.message}")
            }
        }
    }

    fun closePullRequestDetail() {
        _state.update { it.copy(selectedPrDetail = null) }
    }

    fun commentOnPullRequest(number: Int, body: String) {
        val repo = currentRepo() ?: return
        val clean = body.trim()
        if (clean.isBlank()) return
        scope.launch {
            _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = true)) }
            try {
                extApi.createIssueComment(repo.owner.login, repo.name, number, clean)
                val updatedComments = extApi.listIssueComments(repo.owner.login, repo.name, number)
                if (!isStillCurrentRepo(repo) || _state.value.selectedPrDetail?.pr?.number != number) return@launch
                _state.update { s ->
                    s.copy(selectedPrDetail = s.selectedPrDetail?.copy(comments = updatedComments, actionBusy = false))
                }
                onSnackbar("Comment posted on PR #$number")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = false)) }
                onSnackbar("Comment failed: ${e.message}")
            }
        }
    }

    fun submitPullRequestReview(number: Int, event: String, body: String) {
        val repo = currentRepo() ?: return
        scope.launch {
            _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = true)) }
            try {
                extApi.createPullRequestReview(repo.owner.login, repo.name, number, event, body.trim())
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = false)) }
                onSnackbar("Submitted $event review on PR #$number")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = false)) }
                onSnackbar("Review failed: ${e.message}")
            }
        }
    }

    fun mergePullRequest(number: Int, method: String, commitTitle: String?) {
        val repo = currentRepo() ?: return
        scope.launch {
            _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = true)) }
            try {
                val res = extApi.mergePullRequest(
                    owner = repo.owner.login,
                    repo = repo.name,
                    number = number,
                    mergeMethod = method,
                    commitTitle = commitTitle?.trim()?.ifBlank { null },
                )
                onSnackbar(res.message.ifBlank { "Merged PR #$number ($method)" })
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update { it.copy(selectedPrDetail = null) }
                refreshPullRequests()
                onRefreshBranchesAndTree()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = false)) }
                onSnackbar("Merge PR failed: ${e.message}")
            }
        }
    }

    fun updatePullRequestState(number: Int, newState: String) {
        val repo = currentRepo() ?: return
        scope.launch {
            _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = true)) }
            try {
                val updated = extApi.updatePullRequestState(repo.owner.login, repo.name, number, newState)
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update { s ->
                    s.copy(selectedPrDetail = s.selectedPrDetail?.copy(pr = updated, actionBusy = false))
                }
                onSnackbar("PR #$number marked $newState")
                refreshPullRequests()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = false)) }
                onSnackbar("Update PR failed: ${e.message}")
            }
        }
    }

    // --- Issues ---

    fun setIssueFilter(filterState: String) {
        _state.update { it.copy(issueFilterState = filterState) }
        refreshIssues()
    }

    fun refreshIssues() {
        val repo = currentRepo() ?: return
        val filter = _state.value.issueFilterState
        scope.launch {
            _state.update { it.copy(loading = true) }
            try {
                val items = extApi.listIssues(repo.owner.login, repo.name, state = filter, perPage = 40, page = 1)
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update {
                    it.copy(
                        loading = false,
                        issues = items,
                        issuePage = 1,
                        hasMoreIssues = items.size >= 20,
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update { it.copy(loading = false) }
                onSnackbar("Issues error: ${e.message}")
            }
        }
    }

    fun loadMoreIssues() {
        val repo = currentRepo() ?: return
        val snap = _state.value
        if (snap.loading || !snap.hasMoreIssues) return
        val nextPage = snap.issuePage + 1
        val filter = snap.issueFilterState
        scope.launch {
            _state.update { it.copy(loading = true) }
            try {
                val more = extApi.listIssues(repo.owner.login, repo.name, state = filter, perPage = 40, page = nextPage)
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update { cur ->
                    val existingNums = cur.issues.mapTo(hashSetOf()) { it.number }
                    val merged = cur.issues + more.filter { it.number !in existingNums }
                    cur.copy(
                        loading = false,
                        issues = merged,
                        issuePage = nextPage,
                        hasMoreIssues = more.size >= 20,
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update { it.copy(loading = false) }
                onSnackbar("Load more issues error: ${e.message}")
            }
        }
    }

    fun createIssue(title: String, body: String, rawLabels: String) {
        val repo = currentRepo() ?: return
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return
        val labels = rawLabels.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        scope.launch {
            _state.update { it.copy(actionBusy = true) }
            try {
                val created = extApi.createIssue(repo.owner.login, repo.name, cleanTitle, body.trim(), labels)
                onSnackbar("Created issue #${created.number}")
                if (isStillCurrentRepo(repo)) refreshIssues()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                onSnackbar("Create issue failed: ${e.message}")
            } finally {
                _state.update { it.copy(actionBusy = false) }
            }
        }
    }

    fun openIssueDetail(issue: GitHubIssueItem) {
        val repo = currentRepo() ?: return
        loadRepoLabelsIfNeeded()
        _state.update { it.copy(selectedIssueDetail = IssueDetailState(issue = issue, loading = true)) }
        scope.launch {
            try {
                val comments = extApi.listIssueComments(repo.owner.login, repo.name, issue.number)
                if (!isStillCurrentRepo(repo) || _state.value.selectedIssueDetail?.issue?.number != issue.number) return@launch
                _state.update {
                    it.copy(
                        selectedIssueDetail = IssueDetailState(
                            issue = issue,
                            loading = false,
                            comments = comments,
                        )
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update { s -> s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(loading = false)) }
                onSnackbar("Issue comments error: ${e.message}")
            }
        }
    }

    fun closeIssueDetail() {
        _state.update { it.copy(selectedIssueDetail = null) }
    }

    fun commentOnIssue(number: Int, body: String) {
        val repo = currentRepo() ?: return
        val clean = body.trim()
        if (clean.isBlank()) return
        scope.launch {
            _state.update { s -> s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(actionBusy = true)) }
            try {
                extApi.createIssueComment(repo.owner.login, repo.name, number, clean)
                val updated = extApi.listIssueComments(repo.owner.login, repo.name, number)
                if (!isStillCurrentRepo(repo) || _state.value.selectedIssueDetail?.issue?.number != number) return@launch
                _state.update { s ->
                    s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(comments = updated, actionBusy = false))
                }
                onSnackbar("Comment posted on issue #$number")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update { s -> s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(actionBusy = false)) }
                onSnackbar("Comment failed: ${e.message}")
            }
        }
    }

    fun updateIssueState(number: Int, newState: String) {
        val repo = currentRepo() ?: return
        scope.launch {
            _state.update { s -> s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(actionBusy = true)) }
            try {
                val updated = extApi.updateIssueState(repo.owner.login, repo.name, number, newState)
                if (!isStillCurrentRepo(repo) || _state.value.selectedIssueDetail?.issue?.number != number) return@launch
                _state.update { s ->
                    s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(issue = updated, actionBusy = false))
                }
                onSnackbar("Issue #$number marked $newState")
                refreshIssues()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update { s -> s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(actionBusy = false)) }
                onSnackbar("Update issue failed: ${e.message}")
            }
        }
    }


    // --- Secondary Hub Actions (delegated to GitHubHubSecondaryActions.kt) ---
    fun refreshDiscussions() = refreshDiscussionsImpl()
    fun refreshRepoDetailsAndTeam() = refreshRepoDetailsAndTeamImpl()
    fun toggleStar() = toggleStarImpl()
    fun toggleWatch() = toggleWatchImpl()
    fun forkCurrentRepo() = forkCurrentRepoImpl()
    fun refreshWorkflows() = refreshWorkflowsImpl()
    fun dispatchWorkflow(workflowId: Long, workflowName: String) = dispatchWorkflowImpl(workflowId, workflowName)
    fun openRunInspector(run: WorkflowRun) = openRunInspectorImpl(run)
    fun closeRunInspector() = closeRunInspectorImpl()
    fun rerunWorkflowRun(runId: Long) = rerunWorkflowRunImpl(runId)
    fun rerunFailedJobs(runId: Long) = rerunFailedJobsImpl(runId)
    fun cancelWorkflowRun(runId: Long) = cancelWorkflowRunImpl(runId)
    fun updateRelease(
        releaseId: Long,
        tagName: String,
        title: String,
        notes: String,
        draft: Boolean,
        prerelease: Boolean,
    ) = updateReleaseImpl(releaseId, tagName, title, notes, draft, prerelease)
    fun deleteRelease(releaseId: Long, tagName: String) = deleteReleaseImpl(releaseId, tagName)
    fun deleteTag(tagName: String) = deleteTagImpl(tagName)
    fun updatePullRequestBranch(number: Int, expectedHeadSha: String?) = updatePullRequestBranchImpl(number, expectedHeadSha)
    fun editPullRequest(number: Int, title: String, body: String) = editPullRequestImpl(number, title, body)
    fun editIssue(number: Int, title: String, body: String) = editIssueImpl(number, title, body)
    fun toggleIssueSelfAssign(number: Int, userLogin: String, currentlyAssigned: Boolean) =
        toggleIssueSelfAssignImpl(number, userLogin, currentlyAssigned)
    fun openNotifications(open: Boolean) = openNotificationsImpl(open)
    fun setShowAllNotifications(showAll: Boolean) = setShowAllNotificationsImpl(showAll)
    fun refreshNotifications() = refreshNotificationsImpl()
    fun loadMoreNotifications() = loadMoreNotificationsImpl()
    fun markNotificationRead(threadId: String) = markNotificationReadImpl(threadId)
    fun markAllNotificationsRead() = markAllNotificationsReadImpl()
    fun searchCode(query: String) = searchCodeImpl(query)
    fun loadRepoLabelsIfNeeded() = loadRepoLabelsIfNeededImpl()
    fun addLabel(issueNumber: Int, labelName: String, isPr: Boolean) = addLabelImpl(issueNumber, labelName, isPr)
    fun removeLabel(issueNumber: Int, labelName: String, isPr: Boolean) = removeLabelImpl(issueNumber, labelName, isPr)
    fun updateRepoMetadata(description: String, homepage: String, rawTopics: String? = null) =
        updateRepoMetadataImpl(description, homepage, rawTopics)
}
