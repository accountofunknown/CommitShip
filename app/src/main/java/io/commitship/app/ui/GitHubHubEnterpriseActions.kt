package io.commitship.app.ui

import android.content.Context
import io.commitship.core.github.createDependabotBumpPr
import io.commitship.core.github.deleteEnvironmentSecret
import io.commitship.core.github.deleteOrgSecret
import io.commitship.core.github.deleteRepository
import io.commitship.core.github.downloadBranchArchive
import io.commitship.core.github.enqueuePrInMergeQueue
import io.commitship.core.github.fetchCommitPatchOrDiff
import io.commitship.core.github.fetchPrPatchOrDiff
import io.commitship.core.github.getPrMergeQueueStatus
import io.commitship.core.github.listEnvironmentSecrets
import io.commitship.core.github.listOrgSecrets
import io.commitship.core.github.listReleaseAttestations
import io.commitship.core.github.listStarLists
import io.commitship.core.github.upsertEnvironmentSecret
import io.commitship.core.github.upsertOrgSecret
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// --- Star Lists, PR Merge Queue, Env/Org Secrets, Attestations, Dependabot Bump PR, Patch/Archive ---

fun GitHubHubController.loadStarListsAction() {
    scope.launch {
        try {
            val lists = extApi.listStarLists()
            _state.update { it.copy(starLists = lists) }
            onSnackbar("Loaded ${lists.size} Star List(s)")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Star Lists unavailable: ${e.message}")
        }
    }
}

fun GitHubHubController.loadPrMergeQueueAction(prNumber: Int) {
    val repo = currentRepo() ?: return
    scope.launch {
        try {
            val info = extApi.getPrMergeQueueStatus(repo.owner.login, repo.name, prNumber)
            _state.update { it.copy(prMergeQueue = info) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _state.update { it.copy(prMergeQueue = null) }
        }
    }
}

fun GitHubHubController.enqueuePrMergeQueueAction(prNumber: Int) {
    val repo = currentRepo() ?: return
    scope.launch {
        try {
            val info = extApi.enqueuePrInMergeQueue(repo.owner.login, repo.name, prNumber)
            _state.update { it.copy(prMergeQueue = info) }
            onSnackbar("PR #$prNumber enqueued in merge queue${info.position?.let { " (#$it)" }.orEmpty()}")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Merge queue enqueue failed: ${e.message}")
        }
    }
}

fun GitHubHubController.loadEnvironmentSecretsAction(environmentName: String) {
    val repo = currentRepo() ?: return
    if (environmentName.isBlank()) return
    scope.launch {
        try {
            val secrets = extApi.listEnvironmentSecrets(repo.owner.login, repo.name, environmentName)
            _state.update { it.copy(actionsSecrets = secrets) }
            onSnackbar("Loaded ${secrets.size} secret(s) for env '$environmentName'")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Failed to load env secrets: ${e.message}")
        }
    }
}

fun GitHubHubController.upsertEnvironmentSecretAction(
    environmentName: String,
    name: String,
    value: String,
) {
    val repo = currentRepo() ?: return
    if (environmentName.isBlank() || name.isBlank() || value.isBlank()) return
    scope.launch {
        try {
            extApi.upsertEnvironmentSecret(repo.owner.login, repo.name, environmentName, name, value)
            onSnackbar("Saved encrypted env secret ${name.trim().uppercase()} ($environmentName)")
            loadEnvironmentSecretsAction(environmentName)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Failed to save env secret: ${e.message}")
        }
    }
}

fun GitHubHubController.deleteEnvironmentSecretAction(environmentName: String, name: String) {
    val repo = currentRepo() ?: return
    if (environmentName.isBlank() || name.isBlank()) return
    scope.launch {
        try {
            extApi.deleteEnvironmentSecret(repo.owner.login, repo.name, environmentName, name)
            onSnackbar("Deleted env secret $name ($environmentName)")
            loadEnvironmentSecretsAction(environmentName)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Failed to delete env secret: ${e.message}")
        }
    }
}

fun GitHubHubController.loadOrgSecretsAction(org: String) {
    val targetOrg = org.trim().ifBlank { currentRepo()?.owner?.login.orEmpty() }
    if (targetOrg.isBlank()) return
    scope.launch {
        try {
            val secrets = extApi.listOrgSecrets(targetOrg)
            _state.update { it.copy(actionsSecrets = secrets) }
            onSnackbar("Loaded ${secrets.size} org secret(s) for $targetOrg")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Failed to load org secrets: ${e.message}")
        }
    }
}

fun GitHubHubController.upsertOrgSecretAction(org: String, name: String, value: String) {
    val targetOrg = org.trim().ifBlank { currentRepo()?.owner?.login.orEmpty() }
    if (targetOrg.isBlank() || name.isBlank() || value.isBlank()) return
    scope.launch {
        try {
            extApi.upsertOrgSecret(targetOrg, name, value)
            onSnackbar("Saved encrypted org secret ${name.trim().uppercase()} ($targetOrg)")
            loadOrgSecretsAction(targetOrg)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Failed to save org secret: ${e.message}")
        }
    }
}

fun GitHubHubController.deleteOrgSecretAction(org: String, name: String) {
    val targetOrg = org.trim().ifBlank { currentRepo()?.owner?.login.orEmpty() }
    if (targetOrg.isBlank() || name.isBlank()) return
    scope.launch {
        try {
            extApi.deleteOrgSecret(targetOrg, name)
            onSnackbar("Deleted org secret $name ($targetOrg)")
            loadOrgSecretsAction(targetOrg)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Failed to delete org secret: ${e.message}")
        }
    }
}

fun GitHubHubController.checkReleaseAttestationsAction(subjectDigest: String) {
    val repo = currentRepo() ?: return
    if (subjectDigest.isBlank()) return
    scope.launch {
        try {
            val attestations = extApi.listReleaseAttestations(repo.owner.login, repo.name, subjectDigest)
            _state.update { it.copy(releaseAttestations = attestations) }
            onSnackbar(
                if (attestations.isEmpty()) "No Sigstore attestations found for digest"
                else "Verified ${attestations.size} release attestation(s)",
            )
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Attestation lookup failed: ${e.message}")
        }
    }
}

fun GitHubHubController.createDependabotBumpPrAction(
    alertNumber: Int,
    packageName: String,
    patchedVersion: String,
) {
    val repo = currentRepo() ?: return
    val base = currentBranch().ifBlank { repo.defaultBranch }
    scope.launch {
        try {
            val pr = extApi.createDependabotBumpPr(
                owner = repo.owner.login,
                repo = repo.name,
                alertNumber = alertNumber,
                packageName = packageName,
                patchedVersion = patchedVersion,
                baseBranch = base,
            )
            onSnackbar("Opened Dependabot bump PR #${pr.number} for $packageName → $patchedVersion")
            refreshPullRequests()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Create Bump PR failed: ${e.message}")
        }
    }
}

fun GitHubHubController.exportCommitPatchOrDiffAction(sha: String, asDiff: Boolean) {
    val repo = currentRepo() ?: return
    scope.launch {
        try {
            val text = extApi.fetchCommitPatchOrDiff(repo.owner.login, repo.name, sha, asDiff)
            val ext = if (asDiff) ".diff" else ".patch"
            _state.update { it.copy(exportedPatchPreview = text.take(16_000)) }
            onSnackbar("Fetched ${sha.take(7)}$ext (${text.length} chars)")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Export failed: ${e.message}")
        }
    }
}

fun GitHubHubController.exportPrPatchOrDiffAction(prNumber: Int, asDiff: Boolean) {
    val repo = currentRepo() ?: return
    scope.launch {
        try {
            val text = extApi.fetchPrPatchOrDiff(repo.owner.login, repo.name, prNumber, asDiff)
            val ext = if (asDiff) ".diff" else ".patch"
            _state.update { it.copy(exportedPatchPreview = text.take(16_000)) }
            onSnackbar("Fetched PR #$prNumber$ext (${text.length} chars)")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Export failed: ${e.message}")
        }
    }
}

fun GitHubHubController.exportBranchArchiveAction(context: Context, ref: String, tarball: Boolean) {
    val repo = currentRepo() ?: return
    val branch = ref.ifBlank { currentBranch().ifBlank { repo.defaultBranch } }
    scope.launch {
        try {
            val bytes = extApi.downloadBranchArchive(repo.owner.login, repo.name, branch, tarball = tarball)
            val ext = if (tarball) "tar.gz" else "zip"
            val safeRef = branch.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val file = withContext(Dispatchers.IO) {
                val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                File(dir, "${repo.name}-$safeRef.$ext").apply { writeBytes(bytes) }
            }
            val sizeKb = (bytes.size / 1024).coerceAtLeast(1)
            _state.update { it.copy(exportedArchiveNote = "Saved ${file.name} (${sizeKb} KB) in app exports") }
            onSnackbar("Downloaded ${file.name} (${sizeKb} KB)")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Archive download failed: ${e.message}")
        }
    }
}

fun GitHubHubController.deleteCurrentRepoAction() {
    val repo = currentRepo() ?: return
    scope.launch {
        try {
            extApi.deleteRepository(repo.owner.login, repo.name)
            onSnackbar("Deleted repository ${repo.fullName}")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Delete repo failed: ${e.message}")
        }
    }
}
