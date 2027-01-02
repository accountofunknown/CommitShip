package io.commitship.app.ui

import io.commitship.core.github.GitHubTransferClient
import io.commitship.core.github.GitWikiClient
import io.commitship.core.github.deleteActionsSecret
import io.commitship.core.github.extractStepSummaryFromLog
import io.commitship.core.github.listActionsSecrets
import io.commitship.core.github.putActionsSecret
import io.commitship.core.github.summarizeZipEntries
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// --- Actions Secrets (SealedBox), Wiki (Git Smart HTTP), Release Asset Upload, Artifact ZIP & Raw Job Logs ---

fun GitHubHubController.refreshActionsSecrets() {
    val repo = currentRepo() ?: return
    scope.launch {
        val list = try {
            extApi.listActionsSecrets(repo.owner.login, repo.name)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            emptyList()
        }
        _state.update { it.copy(actionsSecrets = list) }
    }
}

fun GitHubHubController.putActionsSecretAction(name: String, plainValue: String) {
    val repo = currentRepo() ?: return
    if (name.isBlank() || plainValue.isBlank()) return
    scope.launch {
        try {
            extApi.putActionsSecret(repo.owner.login, repo.name, name.trim(), plainValue)
            onSnackbar("Encrypted & saved secret ${name.trim().uppercase()}")
            refreshActionsSecrets()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Save secret failed: ${e.message}")
        }
    }
}

fun GitHubHubController.deleteActionsSecretAction(name: String) {
    val repo = currentRepo() ?: return
    scope.launch {
        try {
            extApi.deleteActionsSecret(repo.owner.login, repo.name, name)
            onSnackbar("Deleted secret $name")
            refreshActionsSecrets()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Delete secret failed: ${e.message}")
        }
    }
}

fun GitHubHubController.loadRepoWiki(tokenProvider: () -> String?) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(wikiLoading = true, wikiError = null) }
        try {
            val snap = GitWikiClient(
                tokenProvider = tokenProvider,
                apiBaseUrlProvider = { api.activeApiBaseUrl() },
            ).loadWiki(repo.owner.login, repo.name)
            _state.update { it.copy(wikiSnapshot = snap, wikiLoading = false) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _state.update { it.copy(wikiLoading = false, wikiError = e.message ?: "Wiki load failed") }
        }
    }
}

fun GitHubHubController.saveRepoWikiPage(
    tokenProvider: () -> String?,
    filename: String,
    content: String,
    commitMessage: String,
    authorName: String,
    authorEmail: String,
) {
    val repo = currentRepo() ?: return
    val snap = _state.value.wikiSnapshot ?: return
    scope.launch {
        _state.update { it.copy(wikiLoading = true, wikiError = null) }
        try {
            GitWikiClient(
                tokenProvider = tokenProvider,
                apiBaseUrlProvider = { api.activeApiBaseUrl() },
            ).saveWikiPage(
                owner = repo.owner.login,
                repo = repo.name,
                snapshot = snap,
                filename = filename,
                newContent = content,
                commitMessage = commitMessage,
                authorName = authorName.ifBlank { repo.owner.login },
                authorEmail = authorEmail.ifBlank { "${repo.owner.login}@users.noreply.github.com" },
            )
            onSnackbar("Wiki page saved & pushed")
            loadRepoWiki(tokenProvider)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _state.update { it.copy(wikiLoading = false, wikiError = e.message) }
            onSnackbar("Wiki push failed: ${e.message}")
        }
    }
}

fun GitHubHubController.uploadReleaseAssetAction(
    tokenProvider: () -> String?,
    releaseId: Long,
    fileName: String,
    contentType: String,
    bytes: ByteArray,
) {
    val repo = currentRepo() ?: return
    scope.launch {
        try {
            GitHubTransferClient(
                tokenProvider = tokenProvider,
                apiBaseUrlProvider = { api.activeApiBaseUrl() },
            ).uploadReleaseAsset(
                owner = repo.owner.login,
                repo = repo.name,
                releaseId = releaseId,
                fileName = fileName,
                contentType = contentType,
                bytes = bytes,
            )
            onSnackbar("Uploaded release asset $fileName")
            onRefreshReleasesAndCi()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Asset upload failed: ${e.message}")
        }
    }
}

fun GitHubHubController.downloadRawJobLogsAction(tokenProvider: () -> String?, jobId: Long) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(rawJobLogLoading = true, rawJobLogText = null, jobStepSummary = null) }
        try {
            val logs = GitHubTransferClient(
                tokenProvider = tokenProvider,
                apiBaseUrlProvider = { api.activeApiBaseUrl() },
            ).downloadRawJobLogs(repo.owner.login, repo.name, jobId)
            _state.update { it.copy(rawJobLogLoading = false, rawJobLogText = logs, jobStepSummary = extractStepSummaryFromLog(logs)) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _state.update { it.copy(rawJobLogLoading = false, rawJobLogText = "Log download failed: ${e.message}") }
        }
    }
}

fun GitHubHubController.inspectArtifactZipAction(tokenProvider: () -> String?, artifactId: Long, artifactName: String) {
    val repo = currentRepo() ?: return
    scope.launch {
        try {
            val bytes = GitHubTransferClient(
                tokenProvider = tokenProvider,
                apiBaseUrlProvider = { api.activeApiBaseUrl() },
            ).downloadArtifactZip(repo.owner.login, repo.name, artifactId)
            val entries = summarizeZipEntries(bytes)
            _state.update { it.copy(lastArtifactSummary = "$artifactName (${bytes.size / 1024} KB): " + entries.joinToString(", ") { e -> "${e.name} (${e.sizeBytes / 1024} KB)" }) }
            onSnackbar("Downloaded & inspected $artifactName (${entries.size} file(s))")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Artifact download failed: ${e.message}")
        }
    }
}
