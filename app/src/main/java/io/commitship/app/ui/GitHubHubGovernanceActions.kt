package io.commitship.app.ui

import io.commitship.core.github.buildIssueBranchName
import io.commitship.core.github.controlCodespace
import io.commitship.core.github.deleteWorkflowRun
import io.commitship.core.github.getRepoSbom
import io.commitship.core.github.listUserCodespaces
import io.commitship.core.github.listUserGpgKeys
import io.commitship.core.github.listUserSshKeys
import io.commitship.core.github.setIssueLocked
import io.commitship.core.github.setPullRequestAutoMerge
import io.commitship.core.github.setPullRequestDraftState
import io.commitship.core.github.setWorkflowEnabled
import io.commitship.core.github.updateAuthenticatedProfile
import io.commitship.core.github.updateRepoAdminFlags
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// --- PR Draft/Auto-Merge, Issue Lock & Branch, Workflow Admin, Repo Admin/SBOM, Profile/Keys/Codespaces ---

fun GitHubHubController.togglePrDraft(prNumber: Int, nodeId: String, convertToDraft: Boolean) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = true)) }
        try {
            extApi.setPullRequestDraftState(nodeId, convertToDraft)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s ->
                s.copy(
                    selectedPrDetail = s.selectedPrDetail?.let { d ->
                        d.copy(actionBusy = false, pr = d.pr.copy(draft = convertToDraft))
                    },
                    pullRequests = s.pullRequests.map { pr ->
                        if (pr.number == prNumber) pr.copy(draft = convertToDraft) else pr
                    },
                )
            }
            onSnackbar(if (convertToDraft) "Converted PR #$prNumber to Draft" else "Marked PR #$prNumber Ready for Review")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = false)) }
            onSnackbar("Draft toggle failed: ${e.message}")
        }
    }
}

fun GitHubHubController.togglePrAutoMerge(nodeId: String, enable: Boolean, mergeMethod: String) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = true)) }
        try {
            extApi.setPullRequestAutoMerge(nodeId, enable, mergeMethod)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = false)) }
            onSnackbar(if (enable) "Auto-merge enabled ($mergeMethod)" else "Auto-merge disabled")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = false)) }
            onSnackbar("Auto-merge failed: ${e.message}")
        }
    }
}

fun GitHubHubController.toggleIssueLock(issueNumber: Int, currentlyLocked: Boolean) {
    val repo = currentRepo() ?: return
    val nextLock = !currentlyLocked
    scope.launch {
        _state.update { s -> s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(actionBusy = true)) }
        try {
            extApi.setIssueLocked(repo.owner.login, repo.name, issueNumber, lock = nextLock)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s ->
                s.copy(
                    selectedIssueDetail = s.selectedIssueDetail?.let { d ->
                        d.copy(actionBusy = false, issue = d.issue.copy(locked = nextLock))
                    },
                    issues = s.issues.map { item ->
                        if (item.number == issueNumber) item.copy(locked = nextLock) else item
                    },
                )
            }
            onSnackbar(if (nextLock) "Locked issue #$issueNumber" else "Unlocked issue #$issueNumber")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s -> s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(actionBusy = false)) }
            onSnackbar("Lock toggle failed: ${e.message}")
        }
    }
}

fun GitHubHubController.createBranchFromIssue(issueNumber: Int, title: String) {
    val repo = currentRepo() ?: return
    val branchName = buildIssueBranchName(issueNumber, title)
    scope.launch {
        _state.update { s -> s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(actionBusy = true)) }
        try {
            val sha = api.getBranchHeadSha(repo.owner.login, repo.name, repo.defaultBranch)
            api.createBranchRef(repo.owner.login, repo.name, branchName, sha)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s -> s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(actionBusy = false)) }
            onSnackbar("Created branch '$branchName' from ${repo.defaultBranch}")
            onRefreshBranchesAndTree()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s -> s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(actionBusy = false)) }
            onSnackbar("Create branch failed: ${e.message}")
        }
    }
}

fun GitHubHubController.toggleWorkflowEnabled(workflowId: Long, workflowName: String, currentlyActive: Boolean) {
    val repo = currentRepo() ?: return
    val nextEnabled = !currentlyActive
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.setWorkflowEnabled(repo.owner.login, repo.name, workflowId, nextEnabled)
            onSnackbar(if (nextEnabled) "Enabled '$workflowName'" else "Disabled '$workflowName'")
            if (isStillCurrentRepo(repo)) refreshWorkflows()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Workflow toggle failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.deleteWorkflowRunById(runId: Long) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.deleteWorkflowRun(repo.owner.login, repo.name, runId)
            onSnackbar("Deleted workflow run #$runId")
            if (isStillCurrentRepo(repo)) onRefreshReleasesAndCi()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Delete run failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.setRepoVisibility(makePrivate: Boolean) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            val updated = extApi.updateRepoAdminFlags(repo.owner.login, repo.name, isPrivate = makePrivate)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { it.copy(repoDetail = updated) }
            onSnackbar("Repository is now ${if (makePrivate) "Private" else "Public"}")
            onRefreshRepos()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Visibility change failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.archiveCurrentRepo() {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            val updated = extApi.updateRepoAdminFlags(repo.owner.login, repo.name, archived = true)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { it.copy(repoDetail = updated) }
            onSnackbar("Archived ${repo.fullName}")
            onRefreshRepos()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Archive failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.loadRepoSbom() {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(sbomLoading = true) }
        try {
            val res = extApi.getRepoSbom(repo.owner.login, repo.name)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { it.copy(sbomDocument = res.sbom, sbomLoading = false) }
            onSnackbar("Loaded SBOM (${res.sbom?.packages?.size ?: 0} packages)")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { it.copy(sbomLoading = false) }
            onSnackbar("SBOM unavailable: ${e.message}")
        }
    }
}

fun GitHubHubController.updateMyProfile(name: String, bio: String, company: String, location: String, blog: String) {
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.updateAuthenticatedProfile(
                name = name,
                bio = bio,
                company = company,
                location = location,
                blog = blog,
            )
            onSnackbar("Profile updated on GitHub")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Profile update failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.refreshKeysAndCodespaces() {
    scope.launch {
        _state.update { it.copy(accountExtrasLoading = true) }
        try {
            val ssh = try {
                extApi.listUserSshKeys()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                emptyList()
            }
            val gpg = try {
                extApi.listUserGpgKeys()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                emptyList()
            }
            val spaces = try {
                extApi.listUserCodespaces()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                emptyList()
            }
            _state.update {
                it.copy(
                    sshKeys = ssh,
                    gpgKeys = gpg,
                    codespaces = spaces,
                    accountExtrasLoading = false,
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _state.update { it.copy(accountExtrasLoading = false) }
            onSnackbar("Account extras failed: ${e.message}")
        }
    }
}

fun GitHubHubController.toggleCodespace(codespaceName: String, start: Boolean) {
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.controlCodespace(codespaceName, start)
            onSnackbar(if (start) "Starting codespace $codespaceName" else "Stopping codespace $codespaceName")
            refreshKeysAndCodespaces()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Codespace action failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}
