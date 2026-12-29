package io.commitship.app

import io.commitship.app.data.RepoDefaults
import io.commitship.app.ui.CommitShipUiState
import io.commitship.app.ui.EditorSessionState
import io.commitship.app.ui.StagingOrigin
import io.commitship.app.ui.StagingStateReducer
import io.commitship.core.git.ChangeType
import io.commitship.core.git.DiffOptions
import io.commitship.core.git.GitBlobHasher
import io.commitship.core.git.RemoteTreeEntry
import io.commitship.core.git.StaleEditDetector
import io.commitship.core.git.SyncMode
import io.commitship.core.git.TreeDiffEngine
import io.commitship.core.git.ZipArchiveImporter
import io.commitship.core.git.ZipImportResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
    fun `post-push cleanup removes pushed files and preserves base SHAs for unpushed files`() {
        val shaA = GitBlobHasher.sha1("a-v1".toByteArray())
        val shaB = GitBlobHasher.sha1("b-v1".toByteArray())
        val remoteV1 = listOf(
            RemoteTreeEntry("a.kt", "100644", "blob", shaA, 4),
            RemoteTreeEntry("b.kt", "100644", "blob", shaB, 4),
        )
        val stagedA = ZipArchiveImporter.stageSingleFile("a.kt", "a-v2".toByteArray())
        val stagedB = ZipArchiveImporter.stageSingleFile("b.kt", "b-v2".toByteArray())

        val beforePush = StagingStateReducer.recomputeDiff(
            CommitShipUiState(
                remoteTree = remoteV1,
                stagingOrigin = StagingOrigin.PARTIAL_FILES_OR_EDITOR,
                stagedFiles = mapOf("a.kt" to stagedA, "b.kt" to stagedB),
                stagedBaseShas = mapOf("a.kt" to shaA, "b.kt" to shaB),
                excludedPaths = setOf("b.kt"),
            )
        )
        val pushedItems = beforePush.diffResult!!.items.filter { it.included && it.changeType != ChangeType.UNCHANGED }
        assertEquals(listOf("a.kt"), pushedItems.map { it.path })

        val afterPush = StagingStateReducer.applyPostPushCleanup(beforePush, pushedItems)
        assertFalse("a.kt" in afterPush.stagedFiles)
        assertFalse("a.kt" in afterPush.stagedBaseShas)
        assertTrue("b.kt" in afterPush.stagedFiles)
        assertEquals(shaB, afterPush.stagedBaseShas["b.kt"])

        // A bot/teammate modifies b.kt remotely after our push — stale detection must still catch it
        val remoteAfterBot = listOf(
            RemoteTreeEntry("a.kt", "100644", "blob", stagedA.blobSha, 4),
            RemoteTreeEntry("b.kt", "100644", "blob", GitBlobHasher.sha1("b-bot".toByteArray()), 5),
        )
        val stale = StaleEditDetector.detectStalePaths(afterPush.stagedBaseShas, remoteAfterBot)
        assertEquals(setOf("b.kt"), stale)
    }

    @Test
    fun `post-push cleanup resets staging cleanly when all staged files are pushed`() {
        val shaA = GitBlobHasher.sha1("a-v1".toByteArray())
        val stagedA = ZipArchiveImporter.stageSingleFile("a.kt", "a-v2".toByteArray())
        val beforePush = StagingStateReducer.recomputeDiff(
            CommitShipUiState(
                remoteTree = listOf(RemoteTreeEntry("a.kt", "100644", "blob", shaA, 4)),
                stagingOrigin = StagingOrigin.FULL_ZIP_IMPORT,
                pruneArmedForZip = true,
                stagedFiles = mapOf("a.kt" to stagedA),
                stagedBaseShas = mapOf("a.kt" to shaA),
            )
        )
        val pushedItems = beforePush.diffResult!!.items.filter { it.included && it.changeType != ChangeType.UNCHANGED }

        val afterPush = StagingStateReducer.applyPostPushCleanup(beforePush, pushedItems)
        assertTrue(afterPush.stagedFiles.isEmpty())
        assertTrue(afterPush.stagedBaseShas.isEmpty())
        assertEquals(StagingOrigin.NONE, afterPush.stagingOrigin)
        assertFalse(afterPush.pruneArmedForZip)
        assertNull(afterPush.diffResult)
    }

    @Test
    fun `editor save uses base SHA captured at open and flags stale if remote moved before save`() {
        val shaAtOpen = GitBlobHasher.sha1("v1-at-open".toByteArray())
        val shaAfterRefresh = GitBlobHasher.sha1("v2-from-teammate".toByteArray())

        // User opened Main.kt at shaAtOpen, then refreshed remote tree (now shaAfterRefresh) before saving
        val stateAfterRefresh = CommitShipUiState(
            remoteTree = listOf(RemoteTreeEntry("Main.kt", "100644", "blob", shaAfterRefresh, 16)),
            editorSession = EditorSessionState(
                path = "Main.kt",
                originalContent = "v1-at-open",
                openedBaseSha = shaAtOpen,
                loading = false,
            ),
        )
        val editedFile = ZipArchiveImporter.stageSingleFile("Main.kt", "v1-my-local-edit".toByteArray())

        val afterSave = StagingStateReducer.applyEditorSave(
            state = stateAfterRefresh,
            stagedFile = editedFile,
            savedContent = "v1-my-local-edit",
        )

        assertEquals(shaAtOpen, afterSave.stagedBaseShas["Main.kt"])
        assertEquals(setOf("Main.kt"), afterSave.stalePaths)
        assertTrue("Main.kt" in afterSave.excludedPaths)
        val diffItem = afterSave.diffResult!!.items.first { it.path == "Main.kt" }
        assertFalse(diffItem.included)
    }

    @Test
    fun `ZIP import resets Sync + Prune to Update Only until explicitly armed`() {
        val remote = listOf(
            RemoteTreeEntry("app/src/A.kt", "100644", "blob", GitBlobHasher.sha1("a".toByteArray()), 1),
            RemoteTreeEntry("app/src/B.kt", "100644", "blob", GitBlobHasher.sha1("b".toByteArray()), 1),
        )
        val partialZip = ZipImportResult(
            files = mapOf("app/src/A.kt" to ZipArchiveImporter.stageSingleFile("app/src/A.kt", "a-new".toByteArray())),
            unwrappedRootFolder = null,
            ignoredCount = 0,
        )
        val initial = CommitShipUiState(
            remoteTree = remote,
            repoDefaults = RepoDefaults(
                syncModeName = SyncMode.SYNC_AND_PRUNE.name,
                managedFolders = listOf("app/src"),
            ),
            pruneArmedForZip = true,
        )

        val afterImport = StagingStateReducer.applyZipImport(
            state = initial,
            importResult = partialZip,
            fileName = "partial.zip",
            unwrappedNote = null,
        )

        assertFalse(afterImport.pruneArmedForZip)
        assertEquals(SyncMode.UPDATE_ONLY, StagingStateReducer.effectiveSyncMode(afterImport))
        assertEquals(0, afterImport.diffResult!!.summary.deleted)
        assertTrue(afterImport.snackbarMessage.orEmpty().contains("Update Only"))

        // Only when explicitly armed for this ZIP should deletions appear
        val armed = StagingStateReducer.recomputeDiff(afterImport.copy(pruneArmedForZip = true))
        assertEquals(SyncMode.SYNC_AND_PRUNE, StagingStateReducer.effectiveSyncMode(armed))
        assertEquals(1, armed.diffResult!!.summary.deleted)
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

    @Test
    fun `editor save flags and auto-excludes file containing pasted secret token`() {
        val secretToken = "ghp_" + "Z".repeat(36)
        val fileWithSecret = ZipArchiveImporter.stageSingleFile(
            "app/src/Api.kt",
            "val token = \"$secretToken\"".toByteArray(),
        )
        val afterSave = StagingStateReducer.applyEditorSave(
            state = CommitShipUiState(),
            stagedFile = fileWithSecret,
            savedContent = "val token = \"$secretToken\"",
        )

        assertTrue("app/src/Api.kt" in afterSave.secretContentFindings)
        assertTrue("app/src/Api.kt" in afterSave.excludedPaths)
        val diffItem = afterSave.diffResult!!.items.first { it.path == "app/src/Api.kt" }
        assertFalse(diffItem.included)
    }

    @Test
    fun `explicit deletion preserves base SHA and flags stale if remote file changes on refresh`() {
        val shaV1 = GitBlobHasher.sha1("original-content".toByteArray())
        val shaV2 = GitBlobHasher.sha1("teammate-updated-content".toByteArray())
        val initial = CommitShipUiState(
            remoteTree = listOf(RemoteTreeEntry("docs/notes.md", "100644", "blob", shaV1, 16)),
        )

        val afterDelete = StagingStateReducer.applyFileDeletion(initial, "docs/notes.md")
        assertTrue("docs/notes.md" in afterDelete.explicitDeletions)
        assertEquals(shaV1, afterDelete.stagedBaseShas["docs/notes.md"])
        assertTrue(afterDelete.diffResult!!.items.first { it.path == "docs/notes.md" }.included)

        // Remote file changes while deletion is staged — stale detector must catch it
        val refreshedRemote = listOf(RemoteTreeEntry("docs/notes.md", "100644", "blob", shaV2, 24))
        val detectedStale = StaleEditDetector.detectStalePaths(afterDelete.stagedBaseShas, refreshedRemote)
        assertEquals(setOf("docs/notes.md"), detectedStale)

        val afterRefresh = StagingStateReducer.recomputeDiff(
            afterDelete.copy(
                remoteTree = refreshedRemote,
                stalePaths = detectedStale,
                excludedPaths = afterDelete.excludedPaths + detectedStale,
            )
        )
        assertFalse(afterRefresh.diffResult!!.items.first { it.path == "docs/notes.md" }.included)
    }

    @Test
    fun `editor session tracks unsaved draft content distinctly from original content`() {
        val clean = EditorSessionState(path = "Main.kt", originalContent = "fun main() {}")
        assertFalse(clean.hasUnsavedChanges)
        assertEquals("fun main() {}", clean.effectiveContent)

        val dirty = clean.copy(draftContent = "fun main() { println(1) }")
        assertTrue(dirty.hasUnsavedChanges)
        assertEquals("fun main() { println(1) }", dirty.effectiveContent)

        val reverted = dirty.copy(draftContent = "fun main() {}")
        assertFalse(reverted.hasUnsavedChanges)
    }
}
