package io.commitship.app.ui

import androidx.lifecycle.viewModelScope
import io.commitship.app.data.PersistedEditorDraft
import io.commitship.app.ui.components.RASTER_IMAGE_EXTENSIONS
import io.commitship.core.git.FileDiffItem
import io.commitship.core.git.SecretContentScanner
import io.commitship.core.git.UnifiedDiffGenerator
import io.commitship.core.git.ZipArchiveImporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext


fun CommitShipViewModel.openFileInEditor(path: String) {
    val state = _uiState.value
    val repo = state.selectedRepo ?: return
    val capturedBaseSha = StagingStateReducer.resolveOpenedBaseSha(
        path = path,
        stagedBaseShas = state.stagedBaseShas,
        remoteTree = state.remoteTree,
    )
    _uiState.update { s ->
        s.copy(
            openEditorTabs = if (path in s.openEditorTabs) s.openEditorTabs else s.openEditorTabs + path,
            recentFiles = (listOf(path) + s.recentFiles.filterNot { it == path }).take(10),
        )
    }
    val staged = state.stagedFiles[path]
    if (staged != null) {
        val isBin = UnifiedDiffGenerator.isBinary(staged.content)
        val baseText = if (isBin) "" else staged.content.decodeToString()
        val ext = path.substringAfterLast('.', "").lowercase()
        val previewBytes = if (isBin && ext in RASTER_IMAGE_EXTENSIONS && staged.content.size <= 10 * 1024 * 1024) {
            staged.content
        } else {
            null
        }
        _uiState.update {
            it.copy(
                editorSession = EditorSessionState(
                    path = path,
                    originalContent = baseText,
                    openedBaseSha = capturedBaseSha,
                    loading = false,
                    isBinary = isBin,
                    binaryBytes = previewBytes,
                )
            )
        }
        if (!isBin) {
            restoreEditorDraftIfPresent(repo.fullName, state.selectedBranch, path, baseText)
        }
        return
    }

    val remote = state.remoteTree.firstOrNull { it.path == path && it.type == "blob" }
    if (remote == null) {
        _uiState.update {
            it.copy(
                editorSession = EditorSessionState(
                    path = path,
                    originalContent = "",
                    openedBaseSha = capturedBaseSha,
                    loading = false,
                )
            )
        }
        return
    }

    _uiState.update {
        it.copy(
            editorSession = EditorSessionState(
                path = path,
                openedBaseSha = remote.sha,
                loading = true,
            )
        )
    }
    viewModelScope.launch {
        try {
            val bytes = blobCache[remote.sha] ?: api.getBlobContent(repo.owner.login, repo.name, remote.sha)
                .also { putBlobCache(remote.sha, it) }
            val live = _uiState.value
            if (live.selectedRepo?.fullName != repo.fullName ||
                live.selectedBranch != state.selectedBranch ||
                live.editorSession?.path != path
            ) return@launch
            val isBin = UnifiedDiffGenerator.isBinary(bytes)
            val baseText = if (isBin) "" else bytes.decodeToString()
            val savedDraft = if (!isBin) {
                withContext(Dispatchers.IO) {
                    draftMutex.withLock {
                        draftStore.loadEditorDraft(repo.fullName, state.selectedBranch, path)
                    }
                }
            } else {
                null
            }
            val liveAfterDraft = _uiState.value
            if (liveAfterDraft.selectedRepo?.fullName != repo.fullName ||
                liveAfterDraft.selectedBranch != state.selectedBranch ||
                liveAfterDraft.editorSession?.path != path
            ) return@launch
            val restoredDraftText = savedDraft?.content?.takeIf { it != baseText }
            _uiState.update {
                it.copy(
                    editorSession = EditorSessionState(
                        path = path,
                        originalContent = baseText,
                        draftContent = restoredDraftText,
                        openedBaseSha = savedDraft?.openedBaseSha ?: remote.sha,
                        loading = false,
                        isBinary = isBin,
                        binaryBytes = if (isBin && path.substringAfterLast('.', "").lowercase() in RASTER_IMAGE_EXTENSIONS && bytes.size <= 10 * 1024 * 1024) {
                            bytes
                        } else {
                            null
                        },
                    ),
                    snackbarMessage = if (restoredDraftText != null) {
                        "Restored unsaved draft for $path"
                    } else {
                        it.snackbarMessage
                    },
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _uiState.update {
                it.copy(
                    editorSession = EditorSessionState(
                        path = path,
                        openedBaseSha = remote.sha,
                        loading = false,
                        error = e.message ?: "Failed to load file",
                    )
                )
            }
        }
    }
}

fun CommitShipViewModel.createNewFileInEditor(rawPath: String, initialContent: String = "") {
    try {
        val normalized = ZipArchiveImporter.validateAndNormalizePath(rawPath, isDirectory = false)
        if (normalized.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "File path cannot be blank") }
            return
        }
        if (ZipArchiveImporter.isSensitiveOrBuildArtifact(normalized)) {
            _uiState.update {
                it.copy(snackbarMessage = "Blocked sensitive or build artifact path: $normalized")
            }
            return
        }
        _uiState.update { s ->
            val baseSha = StagingStateReducer.resolveOpenedBaseSha(
                path = normalized,
                stagedBaseShas = s.stagedBaseShas,
                remoteTree = s.remoteTree,
            )
            s.copy(
                explicitDeletions = s.explicitDeletions - normalized,
                openEditorTabs = if (normalized in s.openEditorTabs) s.openEditorTabs else s.openEditorTabs + normalized,
                recentFiles = (listOf(normalized) + s.recentFiles.filterNot { it == normalized }).take(10),
                editorSession = EditorSessionState(
                    path = normalized,
                    originalContent = initialContent,
                    openedBaseSha = baseSha,
                    loading = false,
                ),
            )
        }
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        _uiState.update { it.copy(snackbarMessage = e.message ?: "Invalid file path") }
    }
}

fun CommitShipViewModel.closeEditorTab(path: String) {
    val remaining = _uiState.value.openEditorTabs.filterNot { it == path }
    val currentPath = _uiState.value.editorSession?.path
    _uiState.update {
        it.copy(
            openEditorTabs = remaining,
            editorSession = if (currentPath == path) null else it.editorSession,
            zenMode = if (remaining.isEmpty()) false else it.zenMode,
        )
    }
    if (currentPath == path && remaining.isNotEmpty()) {
        openFileInEditor(remaining.last())
    }
}

fun CommitShipViewModel.toggleZenMode() {
    _uiState.update { it.copy(zenMode = !it.zenMode) }
}


internal fun CommitShipViewModel.restoreEditorDraftIfPresent(
    repoFullName: String,
    branch: String,
    path: String,
    baseText: String,
) {
    viewModelScope.launch {
        val savedDraft = withContext(Dispatchers.IO) {
            draftMutex.withLock {
                draftStore.loadEditorDraft(repoFullName, branch, path)
            }
        } ?: return@launch
        if (savedDraft.content == baseText) return@launch
        _uiState.update { current ->
            val session = current.editorSession
            if (current.selectedRepo?.fullName == repoFullName &&
                current.selectedBranch == branch &&
                session != null &&
                session.path == path &&
                !session.hasUnsavedChanges
            ) {
                current.copy(
                    editorSession = session.copy(
                        draftContent = savedDraft.content,
                        openedBaseSha = savedDraft.openedBaseSha ?: session.openedBaseSha,
                    ),
                    snackbarMessage = "Restored unsaved draft for $path",
                )
            } else {
                current
            }
        }
    }
}

fun CommitShipViewModel.updateEditorDraft(path: String, content: String) {
    val stateNow = _uiState.value
    val repo = stateNow.selectedRepo ?: return
    val branch = stateNow.selectedBranch
    val session = stateNow.editorSession?.takeIf { it.path == path } ?: return
    val draftValue = if (content == session.originalContent) null else content
    _uiState.update { current ->
        val active = current.editorSession
        if (active != null && active.path == path) {
            current.copy(editorSession = active.copy(draftContent = draftValue))
        } else {
            current
        }
    }
    editorDraftSaveJob?.cancel()
    editorDraftSaveJob = viewModelScope.launch(Dispatchers.IO) {
        delay(350L)
        draftMutex.withLock {
            val payload = draftValue?.let {
                PersistedEditorDraft(
                    path = path,
                    content = it,
                    openedBaseSha = session.openedBaseSha,
                )
            }
            draftStore.saveEditorDraft(repo.fullName, branch, payload)
        }
    }
}

fun CommitShipViewModel.discardEditorDraft(path: String) {
    val stateNow = _uiState.value
    val repo = stateNow.selectedRepo
    val branch = stateNow.selectedBranch
    editorDraftSaveJob?.cancel()
    _uiState.update { current ->
        val active = current.editorSession
        if (active != null && active.path == path) {
            current.copy(editorSession = active.copy(draftContent = null))
        } else {
            current
        }
    }
    if (repo != null) {
        viewModelScope.launch(Dispatchers.IO) {
            draftMutex.withLock {
                draftStore.saveEditorDraft(repo.fullName, branch, null)
            }
        }
    }
}

fun CommitShipViewModel.saveEditorContent(path: String, content: String) {
    try {
        val rules = if (_uiState.value.safetyGuards.preserveExecutableMode) _uiState.value.repoDefaults.executableRules else emptyList()
        val staged = ZipArchiveImporter.stageSingleFile(
            repoPath = path,
            bytes = content.toByteArray(Charsets.UTF_8),
            executableRules = rules,
        )
        _uiState.update { state ->
            StagingStateReducer.applyEditorSave(
                state = state,
                stagedFile = staged,
                savedContent = content,
            )
        }
        discardEditorDraft(path)
        persistCurrentStagingDraft()
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        _uiState.update { it.copy(snackbarMessage = "Save failed: ${e.message}") }
    }
}

fun CommitShipViewModel.stageFileDeletion(path: String) {
    discardEditorDraft(path)
    _uiState.update { state ->
        StagingStateReducer.applyFileDeletion(state = state, path = path)
    }
    persistCurrentStagingDraft()
}

fun CommitShipViewModel.closeEditor() {
    _uiState.update { it.copy(editorSession = null, zenMode = false) }
}

fun CommitShipViewModel.openDiffViewer(item: FileDiffItem) {
    val snap = _uiState.value
    val repo = snap.selectedRepo ?: return
    val branch = snap.selectedBranch
    _uiState.update { it.copy(diffViewer = DiffViewerState(item = item, loading = true)) }

    viewModelScope.launch {
        try {
            val oldBytes: ByteArray? = item.remoteEntry?.let { remote ->
                blobCache[remote.sha] ?: api.getBlobContent(repo.owner.login, repo.name, remote.sha)
                    .also { putBlobCache(remote.sha, it) }
            }
            val newBytes: ByteArray? = item.localFile?.content
            val diff = withContext(Dispatchers.Default) {
                UnifiedDiffGenerator.generate(oldBytes, newBytes)
            }
            val live = _uiState.value
            if (live.selectedRepo?.fullName != repo.fullName ||
                live.selectedBranch != branch ||
                live.diffViewer?.item?.path != item.path
            ) return@launch
            _uiState.update {
                it.copy(diffViewer = DiffViewerState(item = item, loading = false, result = diff))
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _uiState.update {
                it.copy(
                    diffViewer = DiffViewerState(
                        item = item,
                        loading = false,
                        error = e.message ?: "Failed to load diff",
                    )
                )
            }
        }
    }
}

fun CommitShipViewModel.closeDiffViewer() {
    _uiState.update { it.copy(diffViewer = null) }
}

fun CommitShipViewModel.renameEditorFile(oldPath: String, rawNewPath: String, currentContent: String) {
    try {
        val newPath = ZipArchiveImporter.validateAndNormalizePath(rawNewPath.trim(), isDirectory = false)
        if (newPath.isEmpty() || newPath.endsWith("/")) {
            _uiState.update { it.copy(snackbarMessage = "Invalid destination file path") }
            return
        }
        if (ZipArchiveImporter.isSensitiveOrBuildArtifact(newPath)) {
            _uiState.update { it.copy(snackbarMessage = "Blocked sensitive or build artifact path: $newPath") }
            return
        }
        if (newPath == oldPath) return

        val state = _uiState.value
        val existedRemotely = state.remoteTree.any { it.type == "blob" && it.path == oldPath }
        val newRemoteSha = state.remoteTree.firstOrNull { it.type == "blob" && it.path == newPath }?.sha
        val bytes = currentContent.toByteArray(Charsets.UTF_8)
        val rules = if (state.safetyGuards.preserveExecutableMode) state.repoDefaults.executableRules else emptyList()
        val staged = ZipArchiveImporter.stageSingleFile(
            repoPath = newPath,
            bytes = bytes,
            executableRules = rules,
            blockSensitiveFiles = state.safetyGuards.secretBlocklistEnabled,
        )

        discardEditorDraft(oldPath)
        _uiState.update { current ->
            val updatedStaged = current.stagedFiles.toMutableMap()
            updatedStaged.remove(oldPath)
            updatedStaged[newPath] = staged

            val updatedBaseShas = current.stagedBaseShas.toMutableMap()
            if (!existedRemotely) {
                updatedBaseShas.remove(oldPath)
            }
            if (!updatedBaseShas.containsKey(newPath)) {
                updatedBaseShas[newPath] = newRemoteSha
            }

            val updatedDeletions = current.explicitDeletions.toMutableSet()
            updatedDeletions.remove(newPath)
            if (existedRemotely) {
                updatedDeletions.add(oldPath)
            }

            val updatedTabs = current.openEditorTabs.map { if (it == oldPath) newPath else it }.distinct()
            val secretFindings = if (current.safetyGuards.secretBlocklistEnabled) SecretContentScanner.scanAll(updatedStaged) else emptyMap()
            val updatedSession = current.editorSession?.takeIf { it.path == oldPath }?.copy(
                path = newPath,
                originalContent = currentContent,
                draftContent = null,
                openedBaseSha = updatedBaseShas[newPath],
            )

            StagingStateReducer.recomputeDiff(
                current.copy(
                    stagingOrigin = if (current.stagingOrigin == StagingOrigin.NONE) StagingOrigin.PARTIAL_FILES_OR_EDITOR else current.stagingOrigin,
                    stagedFiles = updatedStaged,
                    stagedBaseShas = updatedBaseShas,
                    explicitDeletions = updatedDeletions,
                    openEditorTabs = updatedTabs,
                    editorSession = updatedSession,
                    secretContentFindings = secretFindings,
                    excludedPaths = current.excludedPaths - newPath + secretFindings.keys,
                    snackbarMessage = "Staged rename: $oldPath → $newPath",
                )
            )
        }
        persistCurrentStagingDraft()
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        _uiState.update { it.copy(snackbarMessage = "Rename failed: ${e.message}") }
    }
}
