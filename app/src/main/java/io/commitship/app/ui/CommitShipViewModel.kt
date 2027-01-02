package io.commitship.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.commitship.app.data.DraftSaveResult
import io.commitship.app.data.RepoPreferencesStore
import io.commitship.app.data.SafetyGuardPreferences
import io.commitship.app.data.StagingDraftStore
import io.commitship.app.data.ThemePreference
import io.commitship.app.security.SecureTokenStore
import io.commitship.core.git.ChangeType
import io.commitship.core.git.SecretContentScanner
import io.commitship.core.git.StaleEditDetector
import io.commitship.core.git.SyncMode
import io.commitship.core.github.AtomicCommitOrchestrator
import io.commitship.core.github.AtomicCommitOutcome
import io.commitship.core.github.AtomicCommitRequest
import io.commitship.core.github.CommitStage
import io.commitship.core.github.CreateReleaseRequest
import io.commitship.core.github.GitHubApiClient
import io.commitship.core.github.GitHubExtendedApi
import io.commitship.core.github.GitHubRepo
import java.util.concurrent.atomic.AtomicLong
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class CommitShipViewModel(application: Application) : AndroidViewModel(application) {

    private val tokenStore = SecureTokenStore(application)
    fun currentToken(): String? = tokenStore.getToken()
    private val prefsStore = RepoPreferencesStore(application)
    internal val draftStore = StagingDraftStore(application)
    internal val draftMutex = Mutex()
    internal var editorDraftSaveJob: Job? = null
    internal val api = GitHubApiClient(
        tokenProvider = { tokenStore.getToken() },
        apiBaseUrlProvider = { tokenStore.getActiveApiBaseUrl() },
    )
    internal val extApi = GitHubExtendedApi(api)
    private val orchestrator = AtomicCommitOrchestrator(api)

    internal val blobCache = LinkedHashMap<String, ByteArray>(64, 0.75f, true)
    private val draftWriteVersion = AtomicLong(0L)
    private var workspaceJob: Job? = null
    private var releasesJob: Job? = null

    internal fun putBlobCache(sha: String, bytes: ByteArray) {
        blobCache[sha] = bytes
        while (blobCache.size > 64) {
            val oldestKey = blobCache.keys.firstOrNull() ?: break
            blobCache.remove(oldestKey)
        }
    }

    private val initiallyHasToken = tokenStore.hasToken()

    internal val _uiState = MutableStateFlow(
        CommitShipUiState(
            themePreference = prefsStore.getThemePreference(),
            safetyGuards = prefsStore.getSafetyGuards(),
            hasToken = initiallyHasToken,
            savedAccounts = tokenStore.listSavedAccounts(),
            activeHost = tokenStore.getActiveHost(),
            savedAccountHosts = tokenStore.listAccountHosts(),
            showSettingsAuth = !initiallyHasToken,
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

    val explore = ExploreController(
        scope = viewModelScope,
        extApi = extApi,
        onSnackbar = { msg -> _uiState.update { it.copy(snackbarMessage = msg) } },
        onRefreshMyRepos = { refreshAccountAndRepos() },
    )

    init {
        if (initiallyHasToken) {
            refreshAccountAndRepos()
        }
    }

    fun cycleTheme() {
        val next = when (_uiState.value.themePreference) {
            ThemePreference.SYSTEM -> ThemePreference.DARK
            ThemePreference.DARK -> ThemePreference.LIGHT
            ThemePreference.LIGHT -> ThemePreference.SYSTEM
        }
        setThemePreference(next)
    }

    fun setThemePreference(pref: ThemePreference) {
        prefsStore.setThemePreference(pref)
        _uiState.update { it.copy(themePreference = pref) }
    }

    fun updateSafetyGuards(guards: SafetyGuardPreferences) {
        prefsStore.setSafetyGuards(guards)
        _uiState.update { current ->
            val updatedSecrets = if (guards.secretBlocklistEnabled) {
                SecretContentScanner.scanAll(current.stagedFiles)
            } else {
                emptyMap()
            }
            val updatedStale = if (guards.staleEditGuardEnabled) {
                StaleEditDetector.detectStalePaths(current.stagedBaseShas, current.remoteTree)
            } else {
                emptySet()
            }
            StagingStateReducer.recomputeDiff(
                current.copy(
                    safetyGuards = guards,
                    secretContentFindings = updatedSecrets,
                    stalePaths = updatedStale,
                )
            )
        }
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
        val trimmed = rawToken.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(authError = "Token cannot be blank") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(authLoading = true, authError = null) }
            val previousToken = withContext(Dispatchers.IO) { tokenStore.getToken() }
            var savedNewToken = false
            try {
                withContext(Dispatchers.IO) {
                    tokenStore.saveToken(trimmed)
                }
                savedNewToken = true
                val user = api.getAuthenticatedUser()
                withContext(Dispatchers.IO) {
                    tokenStore.saveAccountToken(user.login, trimmed)
                }
                val accounts = withContext(Dispatchers.IO) { tokenStore.listSavedAccounts() }
                _uiState.update {
                    it.copy(
                        hasToken = true,
                        currentUser = user,
                        savedAccounts = accounts,
                        authLoading = false,
                        showSettingsAuth = false,
                        snackbarMessage = "Signed in as @${user.login}",
                    )
                }
                refreshReposInternal()
                hub.refreshNotifications()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (savedNewToken) {
                    withContext(Dispatchers.IO) {
                        if (!previousToken.isNullOrBlank()) {
                            tokenStore.saveToken(previousToken)
                        } else {
                            tokenStore.clearToken()
                        }
                    }
                }
                val restoredPrevious = savedNewToken && !previousToken.isNullOrBlank()
                _uiState.update {
                    it.copy(
                        hasToken = if (savedNewToken) restoredPrevious else it.hasToken,
                        currentUser = if (savedNewToken && !restoredPrevious) null else it.currentUser,
                        authLoading = false,
                        authError = e.message ?: "Authentication failed",
                    )
                }
            }
        }
    }

    fun switchAccount(login: String) {
        viewModelScope.launch {
            val switched = withContext(Dispatchers.IO) { tokenStore.switchAccount(login) }
            if (!switched) {
                _uiState.update { it.copy(snackbarMessage = "Could not load token for @$login") }
                return@launch
            }
            workspaceJob?.cancel()
            releasesJob?.cancel()
            editorDraftSaveJob?.cancel()
            draftWriteVersion.incrementAndGet()
            blobCache.clear()
            hub.resetAll()
            explore.resetAll()
            val accounts = withContext(Dispatchers.IO) { tokenStore.listSavedAccounts() }
            _uiState.update {
                CommitShipUiState(
                    themePreference = it.themePreference,
                    safetyGuards = it.safetyGuards,
                    hasToken = true,
                    savedAccounts = accounts,
                    showSettingsAuth = false,
                    snackbarMessage = "Switched account to @$login",
                )
            }
            refreshAccountAndRepos()
        }
    }

    fun removeSavedAccount(login: String) {
        viewModelScope.launch {
            val nextActive = withContext(Dispatchers.IO) { tokenStore.removeAccount(login) }
            val accounts = withContext(Dispatchers.IO) { tokenStore.listSavedAccounts() }
            if (nextActive == null) {
                signOut()
            } else {
                blobCache.clear()
                hub.resetAll()
                explore.resetAll()
                _uiState.update {
                    it.copy(
                        savedAccounts = accounts,
                        snackbarMessage = "Removed @$login · active: @$nextActive",
                    )
                }
                refreshAccountAndRepos()
            }
        }
    }

    fun setActiveHost(rawHost: String) {
        viewModelScope.launch {
            val previousHost = _uiState.value.activeHost
            val wasSignedIn = _uiState.value.hasToken
            runCatching {
                withContext(Dispatchers.IO) {
                    val displayHost = tokenStore.setActiveHost(rawHost)
                    val hostChanged = !displayHost.equals(previousHost, ignoreCase = true)
                    if (hostChanged && wasSignedIn) {
                        tokenStore.clearActiveSession()
                    }
                    displayHost to hostChanged
                }
            }.onSuccess { (displayHost, hostChanged) ->
                val hosts = withContext(Dispatchers.IO) { tokenStore.listAccountHosts() }
                if (hostChanged && wasSignedIn) {
                    workspaceJob?.cancel()
                    releasesJob?.cancel()
                    editorDraftSaveJob?.cancel()
                    draftWriteVersion.incrementAndGet()
                    blobCache.clear()
                    hub.resetAll()
                    explore.resetAll()
                    _uiState.update {
                        CommitShipUiState(
                            themePreference = it.themePreference,
                            safetyGuards = it.safetyGuards,
                            hasToken = false,
                            savedAccounts = it.savedAccounts,
                            activeHost = displayHost,
                            savedAccountHosts = hosts,
                            showSettingsAuth = true,
                            snackbarMessage = "Host set to $displayHost (HTTPS only). Sign in with a token for $displayHost.",
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            activeHost = displayHost,
                            savedAccountHosts = hosts,
                            snackbarMessage = "Active host set to $displayHost (HTTPS only)",
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(snackbarMessage = err.message ?: "Invalid HTTPS GHES host")
                }
            }
        }
    }

    fun signOut() {
        workspaceJob?.cancel()
        releasesJob?.cancel()
        editorDraftSaveJob?.cancel()
        draftWriteVersion.incrementAndGet()
        tokenStore.clearToken()
        blobCache.clear()
        hub.resetAll()
        explore.resetAll()
        viewModelScope.launch(Dispatchers.IO) { draftMutex.withLock { draftStore.clearAllDrafts() } }
        _uiState.update {
            CommitShipUiState(
                themePreference = it.themePreference,
                safetyGuards = it.safetyGuards,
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
                hub.refreshNotifications()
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
                        val latest = try {
                            api.listWorkflowRuns(repo.owner.login, repo.name, perPage = 1).firstOrNull()
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                            null
                        }
                        repo.fullName to latest
                    }
                }.awaitAll()
            }
            if (!_uiState.value.hasToken) return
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

    fun selectRepo(repo: GitHubRepo, targetTab: AppTab = AppTab.REPOS) {
        workspaceJob?.cancel()
        releasesJob?.cancel()
        editorDraftSaveJob?.cancel()
        draftWriteVersion.incrementAndGet()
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
                activeTab = targetTab,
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
                secretContentFindings = emptyMap(),
                pendingSingleFiles = emptyList(),
                pendingZipUnwrap = null,
                commitSheet = CommitSheetState(),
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
        if (targetTab == AppTab.HUB) {
            hub.refreshActiveSection()
        }
    }

    fun selectBranch(branchName: String) {
        val repo = _uiState.value.selectedRepo ?: return
        editorDraftSaveJob?.cancel()
        draftWriteVersion.incrementAndGet()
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
                secretContentFindings = emptyMap(),
                pendingSingleFiles = emptyList(),
                pendingZipUnwrap = null,
                commitSheet = CommitSheetState(),
                diffResult = null,
                diffViewer = null,
                sourceLabel = null,
                unwrappedFolderNote = null,
                editorSession = null,
                openEditorTabs = emptyList(),
                zenMode = false,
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
        val detectedStale = if (_uiState.value.safetyGuards.staleEditGuardEnabled) {
            StaleEditDetector.detectStalePaths(currentBaseShas, snapshot.entries)
        } else {
            emptySet()
        }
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
        if (state.commitSheet.running) return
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
                            if (it.selectedRepo?.fullName == repo.fullName) {
                                it.copy(commitSheet = it.commitSheet.copy(stage = stage))
                            } else {
                                it
                            }
                        }
                    },
                )
                if (_uiState.value.selectedRepo?.fullName == repo.fullName) {
                    _uiState.update {
                        it.copy(
                            commitSheet = CommitSheetState(
                                visible = true,
                                running = false,
                                outcome = outcome,
                            )
                        )
                    }
                }
                if (outcome is AtomicCommitOutcome.Success) {
                    if (createNewBranch) {
                        val updatedBranches = try {
                            api.listAllBranches(repo.owner.login, repo.name)
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                            null
                        }
                        if (updatedBranches != null && _uiState.value.selectedRepo?.fullName == repo.fullName) {
                            _uiState.update { it.copy(branches = updatedBranches) }
                        }
                    }
                    if (_uiState.value.selectedRepo?.fullName == repo.fullName &&
                        _uiState.value.selectedBranch == state.selectedBranch
                    ) {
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
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (_uiState.value.selectedRepo?.fullName == repo.fullName) {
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
    }

    fun refreshReleasesAndCi() {
        val repo = _uiState.value.selectedRepo ?: return
        val branch = _uiState.value.selectedBranch
        releasesJob?.cancel()
        releasesJob = viewModelScope.launch {
            _uiState.update { it.copy(releasesLoading = true) }
            try {
                val (commits, tags, releases, runs) = withContext(Dispatchers.IO) {
                    val c = async {
                        try { api.listCommits(repo.owner.login, repo.name, branch) }
                        catch (e: Exception) { if (e is CancellationException) throw e; emptyList() }
                    }
                    val t = async {
                        try { api.listTags(repo.owner.login, repo.name) }
                        catch (e: Exception) { if (e is CancellationException) throw e; emptyList() }
                    }
                    val r = async {
                        try { api.listReleases(repo.owner.login, repo.name) }
                        catch (e: Exception) { if (e is CancellationException) throw e; emptyList() }
                    }
                    val w = async {
                        try { api.listWorkflowRuns(repo.owner.login, repo.name) }
                        catch (e: Exception) { if (e is CancellationException) throw e; emptyList() }
                    }
                    Quadruple(c.await(), t.await(), r.await(), w.await())
                }
                val live = _uiState.value
                if (live.selectedRepo?.fullName != repo.fullName || live.selectedBranch != branch) return@launch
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
                    if (_uiState.value.selectedRepo?.fullName != repo.fullName ||
                        _uiState.value.selectedBranch != state.selectedBranch
                    ) {
                        return@launch
                    }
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

    internal fun persistCurrentStagingDraft() {
        val snapshot = _uiState.value
        val repo = snapshot.selectedRepo ?: return
        val branch = snapshot.selectedBranch
        val myVersion = draftWriteVersion.incrementAndGet()
        viewModelScope.launch(Dispatchers.IO) {
            val result = draftMutex.withLock {
                if (myVersion != draftWriteVersion.get()) {
                    return@withLock DraftSaveResult.SAVED
                }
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
            val secretFindings = if (_uiState.value.safetyGuards.secretBlocklistEnabled) {
                SecretContentScanner.scanAll(restored.stagedFiles)
            } else {
                emptyMap()
            }
            _uiState.update { current ->
                val detectedStale = if (current.safetyGuards.staleEditGuardEnabled && current.remoteTree.isNotEmpty()) {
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



    private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
