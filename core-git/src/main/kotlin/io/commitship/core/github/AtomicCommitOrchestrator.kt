package io.commitship.core.github

import io.commitship.core.git.ChangeType
import io.commitship.core.git.ConflictCheckResult
import io.commitship.core.git.ConflictGuard
import io.commitship.core.git.FileDiffItem

sealed class CommitStage {
    data object CheckingHead : CommitStage()
    data class UploadingBlobs(val completed: Int, val total: Int) : CommitStage()
    data object BuildingTree : CommitStage()
    data object CreatingCommit : CommitStage()
    data object UpdatingBranch : CommitStage()
    data object OpeningPullRequest : CommitStage()
}

data class AtomicCommitRequest(
    val owner: String,
    val repo: String,
    val baseBranch: String,
    val baseCommitSha: String,
    val baseTreeSha: String,
    val commitTitle: String,
    val commitBody: String = "",
    val selectedChanges: List<FileDiffItem>,
    val createNewBranchName: String? = null,
    val openPullRequest: Boolean = false,
)

sealed class AtomicCommitOutcome {
    data class Success(
        val commitSha: String,
        val commitUrl: String,
        val targetBranch: String,
        val uploadedBlobCount: Int,
        val pullRequestUrl: String? = null,
        val pullRequestNumber: Int? = null,
    ) : AtomicCommitOutcome()

    data class Conflict(
        val expectedHeadSha: String,
        val actualHeadSha: String,
    ) : AtomicCommitOutcome()
}

/**
 * Executes a single atomic commit through the GitHub Git Data API:
 * Conflict Guard -> POST /git/blobs (changed/added only) -> POST /git/trees -> POST /git/commits
 * -> PATCH /git/refs/heads/{branch} (or create new branch + optional Pull Request).
 */
class AtomicCommitOrchestrator(
    private val gateway: GitHubDataGateway,
) {

    suspend fun commitAndPush(
        request: AtomicCommitRequest,
        onStage: (CommitStage) -> Unit = {},
    ): AtomicCommitOutcome {
        require(request.commitTitle.isNotBlank()) { "Commit title is required" }

        val actionable = request.selectedChanges.filter {
            it.included && it.changeType != ChangeType.UNCHANGED
        }
        require(actionable.isNotEmpty()) { "At least one file change must be selected" }

        // 1. Conflict Guard: verify remote HEAD has not moved since diffing
        onStage(CommitStage.CheckingHead)
        val liveHeadSha = gateway.getBranchHeadSha(request.owner, request.repo, request.baseBranch)
        when (val check = ConflictGuard.verifyHeadUnchanged(request.baseCommitSha, liveHeadSha)) {
            is ConflictCheckResult.HeadMoved -> {
                return AtomicCommitOutcome.Conflict(
                    expectedHeadSha = check.expectedSha,
                    actualHeadSha = check.actualSha,
                )
            }
            ConflictCheckResult.Safe -> Unit
        }

        // 2. Upload only ADDED and MODIFIED blobs (MODE_CHANGED reuses existing remote SHA!)
        val itemsNeedingUpload = actionable.filter {
            it.changeType == ChangeType.ADDED || it.changeType == ChangeType.MODIFIED
        }
        val uploadedShas = HashMap<String, String>(itemsNeedingUpload.size)
        onStage(CommitStage.UploadingBlobs(completed = 0, total = itemsNeedingUpload.size))

        itemsNeedingUpload.forEachIndexed { index, item ->
            val local = requireNotNull(item.localFile) {
                "Missing local content for ${item.path}"
            }
            val blobSha = gateway.createBlob(request.owner, request.repo, local.content)
            uploadedShas[item.path] = blobSha
            onStage(CommitStage.UploadingBlobs(completed = index + 1, total = itemsNeedingUpload.size))
        }

        // 3. Build new tree entries referencing base_tree
        onStage(CommitStage.BuildingTree)
        val treeEntries = actionable.map { item ->
            when (item.changeType) {
                ChangeType.ADDED, ChangeType.MODIFIED -> CreateTreeEntryDto(
                    path = item.path,
                    mode = item.targetMode,
                    type = "blob",
                    sha = uploadedShas.getValue(item.path),
                )
                ChangeType.MODE_CHANGED -> CreateTreeEntryDto(
                    path = item.path,
                    mode = item.targetMode,
                    type = "blob",
                    sha = requireNotNull(item.remoteEntry).sha,
                )
                ChangeType.DELETED -> CreateTreeEntryDto(
                    path = item.path,
                    mode = item.remoteEntry?.mode ?: FileDiffItem.MODE_FILE,
                    type = "blob",
                    sha = null,
                )
                ChangeType.UNCHANGED -> error("Unreachable")
            }
        }
        val newTreeSha = gateway.createTree(
            owner = request.owner,
            repo = request.repo,
            baseTreeSha = request.baseTreeSha,
            entries = treeEntries,
        )

        // 4. Create single atomic commit
        onStage(CommitStage.CreatingCommit)
        val fullMessage = if (request.commitBody.isBlank()) {
            request.commitTitle.trim()
        } else {
            "${request.commitTitle.trim()}\n\n${request.commitBody.trim()}"
        }
        val commitRes = gateway.createCommit(
            owner = request.owner,
            repo = request.repo,
            message = fullMessage,
            treeSha = newTreeSha,
            parentSha = request.baseCommitSha,
        )

        // 5. Update existing branch ref OR create new branch ref (+ optional PR)
        onStage(CommitStage.UpdatingBranch)
        val newBranch = request.createNewBranchName?.trim()?.takeIf { it.isNotEmpty() }
        val finalBranch: String
        var prUrl: String? = null
        var prNumber: Int? = null

        if (newBranch != null) {
            gateway.createBranchRef(
                owner = request.owner,
                repo = request.repo,
                newBranch = newBranch,
                commitSha = commitRes.sha,
            )
            finalBranch = newBranch
            if (request.openPullRequest) {
                onStage(CommitStage.OpeningPullRequest)
                val pr = gateway.createPullRequest(
                    owner = request.owner,
                    repo = request.repo,
                    title = request.commitTitle.trim(),
                    body = request.commitBody.trim().ifBlank {
                        "Atomic commit pushed via CommitShip (${actionable.size} file changes)."
                    },
                    head = newBranch,
                    base = request.baseBranch,
                )
                prUrl = pr.htmlUrl
                prNumber = pr.number
            }
        } else {
            gateway.updateBranchRef(
                owner = request.owner,
                repo = request.repo,
                branch = request.baseBranch,
                commitSha = commitRes.sha,
                force = false,
            )
            finalBranch = request.baseBranch
        }

        val fallbackUrl = "https://github.com/${request.owner}/${request.repo}/commit/${commitRes.sha}"
        return AtomicCommitOutcome.Success(
            commitSha = commitRes.sha,
            commitUrl = commitRes.htmlUrl.ifBlank { fallbackUrl },
            targetBranch = finalBranch,
            uploadedBlobCount = itemsNeedingUpload.size,
            pullRequestUrl = prUrl,
            pullRequestNumber = prNumber,
        )
    }
}
