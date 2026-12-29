package io.commitship.app.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.commitship.app.data.RepoDefaults
import io.commitship.app.data.RepoPreferencesStore
import io.commitship.app.data.ThemePreference
import io.commitship.app.security.SecureTokenStore
import io.commitship.core.git.ChangeType
import io.commitship.core.git.DiffOptions
import io.commitship.core.git.FileDiffItem
import io.commitship.core.git.RemoteTreeEntry
import io.commitship.core.git.StagedFile
import io.commitship.core.git.StaleEditDetector
import io.commitship.core.git.SyncMode
import io.commitship.core.git.TreeDiffEngine
import io.commitship.core.git.TreeDiffResult
import io.commitship.core.git.UnifiedDiffGenerator
import io.commitship.core.git.UnifiedDiffResult
import io.commitship.core.git.ZipArchiveImporter
import io.commitship.core.github.AtomicCommitOrchestrator
import io.commitship.core.github.AtomicCommitOutcome
import io.commitship.core.github.AtomicCommitRequest
import io.commitship.core.github.CommitListItem
import io.commitship.core.github.CommitStage
import io.commitship.core.github.CreateReleaseRequest
import io.commitship.core.github.GitHubApiClient
import io.commitship.core.github.GitHubBranch
import io.commitship.core.github.GitHubRelease
import io.commitship.core.github.GitHubRepo
import io.commitship.core.github.GitHubUser
import io.commitship.core.github.RepoTagItem
import io.commitship.core.github.WorkflowRun
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class StagingOrigin {
    NONE,
    FULL_ZIP_IMPORT,
    PARTIAL_FILES_OR_EDITOR,
}

enum class AppTab {
    REPOS,
    EDITOR,
    STAGE_DIFF,
    RELEASES_CI,
}

data class PendingSingleFile(
    val uri: Uri,
    val displayName: String,
    val targetRepoPath: String,
)

data class EditorSessionState(
    val path: String,
    val originalContent: String = "",
    val loading: Boolean = false,
    val isBinary: Boolean = false,
    val error: String? = null,
)

data class DiffViewerState(
    val item: FileDiffItem,
    val loading: Boolean = false,
    val result: UnifiedDiffResult? = null,
    val error: String? = null,
)

data class CommitSheetState(
    val visible: Boolean = false,
    val running: Boolean = false,
    val stage: CommitStage? = null,
    val outcome: AtomicCommitOutcome? = null,
    val error: String? = null,
)

data class CommitShipUiState(
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val activeTab: AppTab = AppTab.REPOS,
    val showSettingsAuth: Boolean = false,
    val hasToken: Boolean = false,
    val currentUser: GitHubUser? = null,
    val authLoading: Boolean = false,
    val authError: String? = null,
    // Repos tab
    val repos: List<GitHubRepo> = emptyList(),
    val reposLoading: Boolean = false,
    val repoSearchQuery: String = "",
    val latestCiByRepo: Map<String, WorkflowRun?> = emptyMap(),
    // Active workspace
    val selectedRepo: GitHubRepo? = null,
    val branches: List<GitHubBranch> = emptyList(),
    val selectedBranch: String = "main",
    val baseCommitSha: String? = null,
    val baseTreeSha: String? = null,
    val remoteTree: List<RemoteTreeEntry> = emptyList(),
    val remoteTreeTruncated: Boolean = false,
    val workspaceLoading: Boolean = false,
    val repoDefaults: RepoDefaults = RepoDefaults(),
    // Staged files & diff
    val sourceLabel: String? = null,
    val unwrappedFolderNote: String? = null,
    val skippedSensitivePaths: List<String> = emptyList(),
    val stagingOrigin: StagingOrigin = StagingOrigin.NONE,
    val stagedFiles: Map<String, StagedFile> = emptyMap(),
    val stagedBaseShas: Map<String, String?> = emptyMap(),
    val stalePaths: Set<String> = emptySet(),
    val explicitDeletions: Set<String> = emptySet(),
    val excludedPaths: Set<String> = emptySet(),
    val editorSession: EditorSessionState? = null,
    val openEditorTabs: List<String> = emptyList(),
    val recentFiles: List<String> = emptyList(),
    val zenMode: Boolean = false,
    val diffResult: TreeDiffResult? = null,
    val pendingSingleFiles: List<PendingSingleFile> = emptyList(),
    val diffViewer: DiffViewerState? = null,
    // Commit sheet
    val commitSheet: CommitSheetState = CommitSheetState(),
    // Releases & CI tab
    val commits: List<CommitListItem> = emptyList(),
    val tags: List<RepoTagItem> = emptyList(),
    val releases: List<GitHubRelease> = emptyList(),
    val workflowRuns: List<WorkflowRun> = emptyList(),
    val releasesLoading: Boolean = false,
    // Global banner
    val snackbarMessage: String? = null,
)

class CommitShipViewModel(application: Application) : AndroidViewModel(application) {

    private val tokenStore = SecureTokenStore(application)
    private val prefsStore = RepoPreferencesStore(application)
    private val api = GitHubApiClient(tokenProvider = { tokenStore.getToken() })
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
        if (tab == AppTab.RELEASES_CI && _uiState.value.selectedRepo != null) {
            refreshReleasesAndCi()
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
            val repos = api.listRepos(page = 1, perPage = 100)
            _uiState.update { it.copy(repos = repos, reposLoading = false) }

            // Fetch latest CI status dot for top 10 recently updated repos in parallel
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
        _uiState.update { it.copy(repoDefaults = updated) }
        recomputeDiff()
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
            it.copy(
                repoDefaults = updated,
                snackbarMessage = "Saved rules for ${repo.name}",
            )
        }
        recomputeDiff()
    }

    fun refreshRemoteTree() {
        val repo = _uiState.value.selectedRepo ?: return
        loadRemoteTree(repo, _uiState.value.selectedBranch)
    }

    fun clearStagedFiles() {
        _uiState.update {
            it.copy(
                stagingOrigin = StagingOrigin.NONE,
                stagedFiles = emptyMap(),
                stagedBaseShas = emptyMap(),
                stalePaths = emptySet(),
                explicitDeletions = emptySet(),
                excludedPaths = emptySet(),
                skippedSensitivePaths = emptyList(),
                diffResult = null,
                sourceLabel = null,
                unwrappedFolderNote = null,
                snackbarMessage = "Cleared staged files",
            )
        }
    }

    private fun loadWorkspaceForCurrentRepo() {
        val repo = _uiState.value.selectedRepo ?: return
        workspaceJob?.cancel()
        workspaceJob = viewModelScope.launch {
            _uiState.update { it.copy(workspaceLoading = true) }
            try {
                val branches = api.listBranches(repo.owner.login, repo.name)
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
            it.copy(
                baseCommitSha = headSha,
                baseTreeSha = treeSha,
                remoteTree = snapshot.entries,
                remoteTreeTruncated = snapshot.truncated,
                stalePaths = detectedStale,
                excludedPaths = it.excludedPaths + detectedStale,
                workspaceLoading = false,
                snackbarMessage = when {
                    snapshot.truncated -> "Remote tree truncated by GitHub; Sync + Prune disabled for safety"
                    detectedStale.isNotEmpty() -> "${detectedStale.size} staged file(s) changed remotely and were unchecked for review"
                    else -> it.snackbarMessage
                },
            )
        }
        recomputeDiff()
    }

    fun importZipFromUri(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            _uiState.update { it.copy(workspaceLoading = true) }
            try {
                val fileName = resolveDisplayName(app, uri) ?: "archive.zip"
                val rules = _uiState.value.repoDefaults.executableRules
                val remoteTopFolders = _uiState.value.remoteTree
                    .mapNotNull { entry ->
                        val slash = entry.path.indexOf('/')
                        if (slash > 0) entry.path.substring(0, slash) else null
                    }
                    .toSet()

                val importResult = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.use { stream ->
                        ZipArchiveImporter.importZip(
                            inputStream = stream,
                            executableRules = rules,
                            existingRemoteTopFolders = remoteTopFolders,
                        )
                    } ?: error("Unable to open selected ZIP archive")
                }
                val note = buildString {
                    if (importResult.unwrappedRootFolder != null) {
                        append("Unwrapped ${importResult.unwrappedRootFolder}/")
                    }
                    if (importResult.ignoredCount > 0) {
                        if (isNotEmpty()) append(" · ")
                        append("Ignored ${importResult.ignoredCount} metadata files")
                    }
                }.ifBlank { null }

                val remoteShaByPath = _uiState.value.remoteTree
                    .filter { it.type == "blob" }
                    .associate { it.path to it.sha }
                val baseShas = importResult.files.keys.associateWith { path -> remoteShaByPath[path] }
                _uiState.update {
                    it.copy(
                        stagingOrigin = StagingOrigin.FULL_ZIP_IMPORT,
                        stagedFiles = importResult.files,
                        stagedBaseShas = baseShas,
                        stalePaths = emptySet(),
                        excludedPaths = emptySet(),
                        skippedSensitivePaths = importResult.skippedSensitivePaths,
                        sourceLabel = "$fileName (${importResult.files.size} files)",
                        unwrappedFolderNote = note,
                        workspaceLoading = false,
                        snackbarMessage = if (importResult.skippedSensitivePaths.isNotEmpty()) {
                            "Blocked ${importResult.skippedSensitivePaths.size} sensitive/build file(s)"
                        } else {
                            it.snackbarMessage
                        },
                    )
                }
                recomputeDiff()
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
            val suggestedPath = if (name.endsWith(".yml") || name.endsWith(".yaml")) {
                ".github/workflows/$name"
            } else {
                name
            }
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
                val newFiles = withContext(Dispatchers.IO) {
                    val map = linkedMapOf<String, StagedFile>()
                    for (entry in entries) {
                        val bytes = app.contentResolver.openInputStream(entry.uri)?.use { it.readBytes() }
                            ?: error("Cannot read ${entry.displayName}")
                        if (bytes.size > ZipArchiveImporter.DEFAULT_MAX_SINGLE_FILE_BYTES) {
                            error("${entry.displayName} exceeds 15 MB single-file limit")
                        }
                        val staged = ZipArchiveImporter.stageSingleFile(
                            repoPath = entry.targetRepoPath,
                            bytes = bytes,
                            executableRules = rules,
                        )
                        map[staged.path] = staged
                    }
                    map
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
                    it.copy(
                        stagingOrigin = if (it.stagingOrigin == StagingOrigin.FULL_ZIP_IMPORT) {
                            StagingOrigin.FULL_ZIP_IMPORT
                        } else {
                            StagingOrigin.PARTIAL_FILES_OR_EDITOR
                        },
                        stagedFiles = merged,
                        stagedBaseShas = mergedBaseShas,
                        sourceLabel = "${merged.size} staged file(s)",
                        unwrappedFolderNote = null,
                        workspaceLoading = false,
                    )
                }
                recomputeDiff()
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
    }

    fun openFileInEditor(path: String) {
        val state = _uiState.value
        val repo = state.selectedRepo ?: return
        _uiState.update { s ->
            s.copy(
                openEditorTabs = if (path in s.openEditorTabs) s.openEditorTabs else s.openEditorTabs + path,
                recentFiles = (listOf(path) + s.recentFiles.filterNot { it == path }).take(10),
            )
        }
        val staged = state.stagedFiles[path]
        if (staged != null) {
            val isBin = UnifiedDiffGenerator.isBinary(staged.content)
            _uiState.update {
                it.copy(
                    editorSession = EditorSessionState(
                        path = path,
                        originalContent = if (isBin) "" else staged.content.decodeToString(),
                        loading = false,
                        isBinary = isBin,
                    )
                )
            }
            return
        }

        val remote = state.remoteTree.firstOrNull { it.path == path && it.type == "blob" }
        if (remote == null) {
            _uiState.update {
                it.copy(editorSession = EditorSessionState(path = path, originalContent = "", loading = false))
            }
            return
        }

        _uiState.update { it.copy(editorSession = EditorSessionState(path = path, loading = true)) }
        viewModelScope.launch {
            try {
                val bytes = blobCache[remote.sha] ?: api.getBlobContent(repo.owner.login, repo.name, remote.sha)
                    .also { blobCache[remote.sha] = it }
                if (_uiState.value.selectedRepo?.fullName != repo.fullName) return@launch
                val isBin = UnifiedDiffGenerator.isBinary(bytes)
                _uiState.update {
                    it.copy(
                        editorSession = EditorSessionState(
                            path = path,
                            originalContent = if (isBin) "" else bytes.decodeToString(),
                            loading = false,
                            isBinary = isBin,
                        )
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        editorSession = EditorSessionState(
                            path = path,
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
            _uiState.update { s ->
                s.copy(
                    explicitDeletions = s.explicitDeletions - normalized,
                    openEditorTabs = if (normalized in s.openEditorTabs) s.openEditorTabs else s.openEditorTabs + normalized,
                    recentFiles = (listOf(normalized) + s.recentFiles.filterNot { it == normalized }).take(10),
                    editorSession = EditorSessionState(path = normalized, originalContent = initialContent, loading = false),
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

    fun saveEditorContent(path: String, content: String) {
        try {
            val rules = _uiState.value.repoDefaults.executableRules
            val staged = ZipArchiveImporter.stageSingleFile(
                repoPath = path,
                bytes = content.toByteArray(Charsets.UTF_8),
                executableRules = rules,
            )
            val remoteSha = _uiState.value.remoteTree
                .firstOrNull { it.path == staged.path && it.type == "blob" }?.sha
            val merged = _uiState.value.stagedFiles + (staged.path to staged)
            val mergedBaseShas = _uiState.value.stagedBaseShas.toMutableMap().apply {
                if (!containsKey(staged.path)) put(staged.path, remoteSha)
            }
            _uiState.update {
                it.copy(
                    stagingOrigin = if (it.stagingOrigin == StagingOrigin.FULL_ZIP_IMPORT) {
                        StagingOrigin.FULL_ZIP_IMPORT
                    } else {
                        StagingOrigin.PARTIAL_FILES_OR_EDITOR
                    },
                    stagedFiles = merged,
                    stagedBaseShas = mergedBaseShas,
                    explicitDeletions = it.explicitDeletions - staged.path,
                    sourceLabel = "${merged.size} staged file(s)",
                    editorSession = EditorSessionState(
                        path = staged.path,
                        originalContent = content,
                        loading = false,
                    ),
                    snackbarMessage = "Staged edits to ${staged.path}",
                )
            }
            recomputeDiff()
        } catch (e: Exception) {
            _uiState.update { it.copy(snackbarMessage = "Save failed: ${e.message}") }
        }
    }

    fun stageFileDeletion(path: String) {
        val inRemote = _uiState.value.remoteTree.any { it.path == path && it.type == "blob" }
        _uiState.update { state ->
            state.copy(
                stagedFiles = state.stagedFiles - path,
                explicitDeletions = if (inRemote) state.explicitDeletions + path else state.explicitDeletions,
                editorSession = if (state.editorSession?.path == path) null else state.editorSession,
                snackbarMessage = if (inRemote) "Staged deletion of $path" else "Removed $path from staging",
            )
        }
        recomputeDiff()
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
                            api.listBranches(repo.owner.login, repo.name)
                        }.getOrNull()
                        if (updatedBranches != null && _uiState.value.selectedRepo?.fullName == repo.fullName) {
                            _uiState.update { it.copy(branches = updatedBranches) }
                        }
                    }
                    _uiState.update { it.copy(explicitDeletions = emptySet(), stagedBaseShas = emptyMap(), stalePaths = emptySet()) }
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
        val targetSha = state.baseCommitSha ?: state.commits.firstOrNull()?.sha ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(releasesLoading = true) }
            try {
                api.createAnnotatedTagAndRef(
                    owner = repo.owner.login,
                    repo = repo.name,
                    tagName = tagName.trim(),
                    message = releaseTitle.ifBlank { tagName.trim() },
                    targetCommitSha = targetSha,
                )
                if (createGitHubRelease) {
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
                }
                _uiState.update {
                    it.copy(
                        snackbarMessage = if (createGitHubRelease) {
                            "Created tag $tagName & GitHub Release"
                        } else {
                            "Created Git tag $tagName"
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

    private fun recomputeDiff() {
        val state = _uiState.value
        if (state.stagedFiles.isEmpty() && state.explicitDeletions.isEmpty()) {
            _uiState.update { it.copy(diffResult = null) }
            return
        }
        val canPrune = !state.remoteTreeTruncated && state.stagingOrigin == StagingOrigin.FULL_ZIP_IMPORT
        val effectiveSyncMode = if (canPrune) {
            state.repoDefaults.syncMode
        } else {
            SyncMode.UPDATE_ONLY
        }
        val effectiveProtected = (state.repoDefaults.protectedPaths + state.skippedSensitivePaths).distinct()
        val options = DiffOptions(
            syncMode = effectiveSyncMode,
            managedFolders = state.repoDefaults.managedFolders,
            protectedPaths = effectiveProtected,
            executableRules = state.repoDefaults.executableRules,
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
        _uiState.update {
            it.copy(
                excludedPaths = preservedExcluded,
                diffResult = rawResult.copy(items = mergedItems),
            )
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
