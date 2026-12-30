package io.commitship.core.github

import io.commitship.core.git.ChangeType
import io.commitship.core.git.ConflictCheckResult
import io.commitship.core.git.ConflictGuard
import io.commitship.core.git.FileDiffItem
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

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
        val pullRequestWarning: String? = null,
    ) : AtomicCommitOutcome()

    data class Conflict(
        val expectedHeadSha: String,
        val actualHeadSha: String,
    ) : AtomicCommitOutcome()
}

/**
 * Executes a single atomic commit through the GitHub Git Data API:
 * Conflict Guard -> Bounded parallel POST /git/blobs (changed/added only) -> POST /git/trees
 * -> POST /git/commits -> PATCH /git/refs/heads/{branch} (or new branch + optional PR).
 */
class AtomicCommitOrchestrator(
    private val gateway: GitHubDataGateway,
    private val maxConcurrentBlobUploads: Int = 4,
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
        require(!request.openPullRequest || !request.createNewBranchName.isNullOrBlank()) {
            "Opening a Pull Request requires creating a new branch"
        }
        val uniquePaths = actionable.mapTo(HashSet(actionable.size)) { it.path }
        require(uniquePaths.size == actionable.size) {
            "Duplicate file paths in commit selection are not allowed"
        }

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

        // 2. Upload only ADDED and MODIFIED blobs with bounded concurrency (MODE_CHANGED reuses remote SHA)
        val itemsNeedingUpload = actionable.filter {
            it.changeType == ChangeType.ADDED || it.changeType == ChangeType.MODIFIED
        }
        val uploadedShas = ConcurrentHashMap<String, String>(itemsNeedingUpload.size)
        val completedCount = AtomicInteger(0)
        val totalUploads = itemsNeedingUpload.size
        onStage(CommitStage.UploadingBlobs(completed = 0, total = totalUploads))

        if (itemsNeedingUpload.isNotEmpty()) {
            val semaphore = Semaphore(maxConcurrentBlobUploads.coerceAtLeast(1))
            coroutineScope {
                itemsNeedingUpload.map { item ->
                    async {
                        semaphore.withPermit {
                            val local = requireNotNull(item.localFile) {
                                "Missing local content for ${item.path}"
                            }
                            val blobSha = gateway.createBlob(request.owner, request.repo, local.content)
                            uploadedShas[item.path] = blobSha
                            val done = completedCount.incrementAndGet()
                            onStage(CommitStage.UploadingBlobs(completed = done, total = totalUploads))
                        }
                    }
                }.awaitAll()
            }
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
        var prWarning: String? = null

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
                try {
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
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    prWarning = "Commit and branch '$newBranch' were pushed, but opening the Pull Request failed: ${e.message}. Open the PR manually on GitHub."
                }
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
            pullRequestWarning = prWarning,
        )
    }
}
