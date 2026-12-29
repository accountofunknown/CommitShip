package io.commitship.core.git

import io.commitship.core.github.AtomicCommitOrchestrator
import io.commitship.core.github.AtomicCommitOutcome
import io.commitship.core.github.AtomicCommitRequest
import io.commitship.core.github.CreateCommitResponse
import io.commitship.core.github.CreateTreeEntryDto
import io.commitship.core.github.GitHubApiClient
import io.commitship.core.github.GitHubDataGateway
import io.commitship.core.github.PullRequestResponse
import io.commitship.core.github.RemoteTreeSnapshot
import java.io.IOException
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ConflictAndOrchestratorTest {

    @Test
    fun `conflict guard detects when remote head moved`() {
        val safe = ConflictGuard.verifyHeadUnchanged("abc123", "ABC123")
        assertEquals(ConflictCheckResult.Safe, safe)

        val moved = ConflictGuard.verifyHeadUnchanged("abc123", "def456")
        assertTrue(moved is ConflictCheckResult.HeadMoved)
        assertEquals("def456", (moved as ConflictCheckResult.HeadMoved).actualSha)
    }

    @Test
    fun `unified diff generator computes added and removed lines and detects binary`() {
        val diff = UnifiedDiffGenerator.generate(
            oldBytes = "line1\nline2\nline3\n".toByteArray(),
            newBytes = "line1\nline2-edited\nline3\nline4\n".toByteArray(),
        )
        assertTrue(diff is UnifiedDiffResult.Text)
        val textDiff = diff as UnifiedDiffResult.Text
        assertEquals(2, textDiff.additions)
        assertEquals(1, textDiff.deletions)

        val binDiff = UnifiedDiffGenerator.generate(
            oldBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x00, 0x01),
            newBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x00, 0x02),
        )
        assertTrue(binDiff is UnifiedDiffResult.Binary)
    }

    @Test
    fun `unified diff generator trims identical prefix and suffix on large files`() {
        val baseLines = (1..1500).map { "val line$it = $it" }
        val editedLines = baseLines.toMutableList().apply {
            this[750] = "val line751 = 99999"
        }
        val diff = UnifiedDiffGenerator.generate(
            oldBytes = baseLines.joinToString("\n").toByteArray(),
            newBytes = editedLines.joinToString("\n").toByteArray(),
        )
        assertTrue(diff is UnifiedDiffResult.Text)
        val textDiff = diff as UnifiedDiffResult.Text
        assertFalse(textDiff.truncated)
        assertEquals(1, textDiff.additions)
        assertEquals(1, textDiff.deletions)
    }

    @Test
    fun `endpoint validator enforces https and api github com strictly`() {
        GitHubApiClient.validateAllowedEndpoint("https", "api.github.com")

        try {
            GitHubApiClient.validateAllowedEndpoint("http", "api.github.com")
            fail("Expected IOException for plaintext HTTP")
        } catch (_: IOException) {
            // expected
        }

        try {
            GitHubApiClient.validateAllowedEndpoint("https", "evil.example.com")
            fail("Expected IOException for non-GitHub host")
        } catch (_: IOException) {
            // expected
        }
    }

    @Test
    fun `orchestrator aborts on head conflict without uploading blobs`() = runTest {
        val fake = FakeGateway(liveHeadSha = "new_remote_head")
        val orchestrator = AtomicCommitOrchestrator(fake)

        val outcome = orchestrator.commitAndPush(
            AtomicCommitRequest(
                owner = "user",
                repo = "demo",
                baseBranch = "main",
                baseCommitSha = "old_local_head",
                baseTreeSha = "tree_1",
                commitTitle = "Test commit",
                selectedChanges = listOf(
                    FileDiffItem(
                        path = "a.txt",
                        changeType = ChangeType.ADDED,
                        localFile = ZipArchiveImporter.stageSingleFile("a.txt", "hi".toByteArray()),
                        targetMode = FileDiffItem.MODE_FILE,
                        sizeDeltaBytes = 2,
                    )
                ),
            )
        )

        assertTrue(outcome is AtomicCommitOutcome.Conflict)
        assertEquals(0, fake.uploadedBlobs.size)
        assertEquals(0, fake.updatedRefs.size)
    }

    @Test
    fun `orchestrator uploads only added and modified blobs and emits null sha for deletions`() = runTest {
        val fake = FakeGateway(liveHeadSha = "head_1")
        val orchestrator = AtomicCommitOrchestrator(fake)

        val added = FileDiffItem(
            path = "new.sh",
            changeType = ChangeType.ADDED,
            localFile = ZipArchiveImporter.stageSingleFile("new.sh", "#!/bin/sh\n".toByteArray()),
            targetMode = FileDiffItem.MODE_EXECUTABLE,
            sizeDeltaBytes = 10,
        )
        val chmodOnly = FileDiffItem(
            path = "gradlew",
            changeType = ChangeType.MODE_CHANGED,
            localFile = ZipArchiveImporter.stageSingleFile("gradlew", "same".toByteArray()),
            remoteEntry = RemoteTreeEntry("gradlew", "100644", "blob", "existing_sha", 4),
            targetMode = FileDiffItem.MODE_EXECUTABLE,
            sizeDeltaBytes = 0,
        )
        val deleted = FileDiffItem(
            path = "old.txt",
            changeType = ChangeType.DELETED,
            remoteEntry = RemoteTreeEntry("old.txt", "100644", "blob", "del_sha", 5),
            targetMode = FileDiffItem.MODE_FILE,
            sizeDeltaBytes = -5,
        )

        val outcome = orchestrator.commitAndPush(
            AtomicCommitRequest(
                owner = "user",
                repo = "demo",
                baseBranch = "main",
                baseCommitSha = "head_1",
                baseTreeSha = "tree_1",
                commitTitle = "Atomic update",
                selectedChanges = listOf(added, chmodOnly, deleted),
            )
        )

        assertTrue(outcome is AtomicCommitOutcome.Success)
        val success = outcome as AtomicCommitOutcome.Success
        assertEquals(1, success.uploadedBlobCount) // Only new.sh uploaded; gradlew reused existing_sha
        assertEquals(3, fake.lastTreeEntries.size)
        assertEquals("100755", fake.lastTreeEntries.first { it.path == "gradlew" }.mode)
        assertEquals("existing_sha", fake.lastTreeEntries.first { it.path == "gradlew" }.sha)
        assertNull(fake.lastTreeEntries.first { it.path == "old.txt" }.sha)
        assertEquals(listOf("main" to "commit_new"), fake.updatedRefs)
    }

    @Test
    fun `orchestrator supports parallel blob uploads with new branch and pull request`() = runTest {
        val fake = FakeGateway(liveHeadSha = "head_1")
        val orchestrator = AtomicCommitOrchestrator(fake)

        val items = (1..8).map { idx ->
            FileDiffItem(
                path = "src/File$idx.kt",
                changeType = ChangeType.ADDED,
                localFile = ZipArchiveImporter.stageSingleFile("src/File$idx.kt", "class File$idx\n".toByteArray()),
                targetMode = FileDiffItem.MODE_FILE,
                sizeDeltaBytes = 13,
            )
        }

        val outcome = orchestrator.commitAndPush(
            AtomicCommitRequest(
                owner = "user",
                repo = "demo",
                baseBranch = "main",
                baseCommitSha = "head_1",
                baseTreeSha = "tree_1",
                commitTitle = "Add 8 files via PR",
                selectedChanges = items,
                createNewBranchName = "feat/batch-upload",
                openPullRequest = true,
            )
        )

        assertTrue(outcome is AtomicCommitOutcome.Success)
        val success = outcome as AtomicCommitOutcome.Success
        assertEquals(8, success.uploadedBlobCount)
        assertEquals(8, fake.uploadedBlobs.size)
        assertEquals(8, fake.lastTreeEntries.size)
        assertEquals("feat/batch-upload", success.targetBranch)
        assertEquals("https://github.com/user/demo/pull/42", success.pullRequestUrl)
        assertEquals(listOf("feat/batch-upload" to "commit_new"), fake.updatedRefs)
    }

    private class FakeGateway(private val liveHeadSha: String) : GitHubDataGateway {
        private val blobCounter = AtomicInteger(0)
        val uploadedBlobs: MutableList<ByteArray> = Collections.synchronizedList(mutableListOf())
        var lastTreeEntries: List<CreateTreeEntryDto> = emptyList()
        val updatedRefs = mutableListOf<Pair<String, String>>()

        override suspend fun getBranchHeadSha(owner: String, repo: String, branch: String) = liveHeadSha
        override suspend fun getCommitTreeSha(owner: String, repo: String, commitSha: String) = "tree_1"
        override suspend fun getRecursiveTree(owner: String, repo: String, treeSha: String) =
            RemoteTreeSnapshot(entries = emptyList(), truncated = false)
        override suspend fun getBlobContent(owner: String, repo: String, blobSha: String) = ByteArray(0)
        override suspend fun createBlob(owner: String, repo: String, content: ByteArray): String {
            uploadedBlobs.add(content)
            return "blob_${blobCounter.incrementAndGet()}"
        }
        override suspend fun createTree(
            owner: String,
            repo: String,
            baseTreeSha: String,
            entries: List<CreateTreeEntryDto>,
        ): String {
            lastTreeEntries = entries
            return "tree_new"
        }
        override suspend fun createCommit(
            owner: String,
            repo: String,
            message: String,
            treeSha: String,
            parentSha: String,
        ) = CreateCommitResponse(sha = "commit_new", htmlUrl = "https://github.com/$owner/$repo/commit/commit_new")

        override suspend fun updateBranchRef(
            owner: String,
            repo: String,
            branch: String,
            commitSha: String,
            force: Boolean,
        ) {
            updatedRefs.add(branch to commitSha)
        }

        override suspend fun createBranchRef(owner: String, repo: String, newBranch: String, commitSha: String) {
            updatedRefs.add(newBranch to commitSha)
        }

        override suspend fun createPullRequest(
            owner: String,
            repo: String,
            title: String,
            body: String,
            head: String,
            base: String,
        ) = PullRequestResponse(number = 42, htmlUrl = "https://github.com/$owner/$repo/pull/42", title = title)
    }
}
