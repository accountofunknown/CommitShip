package io.commitship.app.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.viewModelScope
import io.commitship.core.git.SecretContentScanner
import io.commitship.core.git.StagedFile
import io.commitship.core.git.UnifiedDiffGenerator
import io.commitship.core.git.ZipArchiveImporter
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


fun CommitShipViewModel.confirmPendingZipUnwrap(unwrap: Boolean) {
    val pending = _uiState.value.pendingZipUnwrap ?: return
    _uiState.update { it.copy(pendingZipUnwrap = null) }
    importZipFromUri(pending.uri, unwrapOverride = unwrap)
}

fun CommitShipViewModel.dismissPendingZipUnwrap() {
    _uiState.update { it.copy(pendingZipUnwrap = null) }
}

fun CommitShipViewModel.importZipFromUri(uri: Uri, unwrapOverride: Boolean? = null) {
    val app = getApplication<Application>()
    viewModelScope.launch {
        _uiState.update { it.copy(workspaceLoading = true) }
        try {
            val fileName = resolveDisplayName(app, uri) ?: "archive.zip"
            val stateNow = _uiState.value
            val targetRepoFullName = stateNow.selectedRepo?.fullName
            val targetBranch = stateNow.selectedBranch
            val rules = if (stateNow.safetyGuards.preserveExecutableMode) stateNow.repoDefaults.executableRules else emptyList()
            val remoteTopFolders = stateNow.remoteTree
                .mapNotNull { entry ->
                    val slash = entry.path.indexOf('/')
                    if (slash > 0) entry.path.substring(0, slash) else null
                }
                .toSet()
            val trackedRemotePaths = stateNow.remoteTree
                .asSequence()
                .filter { it.type == "blob" }
                .map { it.path }
                .toSet()

            val remoteGitIgnoreFiles = linkedMapOf<String, String>()
            stateNow.selectedRepo?.let { repo ->
                val giEntries = stateNow.remoteTree
                    .filter { it.type == "blob" && (it.path == ".gitignore" || it.path.endsWith("/.gitignore")) }
                    .sortedBy { it.path.count { ch -> ch == '/' } }
                    .take(10)
                for (entry in giEntries) {
                    val content = try {
                        val bytes = blobCache[entry.sha]
                            ?: api.getBlobContent(repo.owner.login, repo.name, entry.sha)
                                .also { putBlobCache(entry.sha, it) }
                        if (UnifiedDiffGenerator.isBinary(bytes)) null else bytes.decodeToString()
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        null
                    }
                    if (!content.isNullOrBlank()) {
                        val dir = if (entry.path == ".gitignore") "" else entry.path.removeSuffix("/.gitignore")
                        remoteGitIgnoreFiles[dir] = content
                    }
                }
            }

            val shouldUnwrap = unwrapOverride ?: false
            val importResult = withContext(Dispatchers.IO) {
                app.contentResolver.openInputStream(uri)?.use { stream ->
                    ZipArchiveImporter.importZip(
                        inputStream = stream,
                        executableRules = rules,
                        existingRemoteTopFolders = remoteTopFolders,
                        unwrapSingleTopFolder = shouldUnwrap,
                        blockSensitiveFiles = stateNow.safetyGuards.secretBlocklistEnabled,
                        repoGitIgnoreFiles = remoteGitIgnoreFiles,
                        trackedRemotePaths = trackedRemotePaths,
                    )
                } ?: error("Unable to open selected ZIP archive")
            }

            if (_uiState.value.selectedRepo?.fullName != targetRepoFullName ||
                _uiState.value.selectedBranch != targetBranch
            ) {
                return@launch
            }

            // Ask before unwrapping when a ZIP has a single top-level folder that doesn't exist yet in the repo
            val candidateFolder = importResult.candidateTopFolder
            if (unwrapOverride == null && candidateFolder != null) {
                val samplePaths = importResult.files.keys.take(3).toList()
                _uiState.update {
                    it.copy(
                        workspaceLoading = false,
                        pendingZipUnwrap = PendingZipUnwrap(
                            uri = uri,
                            fileName = fileName,
                            candidateFolder = candidateFolder,
                            samplePaths = samplePaths,
                        ),
                    )
                }
                return@launch
            }

            val note = buildString {
                if (importResult.unwrappedRootFolder != null) {
                    append("Unwrapped ${importResult.unwrappedRootFolder}/")
                }
                if (importResult.ignoredCount > 0) {
                    if (isNotEmpty()) append(" · ")
                    append("Ignored ${importResult.ignoredCount} metadata/.gitignore files")
                }
            }.ifBlank { null }

            _uiState.update { state ->
                StagingStateReducer.applyZipImport(
                    state = state,
                    importResult = importResult,
                    fileName = fileName,
                    unwrappedNote = note,
                )
            }
            persistCurrentStagingDraft()
        } catch (oom: OutOfMemoryError) {
            _uiState.update {
                it.copy(
                    workspaceLoading = false,
                    snackbarMessage = "ZIP archive is too large for device memory. Try a smaller ZIP or stage individual files.",
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _uiState.update {
                it.copy(
                    workspaceLoading = false,
                    snackbarMessage = "ZIP import error: ${e.message}",
                )
            }
        }
    }
}

fun CommitShipViewModel.prepareSingleFiles(uris: List<Uri>) {
    if (uris.isEmpty()) return
    val app = getApplication<Application>()
    val pending = uris.map { uri ->
        val name = resolveDisplayName(app, uri) ?: "file"
        val suggestedPath = name
        PendingSingleFile(uri = uri, displayName = name, targetRepoPath = suggestedPath)
    }
    _uiState.update { it.copy(pendingSingleFiles = pending) }
}

fun CommitShipViewModel.dismissPendingSingleFiles() {
    _uiState.update { it.copy(pendingSingleFiles = emptyList()) }
}

fun CommitShipViewModel.confirmSingleFiles(entries: List<PendingSingleFile>) {
    val app = getApplication<Application>()
    val snap = _uiState.value
    val targetRepoFullName = snap.selectedRepo?.fullName
    val targetBranch = snap.selectedBranch
    viewModelScope.launch {
        _uiState.update { it.copy(pendingSingleFiles = emptyList(), workspaceLoading = true) }
        try {
            val guards = _uiState.value.safetyGuards
            val rules = if (guards.preserveExecutableMode) _uiState.value.repoDefaults.executableRules else emptyList()
            val (newFiles, blockedPaths, newSecretFindings) = withContext(Dispatchers.IO) {
                val map = linkedMapOf<String, StagedFile>()
                val blocked = mutableListOf<String>()
                val readBuffer = ByteArray(8192)
                for (entry in entries) {
                    val normalized = ZipArchiveImporter.validateAndNormalizePath(
                        entry.targetRepoPath,
                        isDirectory = false,
                    )
                    if (guards.secretBlocklistEnabled && ZipArchiveImporter.isSensitiveOrBuildArtifact(normalized)) {
                        blocked.add(normalized)
                        continue
                    }
                    val bytes = app.contentResolver.openInputStream(entry.uri)?.use { stream ->
                        val baos = ByteArrayOutputStream()
                        var total = 0L
                        while (true) {
                            val read = stream.read(readBuffer)
                            if (read == -1) break
                            total += read
                            if (total > ZipArchiveImporter.DEFAULT_MAX_SINGLE_FILE_BYTES) {
                                error("${entry.displayName} exceeds 15 MB single-file limit")
                            }
                            baos.write(readBuffer, 0, read)
                        }
                        baos.toByteArray()
                    } ?: error("Cannot read ${entry.displayName}")
                    val staged = ZipArchiveImporter.stageSingleFile(
                        repoPath = normalized,
                        bytes = bytes,
                        executableRules = rules,
                    )
                    map[staged.path] = staged
                }
                val secrets = if (guards.secretBlocklistEnabled) SecretContentScanner.scanAll(map) else emptyMap()
                Triple(map, blocked, secrets)
            }
            if (_uiState.value.selectedRepo?.fullName != targetRepoFullName ||
                _uiState.value.selectedBranch != targetBranch
            ) {
                return@launch
            }
            if (newFiles.isEmpty()) {
                _uiState.update {
                    it.copy(
                        workspaceLoading = false,
                        skippedSensitivePaths = (it.skippedSensitivePaths + blockedPaths).distinct(),
                        snackbarMessage = "Blocked ${blockedPaths.size} sensitive/build file(s): ${blockedPaths.joinToString(", ")}",
                    )
                }
                return@launch
            }
            val remoteShaByPath = _uiState.value.remoteTree
                .filter { it.type == "blob" }
                .associate { it.path to it.sha }
            val merged = _uiState.value.stagedFiles + newFiles
            val mergedBaseShas = _uiState.value.stagedBaseShas.toMutableMap().apply {
                for (path in newFiles.keys) {
                    if (!containsKey(path)) put(path, remoteShaByPath[path])
                }
            }
            _uiState.update {
                StagingStateReducer.recomputeDiff(
                    it.copy(
                        stagingOrigin = if (it.stagingOrigin == StagingOrigin.FULL_ZIP_IMPORT) {
                            StagingOrigin.FULL_ZIP_IMPORT
                        } else {
                            StagingOrigin.PARTIAL_FILES_OR_EDITOR
                        },
                        stagedFiles = merged,
                        stagedBaseShas = mergedBaseShas,
                        skippedSensitivePaths = (it.skippedSensitivePaths + blockedPaths).distinct(),
                        secretContentFindings = it.secretContentFindings + newSecretFindings,
                        excludedPaths = it.excludedPaths + newSecretFindings.keys,
                        sourceLabel = "${merged.size} staged file(s)",
                        unwrappedFolderNote = null,
                        workspaceLoading = false,
                        snackbarMessage = when {
                            newSecretFindings.isNotEmpty() -> "Flagged ${newSecretFindings.size} file(s) with possible secrets — unchecked for review"
                            blockedPaths.isNotEmpty() -> "Blocked ${blockedPaths.size} sensitive/build file(s)"
                            else -> it.snackbarMessage
                        },
                    )
                )
            }
            persistCurrentStagingDraft()
        } catch (oom: OutOfMemoryError) {
            _uiState.update {
                it.copy(
                    workspaceLoading = false,
                    snackbarMessage = "Selected file is too large for device memory.",
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _uiState.update {
                it.copy(
                    workspaceLoading = false,
                    snackbarMessage = "File staging error: ${e.message}",
                )
            }
        }
    }
}

fun CommitShipViewModel.exportStagedFilesToZip(uri: Uri) {
    val app = getApplication<Application>()
    val files = _uiState.value.stagedFiles
    if (files.isEmpty()) {
        _uiState.update { it.copy(snackbarMessage = "No staged files to export") }
        return
    }
    viewModelScope.launch {
        try {
            withContext(Dispatchers.IO) {
                app.contentResolver.openOutputStream(uri)?.use { out ->
                    ZipOutputStream(out).use { zos ->
                        for ((path, staged) in files.toSortedMap()) {
                            zos.putNextEntry(ZipEntry(path))
                            zos.write(staged.content)
                            zos.closeEntry()
                        }
                    }
                } ?: error("Unable to open destination ZIP")
            }
            _uiState.update { it.copy(snackbarMessage = "Exported ${files.size} staged file(s) to ZIP") }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _uiState.update { it.copy(snackbarMessage = "Export failed: ${e.message}") }
        }
    }
}


private fun resolveDisplayName(context: Context, uri: Uri): String? {
    return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
    }
}
