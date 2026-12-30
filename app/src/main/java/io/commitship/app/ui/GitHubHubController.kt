package io.commitship.app.ui

import io.commitship.core.github.CreateRepoRequest
import io.commitship.core.github.UpdateRepoRequest
import io.commitship.core.github.GitHubApiClient
import io.commitship.core.github.GitHubExtendedApi
import io.commitship.core.github.GitHubIssueItem
import io.commitship.core.github.GitHubPullRequestItem
import io.commitship.core.github.GitHubRepo
import io.commitship.core.github.WorkflowRun
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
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
    private val scope: CoroutineScope,
    private val api: GitHubApiClient,
    private val extApi: GitHubExtendedApi,
    private val currentRepo: () -> GitHubRepo?,
    private val currentBranch: () -> String,
    private val onSnackbar: (String) -> Unit,
    private val onRefreshRepos: () -> Unit,
    private val onRefreshBranchesAndTree: () -> Unit,
    private val onRefreshReleasesAndCi: () -> Unit,
) {
    private val _state = MutableStateFlow(GitHubHubState())
    val state: StateFlow<GitHubHubState> = _state.asStateFlow()

    private fun isStillCurrentRepo(repo: GitHubRepo): Boolean =
        currentRepo()?.fullName == repo.fullName

    fun resetForRepoChange() {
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
        _state.value = GitHubHubState()
    }

    fun setSection(section: HubSection) {
        _state.update { it.copy(activeSection = section) }
        refreshActiveSection()
    }

    fun refreshActiveSection() {
        when (_state.value.activeSection) {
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
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update {
                    it.copy(
                        selectedPrDetail = PullRequestDetailState(
                            pr = pr,
                            loading = false,
                            files = files,
                            comments = comments,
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
                if (!isStillCurrentRepo(repo)) return@launch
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
                if (!isStillCurrentRepo(repo)) return@launch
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
                if (!isStillCurrentRepo(repo)) return@launch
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
                if (!isStillCurrentRepo(repo)) return@launch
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

    // --- Discussions ---

    fun refreshDiscussions() {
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

    fun refreshRepoDetailsAndTeam() {
        val repo = currentRepo() ?: return
        scope.launch {
            _state.update { it.copy(loading = true, collaboratorsMessage = null) }
            try {
                val detail = extApi.getRepoDetails(repo.owner.login, repo.name)
                val starred = runCatching { extApi.isRepoStarred(repo.owner.login, repo.name) }.getOrDefault(false)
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

    fun toggleStar() {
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

    fun forkCurrentRepo() {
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

    fun refreshWorkflows() {
        val repo = currentRepo() ?: return
        scope.launch {
            val list = runCatching { extApi.listWorkflows(repo.owner.login, repo.name) }.getOrDefault(emptyList())
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { it.copy(workflows = list) }
        }
    }

    fun dispatchWorkflow(workflowId: Long, workflowName: String) {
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

    fun openRunInspector(run: WorkflowRun) {
        val repo = currentRepo() ?: return
        _state.update { it.copy(runInspector = WorkflowRunInspectorState(run = run, loading = true)) }
        scope.launch {
            try {
                val jobs = extApi.listRunJobs(repo.owner.login, repo.name, run.id)
                val artifacts = runCatching {
                    extApi.listRunArtifacts(repo.owner.login, repo.name, run.id)
                }.getOrDefault(emptyList())
                if (!isStillCurrentRepo(repo)) return@launch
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

    fun closeRunInspector() {
        _state.update { it.copy(runInspector = null) }
    }

    fun rerunWorkflowRun(runId: Long) {
        val repo = currentRepo() ?: return
        scope.launch {
            _state.update { s -> s.copy(runInspector = s.runInspector?.copy(actionBusy = true)) }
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
            }
        }
    }

    fun cancelWorkflowRun(runId: Long) {
        val repo = currentRepo() ?: return
        scope.launch {
            _state.update { s -> s.copy(runInspector = s.runInspector?.copy(actionBusy = true)) }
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
            }
        }
    }

    fun deleteRelease(releaseId: Long, tagName: String) {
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

    fun openNotifications(open: Boolean) {
        _state.update { it.copy(showNotifications = open) }
        if (open) refreshNotifications()
    }

    fun setShowAllNotifications(showAll: Boolean) {
        _state.update { it.copy(showAllNotifications = showAll) }
        refreshNotifications()
    }

    fun refreshNotifications() {
        val includeRead = _state.value.showAllNotifications
        scope.launch {
            _state.update { it.copy(notificationsLoading = true, notificationsError = null) }
            try {
                val items = extApi.listNotifications(includeRead = includeRead, perPage = 40, page = 1)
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

    fun loadMoreNotifications() {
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

    fun markNotificationRead(threadId: String) {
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

    fun markAllNotificationsRead() {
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

    fun searchCode(query: String) {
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
        if (trimmed.isEmpty()) return
        scope.launch {
            try {
                val res = extApi.searchRepositoryCode(repo.owner.login, repo.name, trimmed)
                if (!isStillCurrentRepo(repo)) return@launch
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
                if (!isStillCurrentRepo(repo)) return@launch
                _state.update {
                    it.copy(
                        codeSearchLoading = false,
                        codeSearchError = "Code search failed: ${e.message}",
                    )
                }
            }
        }
    }

    fun loadRepoLabelsIfNeeded() {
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

    fun addLabel(issueNumber: Int, labelName: String, isPr: Boolean) {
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

    fun removeLabel(issueNumber: Int, labelName: String, isPr: Boolean) {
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

    fun updateRepoMetadata(description: String, homepage: String) {
        val repo = currentRepo() ?: return
        scope.launch {
            _state.update { it.copy(actionBusy = true) }
            try {
                val updated = extApi.updateRepository(
                    owner = repo.owner.login,
                    repo = repo.name,
                    request = UpdateRepoRequest(
                        description = description.trim(),
                        homepage = homepage.trim(),
                    ),
                )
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
}
