package io.commitship.app

import io.commitship.app.security.SecureTokenStore
import io.commitship.app.ui.CommitShipUiState
import io.commitship.app.ui.EditorSessionState
import io.commitship.app.ui.StagingOrigin
import io.commitship.app.ui.StagingStateReducer
import io.commitship.core.git.GitBlobHasher
import io.commitship.core.git.RemoteTreeEntry
import io.commitship.core.git.SyncMode
import io.commitship.core.git.ZipArchiveImporter
import io.commitship.core.git.ZipImportResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.ProviderException
import java.security.UnrecoverableKeyException

class AppSecurityAndStateTest {

    @Test
    fun `SecureTokenStore scopes identical usernames on github com and GHES separately`() {
        val cloudId = SecureTokenStore.accountIdFor("alice", "github.com")
        val ghesId = SecureTokenStore.accountIdFor("alice", "git.corp.dev")
        val ghesUpperId = SecureTokenStore.accountIdFor("  alice  ", "  GIT.CORP.DEV ")

        assertEquals("alice", cloudId)
        assertEquals("alice@git.corp.dev", ghesId)
        assertEquals(ghesId, ghesUpperId)
        assertNotEquals(cloudId, ghesId)
    }

    @Test
    fun `SecureTokenStore normalizes cloud and GHES URLs to display hosts`() {
        assertEquals("github.com", SecureTokenStore.displayHostFromUrl("github.com"))
        assertEquals("github.com", SecureTokenStore.displayHostFromUrl("https://api.github.com"))
        assertEquals("git.corp.dev", SecureTokenStore.displayHostFromUrl("git.corp.dev"))
        assertEquals("git.corp.dev", SecureTokenStore.displayHostFromUrl("https://git.corp.dev/api/v3"))
    }

    @Test
    fun `SecureTokenStore fallbackHostForAccountId extracts host for cloud and GHES accounts`() {
        assertEquals("github.com", SecureTokenStore.fallbackHostForAccountId("alice"))
        assertEquals("git.corp.dev", SecureTokenStore.fallbackHostForAccountId("alice@git.corp.dev"))
    }

    @Test
    fun `SecureTokenStore treats only permanent key invalidation as recoverable via key reset`() {
        assertTrue(SecureTokenStore.isPermanentKeyInvalidation(UnrecoverableKeyException("key invalidated")))
        assertTrue(
            SecureTokenStore.isPermanentKeyInvalidation(
                RuntimeException("wrapped", UnrecoverableKeyException("key invalidated")),
            ),
        )
    }

    @Test
    fun `SecureTokenStore never deletes Keystore key on transient provider or runtime errors`() {
        assertFalse(SecureTokenStore.isPermanentKeyInvalidation(ProviderException("Keystore binder busy")))
        assertFalse(SecureTokenStore.isPermanentKeyInvalidation(IllegalStateException("temporary failure")))
        assertFalse(SecureTokenStore.isPermanentKeyInvalidation(RuntimeException("generic error")))
    }

    @Test
    fun `effectiveSyncMode refuses Sync + Prune when remote tree is truncated`() {
        val state = CommitShipUiState(
            remoteTreeTruncated = true,
            stagingOrigin = StagingOrigin.FULL_ZIP_IMPORT,
            pruneArmedForZip = true,
        )
        assertEquals(SyncMode.UPDATE_ONLY, StagingStateReducer.effectiveSyncMode(state))
    }

    @Test
    fun `effectiveSyncMode refuses Sync + Prune for partial editor or file staging`() {
        val state = CommitShipUiState(
            remoteTreeTruncated = false,
            stagingOrigin = StagingOrigin.PARTIAL_FILES_OR_EDITOR,
            pruneArmedForZip = true,
        )
        assertEquals(SyncMode.UPDATE_ONLY, StagingStateReducer.effectiveSyncMode(state))
    }

    @Test
    fun `applyZipImport auto-excludes files containing detected secrets while keeping clean files included`() {
        val leakedToken = "ghp_" + "A".repeat(36)
        val secretFile = ZipArchiveImporter.stageSingleFile("config/leaked.txt", "token=$leakedToken".toByteArray())
        val cleanFile = ZipArchiveImporter.stageSingleFile("src/Main.kt", "fun main() = Unit".toByteArray())
        val importResult = ZipImportResult(
            files = mapOf(
                "config/leaked.txt" to secretFile,
                "src/Main.kt" to cleanFile,
            ),
            unwrappedRootFolder = null,
            ignoredCount = 0,
        )

        val updated = StagingStateReducer.applyZipImport(
            state = CommitShipUiState(),
            importResult = importResult,
            fileName = "bundle.zip",
            unwrappedNote = null,
        )

        assertTrue("config/leaked.txt" in updated.secretContentFindings)
        assertTrue("config/leaked.txt" in updated.excludedPaths)
        assertFalse("src/Main.kt" in updated.excludedPaths)
        val itemsByPath = updated.diffResult!!.items.associateBy { it.path }
        assertFalse(itemsByPath["config/leaked.txt"]!!.included)
        assertTrue(itemsByPath["src/Main.kt"]!!.included)
    }

    @Test
    fun `applyEditorSave flags pasted secret and clears finding once secret is removed`() {
        val leakedToken = "ghp_" + "Z".repeat(36)
        val secretText = "API_KEY=$leakedToken"
        val stagedSecret = ZipArchiveImporter.stageSingleFile("Notes.md", secretText.toByteArray())

        val withSecret = StagingStateReducer.applyEditorSave(
            state = CommitShipUiState(),
            stagedFile = stagedSecret,
            savedContent = secretText,
        )
        assertTrue("Notes.md" in withSecret.secretContentFindings)
        assertTrue("Notes.md" in withSecret.excludedPaths)
        assertTrue(withSecret.snackbarMessage.orEmpty().contains("detected"))

        val cleanText = "API_KEY=redacted"
        val stagedClean = ZipArchiveImporter.stageSingleFile("Notes.md", cleanText.toByteArray())
        val afterCleanup = StagingStateReducer.applyEditorSave(
            state = withSecret,
            stagedFile = stagedClean,
            savedContent = cleanText,
        )
        assertFalse("Notes.md" in afterCleanup.secretContentFindings)
    }

    @Test
    fun `applyFileDeletion preserves remote base SHA and flags stale deletion if remote moved`() {
        val shaAtOpen = GitBlobHasher.sha1("old-content".toByteArray())
        val shaAfterRefresh = GitBlobHasher.sha1("teammate-update".toByteArray())
        val state = CommitShipUiState(
            remoteTree = listOf(RemoteTreeEntry("legacy.kt", "100644", "blob", shaAfterRefresh, 15)),
            editorSession = EditorSessionState(
                path = "legacy.kt",
                originalContent = "old-content",
                openedBaseSha = shaAtOpen,
                loading = false,
            ),
        )

        val afterDelete = StagingStateReducer.applyFileDeletion(state, "legacy.kt")

        assertTrue("legacy.kt" in afterDelete.explicitDeletions)
        assertEquals(shaAtOpen, afterDelete.stagedBaseShas["legacy.kt"])
        assertTrue("legacy.kt" in afterDelete.stalePaths)
        assertTrue("legacy.kt" in afterDelete.excludedPaths)
        assertNull(afterDelete.editorSession)
    }

    @Test
    fun `applyFileDeletion unstages local-only file without adding explicit deletion`() {
        val localOnly = ZipArchiveImporter.stageSingleFile("draft.kt", "val x = 1".toByteArray())
        val state = CommitShipUiState(
            remoteTree = emptyList(),
            stagedFiles = mapOf("draft.kt" to localOnly),
            stagedBaseShas = mapOf("draft.kt" to null),
        )

        val afterDelete = StagingStateReducer.applyFileDeletion(state, "draft.kt")

        assertFalse("draft.kt" in afterDelete.stagedFiles)
        assertFalse("draft.kt" in afterDelete.explicitDeletions)
        assertFalse("draft.kt" in afterDelete.stagedBaseShas)
    }

    @Test
    fun `resolveOpenedBaseSha preserves originally staged base SHA across remote refresh`() {
        val originalSha = "1".repeat(40)
        val refreshedSha = "2".repeat(40)
        val remote = listOf(RemoteTreeEntry("App.kt", "100644", "blob", refreshedSha, 42))

        val resolvedStaged = StagingStateReducer.resolveOpenedBaseSha(
            path = "App.kt",
            stagedBaseShas = mapOf("App.kt" to originalSha),
            remoteTree = remote,
        )
        val resolvedFresh = StagingStateReducer.resolveOpenedBaseSha(
            path = "App.kt",
            stagedBaseShas = emptyMap(),
            remoteTree = remote,
        )

        assertEquals(originalSha, resolvedStaged)
        assertEquals(refreshedSha, resolvedFresh)
    }
}
