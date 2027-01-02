package io.commitship.app.ui

import io.commitship.core.github.createActionsVariable
import io.commitship.core.github.createGist
import io.commitship.core.github.deleteActionsVariable
import io.commitship.core.github.deleteGist
import io.commitship.core.github.getGistDetail
import io.commitship.core.github.getRepoLanguages
import io.commitship.core.github.getRepoTrafficClones
import io.commitship.core.github.getRepoTrafficViews
import io.commitship.core.github.listActionsVariables
import io.commitship.core.github.listCodeScanningAlerts
import io.commitship.core.github.listDependabotAlerts
import io.commitship.core.github.listRepoContributors
import io.commitship.core.github.listRepoDeployments
import io.commitship.core.github.listRepoEnvironments
import io.commitship.core.github.listUserGists
import io.commitship.core.github.requestPullRequestReviewers
import io.commitship.core.github.updateActionsVariable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// --- PR Reviewers, Actions Variables/Deployments, Repo Insights/Security, Gists ---

fun GitHubHubController.requestPrReviewers(prNumber: Int, rawUsernames: String) {
    val repo = currentRepo() ?: return
    val usernames = rawUsernames.split(',', ' ', '\n').map { it.trim().removePrefix("@") }.filter { it.isNotEmpty() }
    if (usernames.isEmpty()) return
    scope.launch {
        _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = true)) }
        try {
            extApi.requestPullRequestReviewers(repo.owner.login, repo.name, prNumber, usernames)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = false)) }
            onSnackbar("Requested review from ${usernames.joinToString(", ") { "@$it" }}")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s -> s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = false)) }
            onSnackbar("Request reviewers failed: ${e.message}")
        }
    }
}

// --- Actions Variables, Environments & Deployments ---

fun GitHubHubController.refreshDeploymentsAndVariables() {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(deploymentsLoading = true) }
        try {
            val vars = try {
                extApi.listActionsVariables(repo.owner.login, repo.name)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                emptyList()
            }
            val envs = try {
                extApi.listRepoEnvironments(repo.owner.login, repo.name)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                emptyList()
            }
            val deps = try {
                extApi.listRepoDeployments(repo.owner.login, repo.name)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                emptyList()
            }
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update {
                it.copy(
                    actionsVariables = vars,
                    environments = envs,
                    deployments = deps,
                    deploymentsLoading = false,
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { it.copy(deploymentsLoading = false) }
            onSnackbar("Actions data failed: ${e.message}")
        }
    }
}

fun GitHubHubController.saveActionsVariable(name: String, value: String, isEdit: Boolean) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            if (isEdit) {
                extApi.updateActionsVariable(repo.owner.login, repo.name, name, value)
                onSnackbar("Updated variable $name")
            } else {
                extApi.createActionsVariable(repo.owner.login, repo.name, name, value)
                onSnackbar("Created variable $name")
            }
            if (isStillCurrentRepo(repo)) refreshDeploymentsAndVariables()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Save variable failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.deleteActionsVariable(name: String) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.deleteActionsVariable(repo.owner.login, repo.name, name)
            onSnackbar("Deleted variable $name")
            if (isStillCurrentRepo(repo)) refreshDeploymentsAndVariables()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Delete variable failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

// --- Repo Insights & Security Alerts ---

fun GitHubHubController.refreshRepoInsightsAndSecurity() {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(insightsLoading = true, insightsNote = null) }
        try {
            val languages = try {
                extApi.getRepoLanguages(repo.owner.login, repo.name)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                emptyMap()
            }
            val views = try {
                extApi.getRepoTrafficViews(repo.owner.login, repo.name)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                null
            }
            val clones = try {
                extApi.getRepoTrafficClones(repo.owner.login, repo.name)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                null
            }
            val contributors = try {
                extApi.listRepoContributors(repo.owner.login, repo.name)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                emptyList()
            }
            val dependabot = try {
                extApi.listDependabotAlerts(repo.owner.login, repo.name)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                emptyList()
            }
            val codeScan = try {
                extApi.listCodeScanningAlerts(repo.owner.login, repo.name)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                emptyList()
            }
            if (!isStillCurrentRepo(repo)) return@launch
            val note = if (views == null && clones == null) {
                "Traffic views/clones and security alerts require push/admin scope on this repository."
            } else null
            _state.update {
                it.copy(
                    repoLanguages = languages,
                    trafficViews = views,
                    trafficClones = clones,
                    contributors = contributors,
                    dependabotAlerts = dependabot,
                    codeScanningAlerts = codeScan,
                    insightsLoading = false,
                    insightsNote = note,
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { it.copy(insightsLoading = false, insightsNote = "Insights failed: ${e.message}") }
        }
    }
}

// --- Gists ---

fun GitHubHubController.refreshGists() {
    scope.launch {
        _state.update { it.copy(gistsLoading = true) }
        try {
            val list = extApi.listUserGists()
            _state.update { it.copy(gists = list, gistsLoading = false) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _state.update { it.copy(gistsLoading = false) }
            onSnackbar("Gists load failed: ${e.message}")
        }
    }
}

fun GitHubHubController.openGistDetail(gistId: String) {
    scope.launch {
        _state.update { it.copy(gistsLoading = true) }
        try {
            val detail = extApi.getGistDetail(gistId)
            _state.update { it.copy(selectedGistDetail = detail, gistsLoading = false) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _state.update { it.copy(gistsLoading = false) }
            onSnackbar("Open gist failed: ${e.message}")
        }
    }
}

fun GitHubHubController.closeGistDetail() {
    _state.update { it.copy(selectedGistDetail = null) }
}

fun GitHubHubController.createGist(filename: String, content: String, description: String, isPublic: Boolean) {
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.createGist(filename, content, description, isPublic)
            onSnackbar("Created gist '$filename'")
            refreshGists()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Create gist failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.deleteGist(gistId: String) {
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.deleteGist(gistId)
            onSnackbar("Gist deleted")
            _state.update { s ->
                s.copy(selectedGistDetail = if (s.selectedGistDetail?.id == gistId) null else s.selectedGistDetail)
            }
            refreshGists()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Delete gist failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}
