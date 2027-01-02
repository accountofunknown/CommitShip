package io.commitship.app.ui

import io.commitship.core.github.cherryPickOrRevertCommit
import io.commitship.core.github.commitPrSuggestion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// --- PR Commit Suggestion & Commit Cherry-Pick / Revert ---

fun GitHubHubController.commitPrSuggestionAction(
    prNumber: Int,
    branch: String,
    path: String,
    startLine: Int,
    endLine: Int,
    replacement: String,
) {
    val repo = currentRepo() ?: return
    if (branch.isBlank() || path.isBlank()) return
    scope.launch {
        try {
            extApi.commitPrSuggestion(
                owner = repo.owner.login,
                repo = repo.name,
                branch = branch,
                path = path,
                startLine = startLine,
                endLine = endLine,
                replacement = replacement,
                commitMessage = "Apply suggestion from PR #$prNumber to $path",
            )
            onSnackbar("Committed suggestion to $path on $branch")
            _state.value.selectedPrDetail?.pr?.let { openPullRequestDetail(it) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Commit suggestion failed: ${e.message}")
        }
    }
}

fun GitHubHubController.cherryPickOrRevertCommitAction(
    targetBranch: String,
    commitSha: String,
    isRevert: Boolean,
) {
    val repo = currentRepo() ?: return
    if (targetBranch.isBlank() || commitSha.isBlank()) return
    scope.launch {
        try {
            val newSha = extApi.cherryPickOrRevertCommit(
                owner = repo.owner.login,
                repo = repo.name,
                targetBranch = targetBranch.trim(),
                commitSha = commitSha,
                isRevert = isRevert,
            )
            val verb = if (isRevert) "Reverted" else "Cherry-picked"
            onSnackbar("$verb ${commitSha.take(7)} onto ${targetBranch.trim()} (${newSha.take(7)})")
            onRefreshBranchesAndTree()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            val verb = if (isRevert) "Revert" else "Cherry-pick"
            onSnackbar("$verb failed: ${e.message}")
        }
    }
}
