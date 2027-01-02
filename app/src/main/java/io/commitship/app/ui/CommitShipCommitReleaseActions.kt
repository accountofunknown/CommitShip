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

fun CommitShipViewModel.executeAtomicCommit(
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

fun CommitShipViewModel.refreshReleasesAndCi() {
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

fun CommitShipViewModel.createTagAndRelease(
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

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
