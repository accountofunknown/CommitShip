package io.commitship.app.ui

import io.commitship.core.github.GitHubExtendedApi
import io.commitship.core.github.GitHubUserProfile
import io.commitship.core.github.RepoSearchItem
import io.commitship.core.github.UserSearchItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ExploreMode(val label: String) {
    REPOSITORIES("Repositories"),
    USERS("Users & Orgs"),
    STARRED("Starred"),
}

data class ExploreRepoDetailState(
    val repo: RepoSearchItem,
    val loading: Boolean = true,
    val readme: String? = null,
    val isStarred: Boolean = false,
    val isWatched: Boolean = false,
    val actionBusy: Boolean = false,
)

data class ExploreUserDetailState(
    val login: String,
    val loading: Boolean = true,
    val profile: GitHubUserProfile? = null,
    val repos: List<RepoSearchItem> = emptyList(),
    val error: String? = null,
)

data class ExploreState(
    val mode: ExploreMode = ExploreMode.REPOSITORIES,
    val query: String = "",
    val sort: String = "stars",
    val loading: Boolean = false,
    val error: String? = null,
    val hasLoadedInitial: Boolean = false,
    // Repositories search / discover
    val repos: List<RepoSearchItem> = emptyList(),
    val repoTotalCount: Int = 0,
    val repoPage: Int = 1,
    val hasMoreRepos: Boolean = false,
    // Users search
    val users: List<UserSearchItem> = emptyList(),
    val userTotalCount: Int = 0,
    val userPage: Int = 1,
    val hasMoreUsers: Boolean = false,
    // User's Starred repositories
    val starredRepos: List<RepoSearchItem> = emptyList(),
    val starredPage: Int = 1,
    val hasMoreStarred: Boolean = false,
    // Session browsing history
    val recentRepos: List<RepoSearchItem> = emptyList(),
    // Detail sheets
    val selectedRepoDetail: ExploreRepoDetailState? = null,
    val selectedUserDetail: ExploreUserDetailState? = null,
)

/**
 * Modular controller for browsing all of GitHub (Repositories, Users & Orgs, Starred repos,
 * direct owner/repo lookup, README preview, and Star/Watch/Fork actions) via api.github.com.
 */
class ExploreController(
    private val scope: CoroutineScope,
    private val extApi: GitHubExtendedApi,
    private val onSnackbar: (String) -> Unit,
    private val onRefreshMyRepos: () -> Unit,
) {
    private val _state = MutableStateFlow(ExploreState())
    val state: StateFlow<ExploreState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var paginationJob: Job? = null

    fun resetAll() {
        searchJob?.cancel()
        paginationJob?.cancel()
        _state.value = ExploreState()
    }

    fun ensureInitialLoaded() {
        val snap = _state.value
        if (!snap.hasLoadedInitial && !snap.loading) {
            refreshCurrentMode()
        }
    }

    fun setMode(mode: ExploreMode) {
        if (_state.value.mode == mode) return
        _state.update { it.copy(mode = mode, error = null) }
        when (mode) {
            ExploreMode.REPOSITORIES -> {
                if (_state.value.repos.isEmpty()) searchRepositories(_state.value.query)
            }
            ExploreMode.USERS -> {
                if (_state.value.users.isEmpty() && _state.value.query.isNotBlank()) {
                    searchUsers(_state.value.query)
                }
            }
            ExploreMode.STARRED -> {
                if (_state.value.starredRepos.isEmpty()) loadStarredRepos(reset = true)
            }
        }
    }

    fun updateQuery(query: String) {
        _state.update { it.copy(query = query) }
    }

    fun setSort(sort: String) {
        _state.update { it.copy(sort = sort) }
        if (_state.value.mode == ExploreMode.REPOSITORIES) {
            searchRepositories(_state.value.query)
        }
    }

    fun submitSearch(rawQuery: String = _state.value.query) {
        _state.update { it.copy(query = rawQuery) }
        when (_state.value.mode) {
            ExploreMode.REPOSITORIES -> searchRepositories(rawQuery)
            ExploreMode.USERS -> searchUsers(rawQuery)
            ExploreMode.STARRED -> loadStarredRepos(reset = true)
        }
    }

    fun refreshCurrentMode() {
        when (_state.value.mode) {
            ExploreMode.REPOSITORIES -> searchRepositories(_state.value.query)
            ExploreMode.USERS -> searchUsers(_state.value.query)
            ExploreMode.STARRED -> loadStarredRepos(reset = true)
        }
    }

    fun applyQuickTopic(query: String, sort: String = "stars") {
        _state.update { it.copy(mode = ExploreMode.REPOSITORIES, query = query, sort = sort) }
        searchRepositories(query)
    }

    fun openDirectOwnerRepo(owner: String, repo: String) {
        searchJob?.cancel()
        searchJob = scope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val item = extApi.getRepositoryAsSearchItem(owner, repo)
                _state.update { it.copy(loading = false) }
                openRepoDetail(item)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(loading = false, error = "Could not load $owner/$repo: ${e.message}") }
            }
        }
    }

    private fun effectiveRepoQuery(raw: String): String =
        raw.trim().ifEmpty { DEFAULT_DISCOVER_QUERY }

    private fun searchRepositories(rawQuery: String) {
        val effective = effectiveRepoQuery(rawQuery)
        val sort = _state.value.sort
        searchJob?.cancel()
        paginationJob?.cancel()
        searchJob = scope.launch {
            _state.update { it.copy(loading = true, error = null, hasLoadedInitial = true) }
            try {
                val res = extApi.searchRepositories(query = effective, sort = sort, page = 1, perPage = 25)
                _state.update {
                    it.copy(
                        loading = false,
                        repos = res.items,
                        repoTotalCount = res.totalCount,
                        repoPage = 1,
                        hasMoreRepos = res.items.size >= 25,
                        error = null,
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update {
                    it.copy(
                        loading = false,
                        error = "Repository search failed: ${e.message}",
                    )
                }
            }
        }
    }

    fun loadMoreRepositories() {
        val snap = _state.value
        if (snap.loading || !snap.hasMoreRepos) return
        val nextPage = snap.repoPage + 1
        val effective = effectiveRepoQuery(snap.query)
        val sort = snap.sort
        paginationJob?.cancel()
        paginationJob = scope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val res = extApi.searchRepositories(query = effective, sort = sort, page = nextPage, perPage = 25)
                _state.update { cur ->
                    if (effectiveRepoQuery(cur.query) != effective || cur.sort != sort) {
                        return@update cur
                    }
                    val seen = cur.repos.mapTo(hashSetOf()) { it.id }
                    val merged = cur.repos + res.items.filter { it.id !in seen }
                    cur.copy(
                        loading = false,
                        repos = merged,
                        repoPage = nextPage,
                        hasMoreRepos = res.items.size >= 25,
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(loading = false) }
                onSnackbar("Load more failed: ${e.message}")
            }
        }
    }

    private fun searchUsers(rawQuery: String) {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) {
            _state.update { it.copy(users = emptyList(), userTotalCount = 0, hasMoreUsers = false, error = null) }
            return
        }
        searchJob?.cancel()
        paginationJob?.cancel()
        searchJob = scope.launch {
            _state.update { it.copy(loading = true, error = null, hasLoadedInitial = true) }
            try {
                val res = extApi.searchUsers(query = trimmed, page = 1, perPage = 25)
                _state.update {
                    it.copy(
                        loading = false,
                        users = res.items,
                        userTotalCount = res.totalCount,
                        userPage = 1,
                        hasMoreUsers = res.items.size >= 25,
                        error = null,
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(loading = false, error = "User search failed: ${e.message}") }
            }
        }
    }

    fun loadMoreUsers() {
        val snap = _state.value
        if (snap.loading || !snap.hasMoreUsers || snap.query.isBlank()) return
        val nextPage = snap.userPage + 1
        val query = snap.query.trim()
        paginationJob?.cancel()
        paginationJob = scope.launch {
            _state.update { it.copy(loading = true) }
            try {
                val res = extApi.searchUsers(query = query, page = nextPage, perPage = 25)
                _state.update { cur ->
                    if (cur.query.trim() != query) {
                        return@update cur
                    }
                    val seen = cur.users.mapTo(hashSetOf()) { it.login }
                    val merged = cur.users + res.items.filter { it.login !in seen }
                    cur.copy(
                        loading = false,
                        users = merged,
                        userPage = nextPage,
                        hasMoreUsers = res.items.size >= 25,
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(loading = false) }
                onSnackbar("Load more users failed: ${e.message}")
            }
        }
    }

    fun loadStarredRepos(reset: Boolean) {
        val snap = _state.value
        if (!reset && (snap.loading || !snap.hasMoreStarred)) return
        val nextPage = if (reset) 1 else snap.starredPage + 1
        scope.launch {
            _state.update { it.copy(loading = true, error = null, hasLoadedInitial = true) }
            try {
                val batch = extApi.listMyStarredRepos(page = nextPage, perPage = 30)
                _state.update { cur ->
                    val merged = if (reset) {
                        batch
                    } else {
                        val seen = cur.starredRepos.mapTo(hashSetOf()) { it.id }
                        cur.starredRepos + batch.filter { it.id !in seen }
                    }
                    cur.copy(
                        loading = false,
                        starredRepos = merged,
                        starredPage = nextPage,
                        hasMoreStarred = batch.size >= 30,
                        error = null,
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(loading = false, error = "Starred repos error: ${e.message}") }
            }
        }
    }

    // --- Repo Detail & README Sheet ---

    fun openRepoDetail(repo: RepoSearchItem) {
        _state.update { cur ->
            val updatedRecent = (listOf(repo) + cur.recentRepos.filterNot { it.id == repo.id }).take(6)
            cur.copy(
                recentRepos = updatedRecent,
                selectedRepoDetail = ExploreRepoDetailState(repo = repo, loading = true),
            )
        }
        scope.launch {
            val readme = try {
                extApi.getRepoReadme(repo.owner.login, repo.name)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                null
            }
            val starred = try {
                extApi.isRepoStarred(repo.owner.login, repo.name)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                false
            }
            val watched = try {
                extApi.isRepoWatched(repo.owner.login, repo.name)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                false
            }
            _state.update { cur ->
                val active = cur.selectedRepoDetail
                if (active?.repo?.id != repo.id) cur
                else cur.copy(
                    selectedRepoDetail = active.copy(
                        loading = false,
                        readme = readme,
                        isStarred = starred,
                        isWatched = watched,
                    )
                )
            }
        }
    }

    fun closeRepoDetail() {
        _state.update { it.copy(selectedRepoDetail = null) }
    }

    fun toggleDetailStar() {
        val detail = _state.value.selectedRepoDetail ?: return
        if (detail.actionBusy) return
        val repo = detail.repo
        val target = !detail.isStarred
        scope.launch {
            _state.update { s -> s.copy(selectedRepoDetail = s.selectedRepoDetail?.copy(actionBusy = true)) }
            try {
                extApi.setRepoStarred(repo.owner.login, repo.name, target)
                onSnackbar(if (target) "Starred ${repo.fullName}" else "Unstarred ${repo.fullName}")
                _state.update { s ->
                    val cur = s.selectedRepoDetail
                    if (cur?.repo?.id != repo.id) s
                    else {
                        val delta = if (target) 1 else -1
                        val updatedRepo = cur.repo.copy(stargazersCount = (cur.repo.stargazersCount + delta).coerceAtLeast(0))
                        val updatedStarred = if (target) {
                            if (s.starredRepos.any { it.id == repo.id }) {
                                s.starredRepos.map { if (it.id == repo.id) updatedRepo else it }
                            } else if (s.starredRepos.isNotEmpty()) {
                                listOf(updatedRepo) + s.starredRepos
                            } else {
                                s.starredRepos
                            }
                        } else {
                            s.starredRepos.filterNot { it.id == repo.id }
                        }
                        s.copy(
                            selectedRepoDetail = cur.copy(repo = updatedRepo, isStarred = target, actionBusy = false),
                            repos = s.repos.map { if (it.id == repo.id) updatedRepo else it },
                            starredRepos = updatedStarred,
                            recentRepos = s.recentRepos.map { if (it.id == repo.id) updatedRepo else it },
                        )
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { s -> s.copy(selectedRepoDetail = s.selectedRepoDetail?.copy(actionBusy = false)) }
                onSnackbar("Star toggle failed: ${e.message}")
            }
        }
    }

    fun toggleDetailWatch() {
        val detail = _state.value.selectedRepoDetail ?: return
        if (detail.actionBusy) return
        val repo = detail.repo
        val target = !detail.isWatched
        scope.launch {
            _state.update { s -> s.copy(selectedRepoDetail = s.selectedRepoDetail?.copy(actionBusy = true)) }
            try {
                extApi.setRepoWatched(repo.owner.login, repo.name, target)
                onSnackbar(if (target) "Watching ${repo.fullName}" else "Unwatched ${repo.fullName}")
                _state.update { s ->
                    val cur = s.selectedRepoDetail
                    if (cur?.repo?.id != repo.id) s
                    else s.copy(selectedRepoDetail = cur.copy(isWatched = target, actionBusy = false))
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { s -> s.copy(selectedRepoDetail = s.selectedRepoDetail?.copy(actionBusy = false)) }
                onSnackbar("Watch toggle failed: ${e.message}")
            }
        }
    }

    fun forkDetailRepo() {
        val detail = _state.value.selectedRepoDetail ?: return
        if (detail.actionBusy) return
        val repo = detail.repo
        scope.launch {
            _state.update { s -> s.copy(selectedRepoDetail = s.selectedRepoDetail?.copy(actionBusy = true)) }
            try {
                val forked = extApi.forkRepository(repo.owner.login, repo.name)
                onSnackbar("Forked to ${forked.fullName}")
                onRefreshMyRepos()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                onSnackbar("Fork failed: ${e.message}")
            } finally {
                _state.update { s -> s.copy(selectedRepoDetail = s.selectedRepoDetail?.copy(actionBusy = false)) }
            }
        }
    }

    // --- User / Org Profile Sheet ---

    fun openUserDetail(login: String) {
        val clean = login.trim()
        if (clean.isEmpty()) return
        _state.update { it.copy(selectedUserDetail = ExploreUserDetailState(login = clean, loading = true)) }
        scope.launch {
            try {
                val profile = extApi.getUserProfile(clean)
                val repos = try {
                    extApi.listUserPublicRepos(clean, page = 1, perPage = 30)
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    emptyList()
                }
                _state.update { cur ->
                    if (cur.selectedUserDetail?.login != clean) cur
                    else cur.copy(
                        selectedUserDetail = ExploreUserDetailState(
                            login = clean,
                            loading = false,
                            profile = profile,
                            repos = repos,
                        )
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { cur ->
                    if (cur.selectedUserDetail?.login != clean) cur
                    else cur.copy(
                        selectedUserDetail = cur.selectedUserDetail.copy(
                            loading = false,
                            error = "Could not load @$clean: ${e.message}",
                        )
                    )
                }
            }
        }
    }

    fun closeUserDetail() {
        _state.update { it.copy(selectedUserDetail = null) }
    }

    companion object {
        private const val DEFAULT_DISCOVER_QUERY = "stars:>5000"
    }
}
