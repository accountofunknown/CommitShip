package io.commitship.core.git

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TreeDiffEngineTest {

    private fun staged(path: String, text: String, executable: Boolean = false): StagedFile {
        val bytes = text.toByteArray(Charsets.UTF_8)
        return StagedFile(
            path = path,
            content = bytes,
            blobSha = GitBlobHasher.sha1(bytes),
            executable = executable,
        )
    }

    private fun remote(path: String, text: String, mode: String = FileDiffItem.MODE_FILE): RemoteTreeEntry {
        val bytes = text.toByteArray(Charsets.UTF_8)
        return RemoteTreeEntry(
            path = path,
            mode = mode,
            type = "blob",
            sha = GitBlobHasher.sha1(bytes),
            size = bytes.size.toLong(),
        )
    }

    @Test
    fun `update only mode adds and modifies without deleting remote files`() {
        val local = mapOf(
            "README.md" to staged("README.md", "updated"),
            "app/New.kt" to staged("app/New.kt", "class New"),
            "unchanged.txt" to staged("unchanged.txt", "same"),
        )
        val remoteEntries = listOf(
            remote("README.md", "old"),
            remote("unchanged.txt", "same"),
            remote("app/Stale.kt", "class Stale"),
        )

        val diff = TreeDiffEngine.computeDiff(
            localFiles = local,
            remoteEntries = remoteEntries,
            options = DiffOptions(syncMode = SyncMode.UPDATE_ONLY),
        )

        assertEquals(1, diff.summary.added)
        assertEquals(1, diff.summary.modified)
        assertEquals(0, diff.summary.deleted)
        assertEquals(1, diff.summary.unchanged)
    }

    @Test
    fun `sync and prune deletes stale files only in managed folders and respects protected paths`() {
        val local = mapOf(
            "app/src/Keep.kt" to staged("app/src/Keep.kt", "keep"),
        )
        val remoteEntries = listOf(
            remote("app/src/Keep.kt", "keep"),
            remote("app/src/Removed.kt", "old"),
            remote("docs/Guide.md", "outside managed"),
            remote(".github/workflows/ci.yml", "workflow"),
            remote("fastlane/metadata/en-US/images/phoneScreenshots/1.png", "png"),
        )

        val diff = TreeDiffEngine.computeDiff(
            localFiles = local,
            remoteEntries = remoteEntries,
            options = DiffOptions(
                syncMode = SyncMode.SYNC_AND_PRUNE,
                managedFolders = listOf("app/src", ".github", "fastlane/metadata"),
                protectedPaths = listOf(".github/", "fastlane/metadata/"),
            ),
        )

        val deletedPaths = diff.items.filter { it.changeType == ChangeType.DELETED }.map { it.path }
        assertEquals(listOf("app/src/Removed.kt"), deletedPaths)
    }

    @Test
    fun `detects chmod only change for gradlew and preserves remote 100755 mode`() {
        val local = mapOf(
            "gradlew" to staged("gradlew", "#!/bin/sh\n"),
            "bin/custom-tool" to staged("bin/custom-tool", "script", executable = false),
        )
        val remoteEntries = listOf(
            // gradlew accidentally committed as 100644 on remote -> must upgrade to 100755
            remote("gradlew", "#!/bin/sh\n", mode = FileDiffItem.MODE_FILE),
            // custom-tool already 100755 on remote -> must preserve 100755
            remote("bin/custom-tool", "script", mode = FileDiffItem.MODE_EXECUTABLE),
        )

        val diff = TreeDiffEngine.computeDiff(localFiles = local, remoteEntries = remoteEntries)

        val gradlewItem = diff.items.first { it.path == "gradlew" }
        assertEquals(ChangeType.MODE_CHANGED, gradlewItem.changeType)
        assertEquals(FileDiffItem.MODE_EXECUTABLE, gradlewItem.targetMode)
        assertTrue(gradlewItem.isExecutable)

        val customToolItem = diff.items.first { it.path == "bin/custom-tool" }
        assertEquals(ChangeType.UNCHANGED, customToolItem.changeType)
        assertEquals(FileDiffItem.MODE_EXECUTABLE, customToolItem.targetMode)
    }

    @Test
    fun `explicit deletions work even in UPDATE_ONLY mode without pruning other files`() {
        val remote = listOf(
            RemoteTreeEntry("README.md", "100644", "blob", GitBlobHasher.sha1("hi".toByteArray()), 2),
            RemoteTreeEntry("obsolete.txt", "100644", "blob", GitBlobHasher.sha1("old".toByteArray()), 3),
        )
        val result = TreeDiffEngine.computeDiff(
            localFiles = emptyMap(),
            remoteEntries = remote,
            options = DiffOptions(syncMode = SyncMode.UPDATE_ONLY),
            explicitDeletions = setOf("obsolete.txt"),
        )
        assertEquals(1, result.summary.deleted)
        assertEquals(0, result.summary.added)
        assertEquals("obsolete.txt", result.items.single().path)
        assertEquals(ChangeType.DELETED, result.items.single().changeType)
    }

    @Test
    fun `replacing a remote symlink with regular file content uses regular mode while keeping unchanged symlinks`() {
        val local = mapOf(
            "docs/LINK.md" to staged("docs/LINK.md", "# Real README\nFull dereferenced content\n"),
            "scripts/run.sh" to staged("scripts/run.sh", "#!/bin/sh\necho hi\n"),
            "docs/UNTOUCHED_LINK" to staged("docs/UNTOUCHED_LINK", "../LICENSE"),
        )
        val remoteEntries = listOf(
            remote("docs/LINK.md", "../README.md", mode = "120000"),
            remote("scripts/run.sh", "../bin/run.sh", mode = "120000"),
            remote("docs/UNTOUCHED_LINK", "../LICENSE", mode = "120000"),
        )

        val diff = TreeDiffEngine.computeDiff(localFiles = local, remoteEntries = remoteEntries)

        val linkItem = diff.items.first { it.path == "docs/LINK.md" }
        assertEquals(ChangeType.MODIFIED, linkItem.changeType)
        assertEquals(FileDiffItem.MODE_FILE, linkItem.targetMode)

        val scriptItem = diff.items.first { it.path == "scripts/run.sh" }
        assertEquals(ChangeType.MODIFIED, scriptItem.changeType)
        assertEquals(FileDiffItem.MODE_EXECUTABLE, scriptItem.targetMode)

        val untouchedItem = diff.items.first { it.path == "docs/UNTOUCHED_LINK" }
        assertEquals(ChangeType.UNCHANGED, untouchedItem.changeType)
        assertEquals("120000", untouchedItem.targetMode)
    }
}
