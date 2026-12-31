package io.commitship.app.ui

import io.commitship.core.git.ChangeType
import io.commitship.core.git.DiffOptions
import io.commitship.core.git.FileDiffItem
import io.commitship.core.git.RemoteTreeEntry
import io.commitship.core.git.SecretContentScanner
import io.commitship.core.git.StagedFile
import io.commitship.core.git.StaleEditDetector
import io.commitship.core.git.SyncMode
import io.commitship.core.git.TreeDiffEngine
import io.commitship.core.git.ZipImportResult

/**
 * Pure, JVM-testable state transitions for staging, stale-edit tracking, secret content scanning,
 * post-push cleanup, and Sync + Prune safety guards.
 */
object StagingStateReducer {

    /**
     * Sync + Prune is ONLY active when:
     * 1. The remote tree was not truncated by GitHub.
     * 2. The current staging session originated from a ZIP import.
     * 3. The user explicitly armed Sync + Prune for THIS ZIP import (`pruneArmedForZip == true`).
     */
    fun effectiveSyncMode(state: CommitShipUiState): SyncMode {
        val canPrune = !state.remoteTreeTruncated &&
            state.stagingOrigin == StagingOrigin.FULL_ZIP_IMPORT &&
            state.pruneArmedForZip
        return if (canPrune) SyncMode.SYNC_AND_PRUNE else SyncMode.UPDATE_ONLY
    }

    /**
     * Resolves the original remote blob SHA when a file is opened in the editor.
     * If the file is already staged, preserves its originally recorded base SHA.
     */
    fun resolveOpenedBaseSha(
        path: String,
        stagedBaseShas: Map<String, String?>,
        remoteTree: List<RemoteTreeEntry>,
    ): String? {
        if (stagedBaseShas.containsKey(path)) {
            return stagedBaseShas[path]
        }
        return remoteTree.firstOrNull { it.path == path && it.type == "blob" }?.sha
    }

    /**
     * Applies a ZIP import to UI state. Always resets `pruneArmedForZip = false`, scans staged
     * text files for pasted secrets (auto-excluding any flagged files), and protects skipped paths.
     */
    fun applyZipImport(
        state: CommitShipUiState,
        importResult: ZipImportResult,
        fileName: String,
        unwrappedNote: String?,
    ): CommitShipUiState {
        val remoteShaByPath = state.remoteTree
            .filter { it.type == "blob" }
            .associate { it.path to it.sha }
        val baseShas = importResult.files.keys.associateWith { path -> remoteShaByPath[path] }
        val secretFindings = if (state.safetyGuards.secretBlocklistEnabled) {
            SecretContentScanner.scanAll(importResult.files)
        } else {
            emptyMap()
        }
        val combinedSkipped = (importResult.skippedSensitivePaths + importResult.skippedGitIgnorePaths).distinct()

        val snackbarParts = mutableListOf<String>()
        if (secretFindings.isNotEmpty()) {
            snackbarParts.add("Flagged ${secretFindings.size} file(s) containing possible secrets — unchecked for review")
        }
        if (importResult.skippedSensitivePaths.isNotEmpty()) {
            snackbarParts.add("Blocked ${importResult.skippedSensitivePaths.size} sensitive/build file(s)")
        }
        if (importResult.skippedGitIgnorePaths.isNotEmpty()) {
            snackbarParts.add("Skipped ${importResult.skippedGitIgnorePaths.size} .gitignore file(s)")
        }
        if (state.repoDefaults.syncMode == SyncMode.SYNC_AND_PRUNE) {
            snackbarParts.add("Imported in Update Only mode — enable Sync + Prune only for a full snapshot ZIP")
        }

        val updated = state.copy(
            stagingOrigin = StagingOrigin.FULL_ZIP_IMPORT,
            pruneArmedForZip = false,
            pendingZipUnwrap = null,
            stagedFiles = importResult.files,
            stagedBaseShas = baseShas,
            explicitDeletions = state.explicitDeletions - importResult.files.keys,
            stalePaths = emptySet(),
            excludedPaths = secretFindings.keys,
            skippedSensitivePaths = combinedSkipped,
            secretContentFindings = secretFindings,
            sourceLabel = "$fileName (${importResult.files.size} files)",
            unwrappedFolderNote = unwrappedNote,
            workspaceLoading = false,
            snackbarMessage = snackbarParts.joinToString(" · ").ifEmpty { state.snackbarMessage },
        )
        return recomputeDiff(updated)
    }

    /**
     * Stages edits saved from the in-app code editor, preserving the base SHA recorded when the
     * file was opened and scanning content for accidentally pasted secrets.
     */
    fun applyEditorSave(
        state: CommitShipUiState,
        stagedFile: StagedFile,
        savedContent: String,
    ): CommitShipUiState {
        val path = stagedFile.path
        val currentRemoteSha = state.remoteTree
            .firstOrNull { it.path == path && it.type == "blob" }?.sha
        val baseShaForPath: String? = when {
            state.stagedBaseShas.containsKey(path) -> state.stagedBaseShas[path]
            state.editorSession?.path == path -> state.editorSession.openedBaseSha
            else -> currentRemoteSha
        }
        val mergedFiles = state.stagedFiles + (path to stagedFile)
        val mergedBaseShas = state.stagedBaseShas + (path to baseShaForPath)
        val detectedStale = if (state.safetyGuards.staleEditGuardEnabled) {
            StaleEditDetector.detectStalePaths(mergedBaseShas, state.remoteTree)
        } else {
            emptySet()
        }
        val secretLabel = if (state.safetyGuards.secretBlocklistEnabled) {
            SecretContentScanner.scanFile(stagedFile)
        } else {
            null
        }
        val updatedSecrets = if (secretLabel != null) {
            state.secretContentFindings + (path to secretLabel)
        } else {
            state.secretContentFindings - path
        }
        val isPathStale = path in detectedStale
        val updatedExcluded = if (isPathStale || secretLabel != null) {
            state.excludedPaths + path
        } else {
            state.excludedPaths
        }

        val snackbar = when {
            secretLabel != null -> "Staged $path, but detected $secretLabel — unchecked for review"
            isPathStale -> "Staged $path, but remote changed since you opened it — unchecked for review"
            else -> "Staged edits to $path"
        }

        val updated = state.copy(
            stagingOrigin = if (state.stagingOrigin == StagingOrigin.FULL_ZIP_IMPORT) {
                StagingOrigin.FULL_ZIP_IMPORT
            } else {
                StagingOrigin.PARTIAL_FILES_OR_EDITOR
            },
            stagedFiles = mergedFiles,
            stagedBaseShas = mergedBaseShas,
            stalePaths = detectedStale,
            secretContentFindings = updatedSecrets,
            excludedPaths = updatedExcluded,
            explicitDeletions = state.explicitDeletions - path,
            sourceLabel = "${mergedFiles.size} staged file(s)",
            editorSession = EditorSessionState(
                path = path,
                originalContent = savedContent,
                openedBaseSha = baseShaForPath,
                loading = false,
            ),
            snackbarMessage = snackbar,
        )
        return recomputeDiff(updated)
    }


    /**
     * Stages a file deletion while preserving its original remote base SHA in `stagedBaseShas`
     * so stale-edit protection still catches remote modifications after a refresh.
     */
    fun applyFileDeletion(
        state: CommitShipUiState,
        path: String,
    ): CommitShipUiState {
        val remoteEntry = state.remoteTree.firstOrNull { it.path == path && it.type == "blob" }
        if (remoteEntry == null) {
            return recomputeDiff(
                state.copy(
                    stagedFiles = state.stagedFiles - path,
                    stagedBaseShas = state.stagedBaseShas - path,
                    stalePaths = state.stalePaths - path,
                    excludedPaths = state.excludedPaths - path,
                    secretContentFindings = state.secretContentFindings - path,
                    editorSession = if (state.editorSession?.path == path) null else state.editorSession,
                    snackbarMessage = "Removed $path from staging",
                )
            )
        }

        val baseShaForPath: String? = when {
            state.stagedBaseShas.containsKey(path) -> state.stagedBaseShas[path]
            state.editorSession?.path == path -> state.editorSession.openedBaseSha
            else -> remoteEntry.sha
        }
        val mergedBaseShas = state.stagedBaseShas + (path to baseShaForPath)
        val detectedStale = if (state.safetyGuards.staleEditGuardEnabled) {
            StaleEditDetector.detectStalePaths(mergedBaseShas, state.remoteTree)
        } else {
            emptySet()
        }
        val isPathStale = path in detectedStale
        val updatedExcluded = if (isPathStale) state.excludedPaths + path else state.excludedPaths

        return recomputeDiff(
            state.copy(
                stagedFiles = state.stagedFiles - path,
                stagedBaseShas = mergedBaseShas,
                stalePaths = detectedStale,
                excludedPaths = updatedExcluded,
                secretContentFindings = state.secretContentFindings - path,
                explicitDeletions = state.explicitDeletions + path,
                editorSession = if (state.editorSession?.path == path) null else state.editorSession,
                snackbarMessage = if (isPathStale) {
                    "Staged deletion of $path, but remote changed since you opened it — unchecked for review"
                } else {
                    "Staged deletion of $path"
                },
            )
        )
    }

    /**
     * Cleans up ONLY the files that were actually included in a successful commit push.
     * Any unpushed (excluded) staged files remain staged WITH their original `stagedBaseShas`
     * intact so stale-edit protection continues to guard them on subsequent refreshes.
     */
    fun applyPostPushCleanup(
        state: CommitShipUiState,
        pushedItems: List<FileDiffItem>,
    ): CommitShipUiState {
        val pushedPaths = pushedItems.map { it.path }.toSet()
        val remainingStaged = state.stagedFiles - pushedPaths
        val remainingBaseShas = state.stagedBaseShas - pushedPaths
        val remainingDeletions = state.explicitDeletions - pushedPaths
        val remainingExcluded = state.excludedPaths - pushedPaths
        val remainingStale = state.stalePaths - pushedPaths
        val remainingSecrets = state.secretContentFindings - pushedPaths
        val stagingEmpty = remainingStaged.isEmpty() && remainingDeletions.isEmpty()

        val updated = state.copy(
            stagedFiles = remainingStaged,
            stagedBaseShas = remainingBaseShas,
            explicitDeletions = remainingDeletions,
            excludedPaths = remainingExcluded,
            stalePaths = remainingStale,
            secretContentFindings = remainingSecrets,
            stagingOrigin = if (stagingEmpty) StagingOrigin.NONE else state.stagingOrigin,
            pruneArmedForZip = if (stagingEmpty) false else state.pruneArmedForZip,
            skippedSensitivePaths = if (stagingEmpty) emptyList() else state.skippedSensitivePaths,
            sourceLabel = if (remainingStaged.isEmpty()) null else "${remainingStaged.size} staged file(s)",
            unwrappedFolderNote = if (stagingEmpty) null else state.unwrappedFolderNote,
        )
        return recomputeDiff(updated)
    }

    /**
     * Recomputes the diff against `remoteTree` while honoring `effectiveSyncMode`, merging
     * `skippedSensitivePaths` into `protectedPaths`, and preserving `excludedPaths`.
     */
    fun recomputeDiff(state: CommitShipUiState): CommitShipUiState {
        if (state.stagedFiles.isEmpty() && state.explicitDeletions.isEmpty()) {
            return state.copy(diffResult = null)
        }
        val effectiveProtected = (state.repoDefaults.protectedPaths + state.skippedSensitivePaths).distinct()
        val options = DiffOptions(
            syncMode = effectiveSyncMode(state),
            managedFolders = state.repoDefaults.managedFolders,
            protectedPaths = effectiveProtected,
            executableRules = if (state.safetyGuards.preserveExecutableMode) state.repoDefaults.executableRules else emptyList(),
        )
        val rawResult = TreeDiffEngine.computeDiff(
            localFiles = state.stagedFiles,
            remoteEntries = state.remoteTree,
            options = options,
            explicitDeletions = state.explicitDeletions,
        )
        val activePaths = rawResult.items.map { it.path }.toSet()
        val preservedExcluded = state.excludedPaths.intersect(activePaths)
        val mergedItems = rawResult.items.map { item ->
            if (item.changeType == ChangeType.UNCHANGED) {
                item
            } else {
                item.copy(included = item.path !in preservedExcluded)
            }
        }
        return state.copy(
            excludedPaths = preservedExcluded,
            diffResult = rawResult.copy(items = mergedItems),
        )
    }
}
