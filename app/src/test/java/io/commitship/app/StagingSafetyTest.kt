package io.commitship.app

import io.commitship.core.git.ChangeType
import io.commitship.core.git.DiffOptions
import io.commitship.core.git.GitBlobHasher
import io.commitship.core.git.RemoteTreeEntry
import io.commitship.core.git.StaleEditDetector
import io.commitship.core.git.SyncMode
import io.commitship.core.git.TreeDiffEngine
import io.commitship.core.git.ZipArchiveImporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StagingSafetyTest {

    @Test
    fun `detects stale edit when remote blob sha changed after refresh`() {
        val originalSha = GitBlobHasher.sha1("v1".toByteArray())
        val newerRemoteSha = GitBlobHasher.sha1("v2-from-teammate".toByteArray())

        val stale = StaleEditDetector.detectStalePaths(
            stagedBaseShas = mapOf(
                "README.md" to originalSha,
                "brand-new.kt" to null,
                "unchanged.kt" to "same_sha",
            ),
            currentRemoteEntries = listOf(
                RemoteTreeEntry("README.md", "100644", "blob", newerRemoteSha, 16),
                RemoteTreeEntry("brand-new.kt", "100644", "blob", "created_remotely", 10),
                RemoteTreeEntry("unchanged.kt", "100644", "blob", "same_sha", 8),
            ),
        )

        assertEquals(setOf("README.md", "brand-new.kt"), stale)
    }

    @Test
    fun `skipped sensitive paths passed as protected are never pruned in Sync + Prune`() {
        val remote = listOf(
            RemoteTreeEntry("app/src/Main.kt", "100644", "blob", GitBlobHasher.sha1("a".toByteArray()), 1),
            RemoteTreeEntry("app/google-services.json", "100644", "blob", GitBlobHasher.sha1("secret".toByteArray()), 6),
            RemoteTreeEntry("app/src/Stale.kt", "100644", "blob", GitBlobHasher.sha1("old".toByteArray()), 3),
        )
        val local = mapOf(
            "app/src/Main.kt" to ZipArchiveImporter.stageSingleFile("app/src/Main.kt", "a".toByteArray()),
        )

        val skippedSensitive = listOf("app/google-services.json")
        val diff = TreeDiffEngine.computeDiff(
            localFiles = local,
            remoteEntries = remote,
            options = DiffOptions(
                syncMode = SyncMode.SYNC_AND_PRUNE,
                managedFolders = listOf("app"),
                protectedPaths = DiffOptions.DEFAULT_PROTECTED_PATHS + skippedSensitive,
            ),
        )

        val deletedPaths = diff.items.filter { it.changeType == ChangeType.DELETED }.map { it.path }
        assertEquals(listOf("app/src/Stale.kt"), deletedPaths)
        assertTrue("app/google-services.json" !in deletedPaths)
    }
}
