package io.commitship.app.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.commitship.app.data.RepoPreferencesStore
import io.commitship.app.data.DraftSaveResult
import io.commitship.app.data.PersistedEditorDraft
import io.commitship.app.data.StagingDraftStore
import io.commitship.app.data.ThemePreference
import io.commitship.app.security.SecureTokenStore
import io.commitship.core.git.ChangeType
import io.commitship.core.git.FileDiffItem
import io.commitship.core.git.SecretContentScanner
import io.commitship.core.git.StagedFile
import io.commitship.core.git.StaleEditDetector
import io.commitship.core.git.SyncMode
import io.commitship.core.git.UnifiedDiffGenerator
import io.commitship.core.git.ZipArchiveImporter
import io.commitship.core.github.AtomicCommitOrchestrator
import io.commitship.core.github.AtomicCommitOutcome
import io.commitship.core.github.AtomicCommitRequest
import io.commitship.core.github.CommitStage
import io.commitship.core.github.CreateReleaseRequest
import io.commitship.core.github.GitHubApiClient
import io.commitship.core.github.GitHubExtendedApi
import io.commitship.core.github.GitHubRepo
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class CommitShipViewModel(application: Application) : AndroidViewModel(application) {

    private val tokenStore = SecureTokenStore(application)
    private val prefsStore = RepoPreferencesStore(application)
    private val draftStore = StagingDraftStore(application)
    private val draftMutex = Mutex()
    private var editorDraftSaveJob: Job? = null
    private val api = GitHubApiClient(tokenProvider = { tokenStore.getToken() })
    private val extApi = GitHubExtendedApi(api)
    private val orchestrator = AtomicCommitOrchestrator(api)

    private val blobCache = HashMap<String, ByteArray>()
    private var workspaceJob: Job? = null
    private var releasesJob: Job? = null

    private val _uiState = MutableStateFlow(
        CommitShipUiState(
            themePreference = prefsStore.getThemePreference(),
            hasToken = tokenStore.hasToken(),
            showSettingsAuth = !tokenStore.hasToken(),
        )
    )
    val uiState: StateFlow<CommitShipUiState> = _uiState.asStateFlow()

    val hub = GitHubHubController(
        scope = viewModelScope,
        api = api,
        extApi = extApi,
        currentRepo = { _uiState.value.selectedRepo },
        currentBranch = { _uiState.value.selectedBranch },
        onSnackbar = { msg -> _uiState.update { it.copy(snackbarMessage = msg) } },
        onRefreshRepos = { refreshAccountAndRepos() },
        onRefreshBranchesAndTree = { loadWorkspaceForCurrentRepo() },
        onRefreshReleasesAndCi = { refreshReleasesAndCi() },
    )

    init {
        if (tokenStore.hasToken()) {
            refreshAccountAndRepos()
        }
    }

    fun cycleTheme() {
        val next = when (_uiState.value.themePreference) {
            ThemePreference.SYSTEM -> ThemePreference.DARK
            ThemePreference.DARK -> ThemePreference.LIGHT
            ThemePreference.LIGHT -> ThemePreference.SYSTEM
        }
        prefsStore.setThemePreference(next)
        _uiState.update { it.copy(themePreference = next) }
    }

    fun setActiveTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
        if (_uiState.value.selectedRepo != null) {
            when (tab) {
                AppTab.RELEASES_CI -> {
                    refreshReleasesAndCi()
                    hub.refreshWorkflows()
                }
                AppTab.HUB -> hub.refreshActiveSection()
                else -> Unit
            }
        }
    }

    fun openSettings(open: Boolean) {
        _uiState.update { it.copy(showSettingsAuth = open, authError = null) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun updateRepoSearch(query: String) {
        _uiState.update { it.copy(repoSearchQuery = query) }
    }

    fun signInWithToken(rawToken: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(authLoading = true, authError = null) }
            try {
                tokenStore.saveToken(rawToken)
                val user = api.getAuthenticatedUser()
                _uiState.update {
                    it.copy(
                        hasToken = true,
                        currentUser = user,
                        authLoading = false,
                        showSettingsAuth = false,
                        snackbarMessage = "Signed in as @${user.login}",
                    )
                }
                refreshReposInternal()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                tokenStore.clearToken()
                _uiState.update {
                    it.copy(
                        hasToken = false,
                        currentUser = null,
                        authLoading = false,
                        authError = e.message ?: "Authentication failed",
                    )
                }
            }
        }
    }

    fun signOut() {
        workspaceJob?.cancel()
        releasesJob?.cancel()
        tokenStore.clearToken()
        blobCache.clear()
        hub.resetAll()
        viewModelScope.launch(Dispatchers.IO) { draftMutex.withLock { draftStore.clearAllDrafts() } }
        _uiState.update {
            CommitShipUiState(
                themePreference = it.themePreference,
                hasToken = false,
                showSettingsAuth = true,
                snackbarMessage = "Signed out and wiped encrypted token",
            )
        }
    }

    fun refreshAccountAndRepos() {
        viewModelScope.launch {
            _uiState.update { it.copy(reposLoading = true) }
            try {
                val user = api.getAuthenticatedUser()
                _uiState.update { it.copy(currentUser = user, hasToken = true) }
                refreshReposInternal()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        reposLoading = false,
                        snackbarMessage = "Failed to connect to GitHub: ${e.message}",
                    )
                }
            }
        }
    }

    private suspend fun refreshReposInternal() {
        _uiState.update { it.copy(reposLoading = true) }
        try {
            val repos = api.listAllRepos()
            _uiState.update { it.copy(repos = repos, reposLoading = false) }

            val topRepos = repos.take(10)
            val ciPairs = withContext(Dispatchers.IO) {
                topRepos.map { repo ->
                    async {
                        val latest = runCatching {
                            api.listWorkflowRuns(repo.owner.login, repo.name, perPage = 1).firstOrNull()
                        }.getOrNull()
                        repo.fullName to latest
                    }
                }.awaitAll()
            }
            _uiState.update { state ->
                state.copy(latestCiByRepo = state.latestCiByRepo + ciPairs.toMap())
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _uiState.update {
                it.copy(
                    reposLoading = false,
                    snackbarMessage = "Could not load repositories: ${e.message}",
                )
            }
        }
    }

    fun selectRepo(repo: GitHubRepo) {
        workspaceJob?.cancel()
        releasesJob?.cancel()
        val defaults = prefsStore.getRepoDefaults(repo.fullName, fallbackBranch = repo.defaultBranch)
        blobCache.clear()
        _uiState.update {
            it.copy(
                selectedRepo = repo,
                branches = emptyList(),
                selectedBranch = defaults.targetBranch,
                baseCommitSha = null,
                baseTreeSha = null,
                remoteTree = emptyList(),
                remoteTreeTruncated = false,
                repoDefaults = defaults,
                activeTab = AppTab.STAGE_DIFF,
                stagingOrigin = StagingOrigin.NONE,
                pruneArmedForZip = false,
                stagedFiles = emptyMap(),
                stagedBaseShas = emptyMap(),
                stalePaths = emptySet(),
                explicitDeletions = emptySet(),
                excludedPaths = emptySet(),
                editorSession = null,
                openEditorTabs = emptyList(),
                zenMode = false,
                skippedSensitivePaths = emptyList(),
                diffResult = null,
                diffViewer = null,
                sourceLabel = null,
                unwrappedFolderNote = null,
                commits = emptyList(),
                tags = emptyList(),
                releases = emptyList(),
                workflowRuns = emptyList(),
            )
        }
        restoreStagingDraftAsync(repo.fullName, defaults.targetBranch)
        hub.resetForRepoChange()
        loadWorkspaceForCurrentRepo()
        refreshReleasesAndCi()
    }

    fun selectBranch(branchName: String) {
        val repo = _uiState.value.selectedRepo ?: return
        val updatedDefaults = _uiState.value.repoDefaults.copy(targetBranch = branchName)
        prefsStore.saveRepoDefaults(repo.fullName, updatedDefaults)
        _uiState.update {
            it.copy(
                selectedBranch = branchName,
                baseCommitSha = null,
                baseTreeSha = null,
                remoteTree = emptyList(),
                remoteTreeTruncated = false,
                stagingOrigin = StagingOrigin.NONE,
                pruneArmedForZip = false,
                stagedFiles = emptyMap(),
                stagedBaseShas = emptyMap(),
                stalePaths = emptySet(),
                explicitDeletions = emptySet(),
                excludedPaths = emptySet(),
                skippedSensitivePaths = emptyList(),
                diffResult = null,
                sourceLabel = null,
                unwrappedFolderNote = null,
                editorSession = null,
                repoDefaults = updatedDefaults,
            )
        }
        restoreStagingDraftAsync(repo.fullName, branchName)
        loadRemoteTree(repo, branchName)
    }

    fun updateSyncMode(mode: SyncMode) {
        val repo = _uiState.value.selectedRepo ?: return
        if (mode == SyncMode.SYNC_AND_PRUNE) {
            if (_uiState.value.remoteTreeTruncated) {
                _uiState.update {
                    it.copy(snackbarMessage = "Sync + Prune is disabled while remote tree is truncated")
                }
                return
            }
            if (_uiState.value.stagingOrigin != StagingOrigin.FULL_ZIP_IMPORT) {
                _uiState.update {
                    it.copy(snackbarMessage = "Sync + Prune is only enabled after a full ZIP import")
                }
                return
            }
        }
        val updated = _uiState.value.repoDefaults.copy(syncModeName = mode.name)
        prefsStore.saveRepoDefaults(repo.fullName, updated)
        _uiState.update {
            StagingStateReducer.recomputeDiff(
                it.copy(
                    repoDefaults = updated,
                    pruneArmedForZip = mode == SyncMode.SYNC_AND_PRUNE,
                )
            )
        }
    }

    fun updateRepoRules(
        managedFolders: List<String>,
        protectedPaths: List<String>,
        executableRules: List<String>,
    ) {
        val repo = _uiState.value.selectedRepo ?: return
        val updated = _uiState.value.repoDefaults.copy(
            managedFolders = managedFolders.map { it.trim() }.filter { it.isNotEmpty() },
            protectedPaths = protectedPaths.map { it.trim() }.filter { it.isNotEmpty() },
            executableRules = executableRules.map { it.trim() }.filter { it.isNotEmpty() },
        )
        prefsStore.saveRepoDefaults(repo.fullName, updated)
        _uiState.update {
            StagingStateReducer.recomputeDiff(
                it.copy(
                    repoDefaults = updated,
                    snackbarMessage = "Saved rules for ${repo.name}",
                )
            )
        }
    }

    fun refreshRemoteTree() {
        val repo = _uiState.value.selectedRepo ?: return
        loadRemoteTree(repo, _uiState.value.selectedBranch)
    }

    fun clearStagedFiles() {
        _uiState.update {
            it.copy(
                stagingOrigin = StagingOrigin.NONE,
                pruneArmedForZip = false,
                stagedFiles = emptyMap(),
                stagedBaseShas = emptyMap(),
                stalePaths = emptySet(),
                explicitDeletions = emptySet(),
                excludedPaths = emptySet(),
                skippedSensitivePaths = emptyList(),
                secretContentFindings = emptyMap(),
                pendingZipUnwrap = null,
                diffResult = null,
                sourceLabel = null,
                unwrappedFolderNote = null,
                snackbarMessage = "Cleared staged files",
            )
        }
        persistCurrentStagingDraft()
    }

    private fun loadWorkspaceForCurrentRepo() {
        val repo = _uiState.value.selectedRepo ?: return
        workspaceJob?.cancel()
        workspaceJob = viewModelScope.launch {
            _uiState.update { it.copy(workspaceLoading = true) }
            try {
                val branches = api.listAllBranches(repo.owner.login, repo.name)
                if (_uiState.value.selectedRepo?.fullName != repo.fullName) return@launch
                val targetBranch = _uiState.value.selectedBranch.takeIf { current ->
                    branches.any { it.name == current }
                } ?: repo.defaultBranch
                _uiState.update {
                    it.copy(
                        branches = branches,
                        selectedBranch = targetBranch,
                    )
                }
                loadRemoteTreeSuspend(repo, targetBranch)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (_uiState.value.selectedRepo?.fullName != repo.fullName) return@launch
                _uiState.update {
                    it.copy(
                        workspaceLoading = false,
                        snackbarMessage = "Failed to load branches: ${e.message}",
                    )
                }
            }
        }
    }

    private fun loadRemoteTree(repo: GitHubRepo, branch: String) {
        workspaceJob?.cancel()
        workspaceJob = viewModelScope.launch {
            _uiState.update { it.copy(workspaceLoading = true) }
            try {
                loadRemoteTreeSuspend(repo, branch)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (_uiState.value.selectedRepo?.fullName != repo.fullName) return@launch
                _uiState.update {
                    it.copy(
                        workspaceLoading = false,
                        snackbarMessage = "Failed to fetch tree: ${e.message}",
                    )
                }
            }
        }
    }

    private suspend fun loadRemoteTreeSuspend(repo: GitHubRepo, branch: String) {
        val headSha = api.getBranchHeadSha(repo.owner.login, repo.name, branch)
        val treeSha = api.getCommitTreeSha(repo.owner.login, repo.name, headSha)
        val snapshot = api.getRecursiveTree(repo.owner.login, repo.name, treeSha)
        if (_uiState.value.selectedRepo?.fullName != repo.fullName || _uiState.value.selectedBranch != branch) {
            return
        }
        val currentBaseShas = _uiState.value.stagedBaseShas
        val detectedStale = StaleEditDetector.detectStalePaths(currentBaseShas, snapshot.entries)
        _uiState.update {
            StagingStateReducer.recomputeDiff(
                it.copy(
                    baseCommitSha = headSha,
                    baseTreeSha = treeSha,
                    remoteTree = snapshot.entries,
                    remoteTreeTruncated = snapshot.truncated,
                    pruneArmedForZip = if (snapshot.truncated) false else it.pruneArmedForZip,
                    stalePaths = detectedStale,
                    excludedPaths = it.excludedPaths + detectedStale,
                    workspaceLoading = false,
                    snackbarMessage = when {
                        snapshot.truncated -> "Remote tree truncated by GitHub; Sync + Prune disabled for safety"
                        detectedStale.isNotEmpty() -> "${detectedStale.size} staged file(s) changed remotely and were unchecked for review"
                        else -> it.snackbarMessage
                    },
                )
            )
        }
    }

    fun confirmPendingZipUnwrap(unwrap: Boolean) {
        val pending = _uiState.value.pendingZipUnwrap ?: return
        _uiState.update { it.copy(pendingZipUnwrap = null) }
        importZipFromUri(pending.uri, unwrapOverride = unwrap)
    }

    fun dismissPendingZipUnwrap() {
        _uiState.update { it.copy(pendingZipUnwrap = null) }
    }

    fun importZipFromUri(uri: Uri, unwrapOverride: Boolean? = null) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            _uiState.update { it.copy(workspaceLoading = true) }
            try {
                val fileName = resolveDisplayName(app, uri) ?: "archive.zip"
                val stateNow = _uiState.value
                val rules = stateNow.repoDefaults.executableRules
                val remoteTopFolders = stateNow.remoteTree
                    .mapNotNull { entry ->
                        val slash = entry.path.indexOf('/')
                        if (slash > 0) entry.path.substring(0, slash) else null
                    }
                    .toSet()

                val remoteGitIgnoreFiles = linkedMapOf<String, String>()
                stateNow.selectedRepo?.let { repo ->
                    val giEntries = stateNow.remoteTree
                        .filter { it.type == "blob" && (it.path == ".gitignore" || it.path.endsWith("/.gitignore")) }
                        .sortedBy { it.path.count { ch -> ch == '/' } }
                        .take(10)
                    for (entry in giEntries) {
                        val content = runCatching {
                            val bytes = blobCache[entry.sha]
                                ?: api.getBlobContent(repo.owner.login, repo.name, entry.sha)
                                    .also { blobCache[entry.sha] = it }
                            if (UnifiedDiffGenerator.isBinary(bytes)) null else bytes.decodeToString()
                        }.getOrNull()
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
                            repoGitIgnoreFiles = remoteGitIgnoreFiles,
                        )
                    } ?: error("Unable to open selected ZIP archive")
                }

                // Ask before unwrapping when a ZIP has a single top-level folder that doesn't exist yet in the repo
                if (unwrapOverride == null && importResult.candidateTopFolder != null) {
                    val samplePaths = importResult.files.keys.take(3).toList()
                    _uiState.update {
                        it.copy(
                            workspaceLoading = false,
                            pendingZipUnwrap = PendingZipUnwrap(
                                uri = uri,
                                fileName = fileName,
                                candidateFolder = importResult.candidateTopFolder!!,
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

    fun prepareSingleFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val app = getApplication<Application>()
        val pending = uris.map { uri ->
            val name = resolveDisplayName(app, uri) ?: "file"
            val suggestedPath = name
            PendingSingleFile(uri = uri, displayName = name, targetRepoPath = suggestedPath)
        }
        _uiState.update { it.copy(pendingSingleFiles = pending) }
    }

    fun dismissPendingSingleFiles() {
        _uiState.update { it.copy(pendingSingleFiles = emptyList()) }
    }

    fun confirmSingleFiles(entries: List<PendingSingleFile>) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            _uiState.update { it.copy(pendingSingleFiles = emptyList(), workspaceLoading = true) }
            try {
                val rules = _uiState.value.repoDefaults.executableRules
                val (newFiles, blockedPaths) = withContext(Dispatchers.IO) {
                    val map = linkedMapOf<String, StagedFile>()
                    val blocked = mutableListOf<String>()
                    for (entry in entries) {
                        val normalized = ZipArchiveImporter.validateAndNormalizePath(
                            entry.targetRepoPath,
                            isDirectory = false,
                        )
                        if (ZipArchiveImporter.isSensitiveOrBuildArtifact(normalized)) {
                            blocked.add(normalized)
                            continue
                        }
                        val bytes = app.contentResolver.openInputStream(entry.uri)?.use { it.readBytes() }
                            ?: error("Cannot read ${entry.displayName}")
                        if (bytes.size > ZipArchiveImporter.DEFAULT_MAX_SINGLE_FILE_BYTES) {
                            error("${entry.displayName} exceeds 15 MB single-file limit")
                        }
                        val staged = ZipArchiveImporter.stageSingleFile(
                            repoPath = normalized,
                            bytes = bytes,
                            executableRules = rules,
                        )
                        map[staged.path] = staged
                    }
                    map to blocked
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
                val newSecretFindings = SecretContentScanner.scanAll(newFiles)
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

    fun toggleFileIncluded(path: String) {
        val current = _uiState.value.diffResult ?: return
        val updatedExcluded = _uiState.value.excludedPaths.toMutableSet()
        val updatedItems = current.items.map { item ->
            if (item.path == path && item.changeType != ChangeType.UNCHANGED) {
                val nowIncluded = !item.included
                if (nowIncluded) {
                    updatedExcluded.remove(path)
                } else {
                    updatedExcluded.add(path)
                }
                item.copy(included = nowIncluded)
            } else {
                item
            }
        }
        _uiState.update {
            it.copy(
                excludedPaths = updatedExcluded,
                diffResult = current.copy(items = updatedItems),
            )
        }
        persistCurrentStagingDraft()
    }

    fun openFileInEditor(path: String) {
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
            _uiState.update {
                it.copy(
                    editorSession = EditorSessionState(
                        path = path,
                        originalContent = baseText,
                        openedBaseSha = capturedBaseSha,
                        loading = false,
                        isBinary = isBin,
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
                    .also { blobCache[remote.sha] = it }
                if (_uiState.value.selectedRepo?.fullName != repo.fullName) return@launch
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

    fun createNewFileInEditor(rawPath: String, initialContent: String = "") {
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
            _uiState.update { it.copy(snackbarMessage = e.message ?: "Invalid file path") }
        }
    }

    fun closeEditorTab(path: String) {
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

    fun toggleZenMode() {
        _uiState.update { it.copy(zenMode = !it.zenMode) }
    }

    fun exportStagedFilesToZip(uri: Uri) {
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

    private fun restoreEditorDraftIfPresent(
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

    fun updateEditorDraft(path: String, content: String) {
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

    fun discardEditorDraft(path: String) {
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

    fun saveEditorContent(path: String, content: String) {
        try {
            val rules = _uiState.value.repoDefaults.executableRules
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
            _uiState.update { it.copy(snackbarMessage = "Save failed: ${e.message}") }
        }
    }

    fun stageFileDeletion(path: String) {
        discardEditorDraft(path)
        _uiState.update { state ->
            StagingStateReducer.applyFileDeletion(state = state, path = path)
        }
        persistCurrentStagingDraft()
    }

    fun closeEditor() {
        _uiState.update { it.copy(editorSession = null, zenMode = false) }
    }

    fun openDiffViewer(item: FileDiffItem) {
        val repo = _uiState.value.selectedRepo ?: return
        _uiState.update { it.copy(diffViewer = DiffViewerState(item = item, loading = true)) }

        viewModelScope.launch {
            try {
                val oldBytes: ByteArray? = item.remoteEntry?.let { remote ->
                    blobCache[remote.sha] ?: api.getBlobContent(repo.owner.login, repo.name, remote.sha)
                        .also { blobCache[remote.sha] = it }
                }
                val newBytes: ByteArray? = item.localFile?.content
                val diff = withContext(Dispatchers.Default) {
                    UnifiedDiffGenerator.generate(oldBytes, newBytes)
                }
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

    fun closeDiffViewer() {
        _uiState.update { it.copy(diffViewer = null) }
    }

    fun openCommitSheet() {
        _uiState.update { it.copy(commitSheet = CommitSheetState(visible = true)) }
    }

    fun closeCommitSheet() {
        if (_uiState.value.commitSheet.running) return
        _uiState.update { it.copy(commitSheet = CommitSheetState(visible = false)) }
    }

    fun executeAtomicCommit(
        title: String,
        body: String,
        createNewBranch: Boolean,
        newBranchName: String,
        openPullRequest: Boolean,
    ) {
        val state = _uiState.value
        val repo = state.selectedRepo ?: return
        val baseCommitSha = state.baseCommitSha ?: return
        val baseTreeSha = state.baseTreeSha ?: return
        val selectedItems = state.diffResult?.items?.filter {
            it.included && it.changeType != ChangeType.UNCHANGED
        }.orEmpty()

        if (selectedItems.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "Select at least one changed file") }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    commitSheet = CommitSheetState(
                        visible = true,
                        running = true,
                        stage = CommitStage.CheckingHead,
                    )
                )
            }
            try {
                val outcome = orchestrator.commitAndPush(
                    request = AtomicCommitRequest(
                        owner = repo.owner.login,
                        repo = repo.name,
                        baseBranch = state.selectedBranch,
                        baseCommitSha = baseCommitSha,
                        baseTreeSha = baseTreeSha,
                        commitTitle = title,
                        commitBody = body,
                        selectedChanges = selectedItems,
                        createNewBranchName = if (createNewBranch) newBranchName else null,
                        openPullRequest = createNewBranch && openPullRequest,
                    ),
                    onStage = { stage ->
                        _uiState.update {
                            it.copy(commitSheet = it.commitSheet.copy(stage = stage))
                        }
                    },
                )
                _uiState.update {
                    it.copy(
                        commitSheet = CommitSheetState(
                            visible = true,
                            running = false,
                            outcome = outcome,
                        )
                    )
                }
                if (outcome is AtomicCommitOutcome.Success) {
                    if (createNewBranch) {
                        val updatedBranches = runCatching {
                            api.listAllBranches(repo.owner.login, repo.name)
                        }.getOrNull()
                        if (updatedBranches != null && _uiState.value.selectedRepo?.fullName == repo.fullName) {
                            _uiState.update { it.copy(branches = updatedBranches) }
                        }
                    }
                    _uiState.update { current ->
                        StagingStateReducer.applyPostPushCleanup(
                            state = current,
                            pushedItems = selectedItems,
                        )
                    }
                    persistCurrentStagingDraft()
                    loadRemoteTree(repo, state.selectedBranch)
                    refreshReleasesAndCi()
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        commitSheet = CommitSheetState(
                            visible = true,
                            running = false,
                            error = e.message ?: "Push failed",
                        )
                    )
                }
            }
        }
    }

    fun refreshReleasesAndCi() {
        val repo = _uiState.value.selectedRepo ?: return
        val branch = _uiState.value.selectedBranch
        releasesJob?.cancel()
        releasesJob = viewModelScope.launch {
            _uiState.update { it.copy(releasesLoading = true) }
            try {
                val (commits, tags, releases, runs) = withContext(Dispatchers.IO) {
                    val c = async { runCatching { api.listCommits(repo.owner.login, repo.name, branch) }.getOrDefault(emptyList()) }
                    val t = async { runCatching { api.listTags(repo.owner.login, repo.name) }.getOrDefault(emptyList()) }
                    val r = async { runCatching { api.listReleases(repo.owner.login, repo.name) }.getOrDefault(emptyList()) }
                    val w = async { runCatching { api.listWorkflowRuns(repo.owner.login, repo.name) }.getOrDefault(emptyList()) }
                    Quadruple(c.await(), t.await(), r.await(), w.await())
                }
                if (_uiState.value.selectedRepo?.fullName != repo.fullName) return@launch
                _uiState.update {
                    it.copy(
                        commits = commits,
                        tags = tags,
                        releases = releases,
                        workflowRuns = runs,
                        releasesLoading = false,
                        latestCiByRepo = it.latestCiByRepo + (repo.fullName to runs.firstOrNull()),
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (_uiState.value.selectedRepo?.fullName != repo.fullName) return@launch
                _uiState.update {
                    it.copy(
                        releasesLoading = false,
                        snackbarMessage = "Refresh failed: ${e.message}",
                    )
                }
            }
        }
    }

    fun createTagAndRelease(
        tagName: String,
        releaseTitle: String,
        releaseNotes: String,
        createGitHubRelease: Boolean,
        asDraft: Boolean,
        asPrerelease: Boolean,
    ) {
        val state = _uiState.value
        val repo = state.selectedRepo ?: return
        val expectedSha = state.baseCommitSha ?: state.commits.firstOrNull()?.sha

        viewModelScope.launch {
            _uiState.update { it.copy(releasesLoading = true) }
            try {
                val liveHeadSha = api.getBranchHeadSha(repo.owner.login, repo.name, state.selectedBranch)
                if (expectedSha != null && liveHeadSha != expectedSha) {
                    _uiState.update {
                        it.copy(
                            releasesLoading = false,
                            snackbarMessage = "Branch ${state.selectedBranch} moved to ${liveHeadSha.take(7)} on GitHub. Refreshed — review and retry tagging.",
                        )
                    }
                    loadRemoteTree(repo, state.selectedBranch)
                    refreshReleasesAndCi()
                    return@launch
                }

                api.createAnnotatedTagAndRef(
                    owner = repo.owner.login,
                    repo = repo.name,
                    tagName = tagName.trim(),
                    message = releaseTitle.ifBlank { tagName.trim() },
                    targetCommitSha = liveHeadSha,
                )

                if (createGitHubRelease) {
                    try {
                        api.createRelease(
                            owner = repo.owner.login,
                            repo = repo.name,
                            request = CreateReleaseRequest(
                                tagName = tagName.trim(),
                                targetCommitish = state.selectedBranch,
                                name = releaseTitle.ifBlank { tagName.trim() },
                                body = releaseNotes,
                                draft = asDraft,
                                prerelease = asPrerelease,
                            ),
                        )
                    } catch (releaseErr: Exception) {
                        if (releaseErr is CancellationException) throw releaseErr
                        _uiState.update {
                            it.copy(
                                snackbarMessage = "Created Git tag ${tagName.trim()} at ${liveHeadSha.take(7)}, but GitHub Release failed: ${releaseErr.message}",
                            )
                        }
                        refreshReleasesAndCi()
                        return@launch
                    }
                }
                _uiState.update {
                    it.copy(
                        snackbarMessage = if (createGitHubRelease) {
                            "Created tag ${tagName.trim()} at ${liveHeadSha.take(7)} & GitHub Release"
                        } else {
                            "Created Git tag ${tagName.trim()} at ${liveHeadSha.take(7)}"
                        }
                    )
                }
                refreshReleasesAndCi()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        releasesLoading = false,
                        snackbarMessage = "Tag/Release error: ${e.message}",
                    )
                }
            }
        }
    }

    private fun persistCurrentStagingDraft() {
        val snapshot = _uiState.value
        val repo = snapshot.selectedRepo ?: return
        val branch = snapshot.selectedBranch
        viewModelScope.launch(Dispatchers.IO) {
            val result = draftMutex.withLock {
                draftStore.saveStagingDraft(
                    repoFullName = repo.fullName,
                    branch = branch,
                    stagingOrigin = snapshot.stagingOrigin,
                    sourceLabel = snapshot.sourceLabel,
                    unwrappedFolderNote = snapshot.unwrappedFolderNote,
                    skippedSensitivePaths = snapshot.skippedSensitivePaths,
                    stagedFiles = snapshot.stagedFiles,
                    stagedBaseShas = snapshot.stagedBaseShas,
                    explicitDeletions = snapshot.explicitDeletions,
                    excludedPaths = snapshot.excludedPaths,
                    openEditorTabs = snapshot.openEditorTabs,
                )
            }
            if (result == DraftSaveResult.SKIPPED_TOO_LARGE) {
                _uiState.update {
                    it.copy(
                        snackbarMessage = "Staged files exceed 40 MB draft limit — changes won't auto-restore if the app is closed",
                    )
                }
            }
        }
    }

    private fun restoreStagingDraftAsync(repoFullName: String, branch: String) {
        viewModelScope.launch {
            val restored = withContext(Dispatchers.IO) {
                draftMutex.withLock {
                    draftStore.loadStagingDraft(repoFullName, branch)
                }
            } ?: return@launch
            if (_uiState.value.selectedRepo?.fullName != repoFullName || _uiState.value.selectedBranch != branch) {
                return@launch
            }
            if (_uiState.value.stagedFiles.isNotEmpty() || _uiState.value.explicitDeletions.isNotEmpty()) {
                return@launch
            }
            val secretFindings = SecretContentScanner.scanAll(restored.stagedFiles)
            _uiState.update { current ->
                val detectedStale = if (current.remoteTree.isNotEmpty()) {
                    StaleEditDetector.detectStalePaths(restored.stagedBaseShas, current.remoteTree)
                } else {
                    emptySet()
                }
                StagingStateReducer.recomputeDiff(
                    current.copy(
                        stagingOrigin = restored.stagingOrigin,
                        pruneArmedForZip = false,
                        sourceLabel = restored.sourceLabel,
                        unwrappedFolderNote = restored.unwrappedFolderNote,
                        skippedSensitivePaths = restored.skippedSensitivePaths,
                        secretContentFindings = secretFindings,
                        stagedFiles = restored.stagedFiles,
                        stagedBaseShas = restored.stagedBaseShas,
                        stalePaths = detectedStale,
                        explicitDeletions = restored.explicitDeletions,
                        excludedPaths = restored.excludedPaths + detectedStale + secretFindings.keys,
                        openEditorTabs = restored.openEditorTabs,
                        snackbarMessage = "Restored ${restored.stagedFiles.size} staged file(s) from saved draft",
                    )
                )
            }
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }

    private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
