package io.commitship.app.ui

import io.commitship.core.github.changeMyUserStatus
import io.commitship.core.github.closeDiscussion
import io.commitship.core.github.deleteActionsCache
import io.commitship.core.github.listActionsCaches
import io.commitship.core.github.listActionsRunners
import io.commitship.core.github.listPendingDeployments
import io.commitship.core.github.listPrReviewThreads
import io.commitship.core.github.listRepoRulesets
import io.commitship.core.github.listSecretScanningAlerts
import io.commitship.core.github.muteNotificationThread
import io.commitship.core.github.reviewPendingDeployment
import io.commitship.core.github.setDiscussionLocked
import io.commitship.core.github.setPrReviewThreadResolved
import io.commitship.core.github.upvoteDiscussion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// --- Actions Caches/Runners/Deployments, PR Threads, Secret Scanning & Rulesets, Notification Mute, User Status, Discussion Moderation ---

fun GitHubHubController.refreshActionsInfraAndPending(waitingRunId: Long?) {
    val repo = currentRepo() ?: return
    scope.launch {
        val caches = try {
            extApi.listActionsCaches(repo.owner.login, repo.name)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            emptyList()
        }
        val runners = try {
            extApi.listActionsRunners(repo.owner.login, repo.name)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            emptyList()
        }
        val pending = if (waitingRunId != null) {
            try {
                extApi.listPendingDeployments(repo.owner.login, repo.name, waitingRunId)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                emptyList()
            }
        } else {
            emptyList()
        }
        if (!isStillCurrentRepo(repo)) return@launch
        _state.update {
            it.copy(
                actionsCaches = caches,
                actionsRunners = runners,
                pendingDeploymentRunId = waitingRunId,
                pendingDeployments = pending,
            )
        }
    }
}

fun GitHubHubController.deleteActionsCacheById(cacheId: Long) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.deleteActionsCache(repo.owner.login, repo.name, cacheId)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s -> s.copy(actionsCaches = s.actionsCaches.filterNot { it.id == cacheId }) }
            onSnackbar("Deleted Actions cache #$cacheId")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Delete cache failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.reviewPendingDeploymentAction(runId: Long, environmentId: Long, approve: Boolean) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.reviewPendingDeployment(repo.owner.login, repo.name, runId, listOf(environmentId), approve)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s ->
                s.copy(pendingDeployments = s.pendingDeployments.filterNot { it.environment.id == environmentId })
            }
            onSnackbar(if (approve) "Deployment approved" else "Deployment rejected")
            onRefreshReleasesAndCi()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Deployment review failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.loadPrReviewThreads(prNumber: Int) {
    val repo = currentRepo() ?: return
    scope.launch {
        try {
            val threads = extApi.listPrReviewThreads(repo.owner.login, repo.name, prNumber)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { it.copy(prReviewThreads = threads) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }
    }
}

fun GitHubHubController.togglePrReviewThreadResolved(threadId: String, currentlyResolved: Boolean) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = true)) }
        try {
            extApi.setPrReviewThreadResolved(threadId, resolve = !currentlyResolved)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s ->
                s.copy(
                    selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = false),
                    prReviewThreads = s.prReviewThreads.map { t ->
                        if (t.id == threadId) t.copy(isResolved = !currentlyResolved) else t
                    },
                )
            }
            onSnackbar(if (!currentlyResolved) "Resolved review thread" else "Reopened review thread")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = false)) }
            onSnackbar("Thread update failed: ${e.message}")
        }
    }
}

fun GitHubHubController.refreshSecurityExtras() {
    val repo = currentRepo() ?: return
    scope.launch {
        val secrets = try {
            extApi.listSecretScanningAlerts(repo.owner.login, repo.name)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            emptyList()
        }
        val rulesets = try {
            extApi.listRepoRulesets(repo.owner.login, repo.name)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            emptyList()
        }
        if (!isStillCurrentRepo(repo)) return@launch
        _state.update { it.copy(secretScanningAlerts = secrets, repoRulesets = rulesets) }
    }
}

fun GitHubHubController.muteNotification(threadId: String) {
    scope.launch {
        try {
            extApi.muteNotificationThread(threadId)
            _state.update { s -> s.copy(notifications = s.notifications.filterNot { it.id == threadId }) }
            onSnackbar("Muted & unsubscribed from thread")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Mute failed: ${e.message}")
        }
    }
}

fun GitHubHubController.updateMyUserStatus(emoji: String, message: String, busy: Boolean) {
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.changeMyUserStatus(emoji, message, busy)
            onSnackbar("Updated GitHub status")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Status update failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.upvoteRepoDiscussion(discussionId: String) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.upvoteDiscussion(discussionId)
            onSnackbar("Upvoted discussion")
            if (isStillCurrentRepo(repo)) refreshDiscussions()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Upvote failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.lockRepoDiscussion(discussionId: String, lock: Boolean) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.setDiscussionLocked(discussionId, lock)
            onSnackbar(if (lock) "Locked discussion" else "Unlocked discussion")
            if (isStillCurrentRepo(repo)) refreshDiscussions()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Lock action failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.closeRepoDiscussion(discussionId: String) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.closeDiscussion(discussionId)
            onSnackbar("Closed discussion as resolved")
            if (isStillCurrentRepo(repo)) refreshDiscussions()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Close discussion failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}
