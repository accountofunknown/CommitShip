package io.commitship.app.ui

import io.commitship.core.github.addDiscussionComment
import io.commitship.core.github.createDiscussion
import io.commitship.core.github.createPullRequestReviewComment
import io.commitship.core.github.dismissCodeScanningAlert
import io.commitship.core.github.dismissDependabotAlert
import io.commitship.core.github.forkGist
import io.commitship.core.github.getFileBlame
import io.commitship.core.github.getRepoDiscussionMeta
import io.commitship.core.github.listBlockedUsers
import io.commitship.core.github.listFileCommits
import io.commitship.core.github.listRepoProjectsV2
import io.commitship.core.github.setIssuePinned
import io.commitship.core.github.setUserBlocked
import io.commitship.core.github.updateGist
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// --- Discussions Write, PR Inline Comment, Issue Pin, Projects v2, Alert Dismissal, File History/Blame, Gist Edit/Fork, User Block ---

fun GitHubHubController.loadDiscussionMeta() {
    val repo = currentRepo() ?: return
    scope.launch {
        try {
            val meta = extApi.getRepoDiscussionMeta(repo.owner.login, repo.name)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update {
                it.copy(
                    discussionRepoId = meta.repositoryId,
                    discussionCategories = meta.categories,
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Discussion categories unavailable: ${e.message}")
        }
    }
}

fun GitHubHubController.createRepoDiscussion(categoryId: String, title: String, body: String) {
    val repo = currentRepo() ?: return
    val repoId = _state.value.discussionRepoId
    if (repoId.isBlank() || categoryId.isBlank()) {
        onSnackbar("Load discussion categories first")
        return
    }
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.createDiscussion(repoId, categoryId, title, body)
            onSnackbar("Discussion created")
            if (isStillCurrentRepo(repo)) refreshDiscussions()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Create discussion failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.replyToDiscussion(discussionId: String, body: String) {
    val repo = currentRepo() ?: return
    if (discussionId.isBlank() || body.isBlank()) return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.addDiscussionComment(discussionId, body)
            onSnackbar("Reply posted")
            if (isStillCurrentRepo(repo)) refreshDiscussions()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Reply failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.postPrInlineComment(prNumber: Int, commitSha: String, path: String, line: Int, body: String) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = true)) }
        try {
            val created = extApi.createPullRequestReviewComment(
                owner = repo.owner.login,
                repo = repo.name,
                pullNumber = prNumber,
                commitId = commitSha,
                path = path,
                line = line,
                body = body,
            )
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s ->
                s.copy(
                    selectedPrDetail = s.selectedPrDetail?.let { d ->
                        d.copy(actionBusy = false, reviewComments = d.reviewComments + created)
                    }
                )
            }
            onSnackbar("Posted inline comment on $path:$line")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = false)) }
            onSnackbar("Inline comment failed: ${e.message}")
        }
    }
}

fun GitHubHubController.pinOrUnpinIssue(issueNodeId: String, pin: Boolean) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { s -> s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(actionBusy = true)) }
        try {
            extApi.setIssuePinned(issueNodeId, pin)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s -> s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(actionBusy = false)) }
            onSnackbar(if (pin) "Pinned issue to repository" else "Unpinned issue")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s -> s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(actionBusy = false)) }
            onSnackbar("Pin action failed: ${e.message}")
        }
    }
}

fun GitHubHubController.refreshProjectsV2() {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(projectsV2Loading = true) }
        try {
            val list = extApi.listRepoProjectsV2(repo.owner.login, repo.name)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { it.copy(projectsV2 = list, projectsV2Loading = false) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { it.copy(projectsV2Loading = false) }
            onSnackbar("Projects v2 load failed: ${e.message}")
        }
    }
}

fun GitHubHubController.dismissDependabotAlertById(alertNumber: Int) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.dismissDependabotAlert(repo.owner.login, repo.name, alertNumber)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s ->
                s.copy(dependabotAlerts = s.dependabotAlerts.filterNot { it.number == alertNumber })
            }
            onSnackbar("Dismissed Dependabot alert #$alertNumber")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Dismiss failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.dismissCodeScanningAlertById(alertNumber: Int) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.dismissCodeScanningAlert(repo.owner.login, repo.name, alertNumber)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s ->
                s.copy(codeScanningAlerts = s.codeScanningAlerts.filterNot { it.number == alertNumber })
            }
            onSnackbar("Dismissed Code Scanning alert #$alertNumber")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Dismiss failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.loadFileHistoryAndBlame(path: String) {
    val repo = currentRepo() ?: return
    val cleanPath = path.trim().removePrefix("/")
    if (cleanPath.isBlank()) return
    val branch = currentBranch()
    scope.launch {
        _state.update { it.copy(fileHistoryPath = cleanPath, fileHistoryLoading = true) }
        try {
            val commits = extApi.listFileCommits(repo.owner.login, repo.name, cleanPath, branch)
            val blame = try {
                extApi.getFileBlame(repo.owner.login, repo.name, branch, cleanPath)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                emptyList()
            }
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update {
                it.copy(
                    fileHistoryPath = cleanPath,
                    fileHistoryCommits = commits,
                    fileBlameRanges = blame,
                    fileHistoryLoading = false,
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { it.copy(fileHistoryLoading = false) }
            onSnackbar("File history failed: ${e.message}")
        }
    }
}

fun GitHubHubController.editExistingGist(gistId: String, filename: String, content: String, description: String) {
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            val updated = extApi.updateGist(gistId, filename, content, description)
            _state.update { it.copy(selectedGistDetail = updated) }
            onSnackbar("Updated gist '$filename'")
            refreshGists()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Update gist failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.forkExistingGist(gistId: String) {
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.forkGist(gistId)
            onSnackbar("Forked gist")
            refreshGists()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Fork gist failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.refreshBlockedUsers() {
    scope.launch {
        try {
            val list = extApi.listBlockedUsers()
            _state.update { it.copy(blockedUsers = list) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }
    }
}

fun GitHubHubController.toggleBlockUser(username: String, block: Boolean) {
    val clean = username.trim().removePrefix("@")
    if (clean.isBlank()) return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.setUserBlocked(clean, block)
            onSnackbar(if (block) "Blocked @$clean" else "Unblocked @$clean")
            refreshBlockedUsers()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Block action failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}
