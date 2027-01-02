package io.commitship.app.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.viewModelScope
import io.commitship.core.github.GitHubDeepLinkParser
import io.commitship.core.github.GitHubDeepLinkTarget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Android App Links (github.com/...) and Android Share Target (Stage file / Gist).
 */
fun CommitShipViewModel.handleGitHubDeepLink(rawUrl: String?) {
    val target = GitHubDeepLinkParser.parse(rawUrl) ?: return
    if (!_uiState.value.hasToken) {
        _uiState.update { it.copy(snackbarMessage = "Sign in to open GitHub link") }
        return
    }
    when (target) {
        is GitHubDeepLinkTarget.UserProfile -> {
            setActiveTab(AppTab.EXPLORE)
            explore.setMode(ExploreMode.USERS)
            explore.submitSearch(target.username)
        }
        is GitHubDeepLinkTarget.Repo -> openDeepLinkRepo(target.owner, target.repo, AppTab.REPOS, null, null)
        is GitHubDeepLinkTarget.PullRequest -> openDeepLinkRepo(target.owner, target.repo, AppTab.HUB, HubSection.PULL_REQUESTS, null)
        is GitHubDeepLinkTarget.Issue -> openDeepLinkRepo(target.owner, target.repo, AppTab.HUB, HubSection.ISSUES, null)
        is GitHubDeepLinkTarget.Actions -> openDeepLinkRepo(target.owner, target.repo, AppTab.HUB, HubSection.ACTIONS_CI, null)
        is GitHubDeepLinkTarget.Releases -> openDeepLinkRepo(target.owner, target.repo, AppTab.HUB, HubSection.RELEASES_TAGS, null)
        is GitHubDeepLinkTarget.Discussions -> openDeepLinkRepo(target.owner, target.repo, AppTab.HUB, HubSection.DISCUSSIONS, null)
        is GitHubDeepLinkTarget.FileBlob -> openDeepLinkRepo(target.owner, target.repo, AppTab.EDITOR, null, target.path)
    }
}

private fun CommitShipViewModel.openDeepLinkRepo(
    owner: String,
    repoName: String,
    targetTab: AppTab,
    hubSection: HubSection?,
    filePath: String?,
) {
    viewModelScope.launch {
        _uiState.update { it.copy(snackbarMessage = "Opening $owner/$repoName...") }
        try {
            val item = extApi.getRepositoryAsSearchItem(owner, repoName)
            val repo = item.toGitHubRepo()
            selectRepo(repo, targetTab)
            if (hubSection != null) {
                hub.setSection(hubSection)
            }
            if (!filePath.isNullOrBlank()) {
                openFileInEditor(filePath)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _uiState.update { it.copy(snackbarMessage = "Could not open $owner/$repoName: ${e.message}") }
        }
    }
}

fun CommitShipViewModel.receiveSharedIntent(
    uris: List<Uri>,
    sharedText: String?,
    subject: String?,
) {
    val cleanText = sharedText?.takeIf { it.isNotBlank() }
    if (uris.isEmpty() && cleanText == null) return
    val app = getApplication<Application>()
    val names = uris.map { uri -> querySharedDisplayName(app, uri) ?: "shared_file" }
    _uiState.update {
        it.copy(
            pendingSharedPayload = PendingSharedPayload(
                uris = uris,
                displayNames = names,
                sharedText = cleanText,
                subject = subject?.takeIf { s -> s.isNotBlank() },
            )
        )
    }
}

fun CommitShipViewModel.dismissPendingShare() {
    _uiState.update { it.copy(pendingSharedPayload = null) }
}

fun CommitShipViewModel.stagePendingShareToCurrentRepo() {
    val payload = _uiState.value.pendingSharedPayload ?: return
    _uiState.update { it.copy(pendingSharedPayload = null) }
    if (_uiState.value.selectedRepo == null) {
        _uiState.update { it.copy(snackbarMessage = "Select a repository first to stage shared files") }
        return
    }
    if (payload.uris.size == 1 && payload.displayNames.firstOrNull()?.endsWith(".zip", ignoreCase = true) == true) {
        setActiveTab(AppTab.STAGE_DIFF)
        importZipFromUri(payload.uris.first())
        return
    }
    if (payload.uris.isNotEmpty()) {
        setActiveTab(AppTab.STAGE_DIFF)
        prepareSingleFiles(payload.uris)
        return
    }
    val text = payload.sharedText ?: return
    val defaultName = payload.subject
        ?.replace(Regex("[^A-Za-z0-9._-]"), "_")
        ?.take(40)
        ?.ifBlank { null }
        ?.let { if (it.contains('.')) it else "$it.txt" }
        ?: "shared-snippet.txt"
    createNewFileInEditor(defaultName, text)
    setActiveTab(AppTab.EDITOR)
}

fun CommitShipViewModel.createGistFromPendingShare(filename: String, isPublic: Boolean) {
    val payload = _uiState.value.pendingSharedPayload ?: return
    _uiState.update { it.copy(pendingSharedPayload = null) }
    val app = getApplication<Application>()
    viewModelScope.launch {
        try {
            val content = payload.sharedText ?: payload.uris.firstOrNull()?.let { uri ->
                withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.readBytes().decodeToString()
                    }
                }
            }
            if (content.isNullOrBlank()) {
                _uiState.update { it.copy(snackbarMessage = "Shared item has no readable text content") }
                return@launch
            }
            val cleanName = filename.trim().ifBlank { payload.displayNames.firstOrNull() ?: "snippet.txt" }
            hub.createGist(
                filename = cleanName,
                content = content,
                description = payload.subject ?: "Shared via CommitShip",
                isPublic = isPublic,
            )
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _uiState.update { it.copy(snackbarMessage = "Gist share failed: ${e.message}") }
        }
    }
}

private fun querySharedDisplayName(app: Application, uri: Uri): String? {
    return runCatching {
        app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
}
