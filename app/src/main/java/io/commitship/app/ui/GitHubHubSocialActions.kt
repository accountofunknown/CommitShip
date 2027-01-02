package io.commitship.app.ui

import io.commitship.core.github.getBranchProtection
import io.commitship.core.github.inviteCollaborator
import io.commitship.core.github.isFollowingUser
import io.commitship.core.github.listUserFollowers
import io.commitship.core.github.listUserFollowing
import io.commitship.core.github.removeCollaborator
import io.commitship.core.github.setFollowUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// --- Social Follow Graph, Collaborator Invites/Removal & Branch Protection ---

fun GitHubHubController.refreshSocialGraph(username: String) {
    val clean = username.trim().removePrefix("@")
    if (clean.isBlank()) return
    scope.launch {
        _state.update { it.copy(socialLoading = true) }
        try {
            val followers = extApi.listUserFollowers(clean)
            val following = extApi.listUserFollowing(clean)
            _state.update {
                it.copy(
                    followers = followers,
                    following = following,
                    socialLoading = false,
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _state.update { it.copy(socialLoading = false) }
            onSnackbar("Social graph failed: ${e.message}")
        }
    }
}

fun GitHubHubController.lookupFollowStatus(targetUsername: String) {
    val clean = targetUsername.trim().removePrefix("@")
    if (clean.isBlank()) return
    scope.launch {
        _state.update { it.copy(socialLoading = true, checkedFollowTarget = clean) }
        try {
            val following = extApi.isFollowingUser(clean)
            _state.update {
                it.copy(
                    socialLoading = false,
                    checkedFollowTarget = clean,
                    checkedFollowState = following,
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _state.update { it.copy(socialLoading = false, checkedFollowState = null) }
            onSnackbar("Check follow status failed: ${e.message}")
        }
    }
}

fun GitHubHubController.toggleFollowUser(targetUsername: String, currentlyFollowing: Boolean, currentUserLogin: String?) {
    val clean = targetUsername.trim().removePrefix("@")
    if (clean.isBlank()) return
    val next = !currentlyFollowing
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.setFollowUser(clean, next)
            _state.update {
                it.copy(
                    checkedFollowTarget = clean,
                    checkedFollowState = next,
                )
            }
            onSnackbar(if (next) "Now following @$clean" else "Unfollowed @$clean")
            if (!currentUserLogin.isNullOrBlank()) {
                refreshSocialGraph(currentUserLogin)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Follow action failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.inviteRepoCollaborator(username: String, permission: String) {
    val repo = currentRepo() ?: return
    val clean = username.trim().removePrefix("@")
    if (clean.isBlank()) return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.inviteCollaborator(repo.owner.login, repo.name, clean, permission)
            onSnackbar("Invited @$clean ($permission)")
            if (isStillCurrentRepo(repo)) refreshRepoDetailsAndTeam()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Invite failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.removeRepoCollaborator(username: String) {
    val repo = currentRepo() ?: return
    val clean = username.trim().removePrefix("@")
    if (clean.isBlank()) return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.removeCollaborator(repo.owner.login, repo.name, clean)
            onSnackbar("Removed collaborator @$clean")
            if (isStillCurrentRepo(repo)) refreshRepoDetailsAndTeam()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Remove collaborator failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.inspectBranchProtection(branch: String) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update {
            it.copy(
                branchProtectionTarget = branch,
                branchProtectionInfo = null,
                branchProtectionMessage = "Loading protection rules...",
            )
        }
        try {
            val info = extApi.getBranchProtection(repo.owner.login, repo.name, branch)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update {
                it.copy(
                    branchProtectionTarget = branch,
                    branchProtectionInfo = info,
                    branchProtectionMessage = null,
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update {
                it.copy(
                    branchProtectionTarget = branch,
                    branchProtectionInfo = null,
                    branchProtectionMessage = "Protection details unavailable (requires admin access or active rule): ${e.message}",
                )
            }
        }
    }
}

fun GitHubHubController.closeBranchProtection() {
    _state.update {
        it.copy(
            branchProtectionTarget = null,
            branchProtectionInfo = null,
            branchProtectionMessage = null,
        )
    }
}
