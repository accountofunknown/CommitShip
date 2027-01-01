package io.commitship.core.github

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okio.ByteString.Companion.decodeBase64

/**
 * Full-featured Git & GitHub REST + GraphQL API layer built strictly on top of [GitHubApiClient],
 * inheriting its HTTPS-only `api.github.com` host lock and Authorization header handling.
 */
class GitHubExtendedApi(
    private val api: GitHubApiClient,
) {
    private val baseUrl = GitHubApiClient.BASE_URL
    // --- Repository Lifecycle & Team ---

    suspend fun createRepository(request: CreateRepoRequest): GitHubRepo =
        api.postJson("$baseUrl/user/repos", request)

    suspend fun getRepoDetails(owner: String, repo: String): GitHubRepoDetail =
        api.getJson("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}")

    suspend fun isRepoStarred(owner: String, repo: String): Boolean =
        api.checkStatus("$baseUrl/user/starred/${api.enc(owner)}/${api.enc(repo)}") == 204

    suspend fun setRepoStarred(owner: String, repo: String, starred: Boolean) {
        val url = "$baseUrl/user/starred/${api.enc(owner)}/${api.enc(repo)}"
        api.sendNoContent(if (starred) "PUT" else "DELETE", url)
    }

    suspend fun forkRepository(owner: String, repo: String): GitHubRepo =
        api.postJson("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/forks", emptyMap<String, String>())

    suspend fun listCollaborators(owner: String, repo: String): List<RepoCollaborator> =
        api.getJson("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/collaborators?per_page=50")

    // --- Branches, Commits & Compare ---

    suspend fun deleteBranch(owner: String, repo: String, branch: String, defaultBranch: String) {
        validateBranchDeletionAllowed(branch, defaultBranch)
        api.sendNoContent(
            method = "DELETE",
            url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/git/refs/heads/${api.encPath(branch)}",
        )
    }

    suspend fun mergeBranches(
        owner: String,
        repo: String,
        base: String,
        head: String,
        commitMessage: String? = null,
    ): MergeBranchResponse = api.postJson(
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/merges",
        payload = MergeBranchRequest(base = base, head = head, commitMessage = commitMessage),
    )

    suspend fun compareBranches(
        owner: String,
        repo: String,
        base: String,
        head: String,
    ): CompareCommitsResponse = api.getJson(
        "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/compare/${api.encPath(base)}...${api.encPath(head)}"
    )

    suspend fun getCommitDetail(owner: String, repo: String, sha: String): CommitDetailResponse =
        api.getJson("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/commits/${api.enc(sha)}")

    // --- Pull Requests ---

    suspend fun listPullRequests(
        owner: String,
        repo: String,
        state: String = "open",
        perPage: Int = 40,
        page: Int = 1,
    ): List<GitHubPullRequestItem> = api.getJson(
        "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/pulls?state=${api.enc(state)}&sort=updated&direction=desc&per_page=$perPage&page=$page"
    )

    suspend fun getPullRequestFiles(
        owner: String,
        repo: String,
        number: Int,
    ): List<CommitFileChange> = api.getJson(
        "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/pulls/$number/files?per_page=100"
    )

    suspend fun createPullRequestReview(
        owner: String,
        repo: String,
        number: Int,
        event: String,
        body: String,
    ): PullRequestReviewResponse = api.postJson(
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/pulls/$number/reviews",
        payload = CreatePullRequestReviewRequest(event = event, body = body),
    )

    suspend fun mergePullRequest(
        owner: String,
        repo: String,
        number: Int,
        mergeMethod: String = "squash",
        commitTitle: String? = null,
    ): MergePullRequestResponse = api.putJson(
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/pulls/$number/merge",
        payload = MergePullRequestRequest(commitTitle = commitTitle, mergeMethod = mergeMethod),
    )

    suspend fun updatePullRequestState(
        owner: String,
        repo: String,
        number: Int,
        state: String,
    ): GitHubPullRequestItem = api.patchJson(
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/pulls/$number",
        payload = UpdateIssueStateRequest(state = state),
    )

    // --- Issues & Comments ---

    suspend fun listIssues(
        owner: String,
        repo: String,
        state: String = "open",
        perPage: Int = 40,
        page: Int = 1,
    ): List<GitHubIssueItem> {
        val raw: List<GitHubIssueItem> = api.getJson(
            "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/issues?state=${api.enc(state)}&sort=updated&direction=desc&per_page=$perPage&page=$page"
        )
        return filterPureIssues(raw)
    }

    suspend fun createIssue(
        owner: String,
        repo: String,
        title: String,
        body: String,
        labels: List<String>,
    ): GitHubIssueItem = api.postJson(
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/issues",
        payload = CreateIssueRequest(title = title, body = body, labels = labels),
    )

    suspend fun updateIssueState(
        owner: String,
        repo: String,
        number: Int,
        state: String,
    ): GitHubIssueItem = api.patchJson(
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/issues/$number",
        payload = UpdateIssueStateRequest(state = state),
    )

    suspend fun listIssueComments(
        owner: String,
        repo: String,
        number: Int,
    ): List<IssueCommentItem> = api.getJson(
        "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/issues/$number/comments?per_page=100"
    )

    suspend fun createIssueComment(
        owner: String,
        repo: String,
        number: Int,
        body: String,
    ): IssueCommentItem = api.postJson(
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/issues/$number/comments",
        payload = CreateCommentRequest(body = body),
    )

    // --- GitHub Actions Workflows, Jobs & Artifacts ---

    suspend fun listWorkflows(owner: String, repo: String): List<RepoWorkflowItem> =
        api.getJson<RepoWorkflowsResponse>(
            "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/actions/workflows?per_page=50"
        ).workflows

    suspend fun dispatchWorkflow(owner: String, repo: String, workflowId: Long, ref: String) {
        val payload = buildJsonObject { put("ref", ref) }.toString()
        api.sendNoContent(
            method = "POST",
            url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/actions/workflows/$workflowId/dispatches",
            jsonBody = payload,
        )
    }

    suspend fun rerunWorkflowRun(owner: String, repo: String, runId: Long) {
        api.sendNoContent(
            method = "POST",
            url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/actions/runs/$runId/rerun",
        )
    }

    suspend fun cancelWorkflowRun(owner: String, repo: String, runId: Long) {
        api.sendNoContent(
            method = "POST",
            url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/actions/runs/$runId/cancel",
        )
    }

    suspend fun listRunJobs(owner: String, repo: String, runId: Long): List<WorkflowJobItem> =
        api.getJson<WorkflowJobsResponse>(
            "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/actions/runs/$runId/jobs?per_page=50"
        ).jobs

    suspend fun listRunArtifacts(owner: String, repo: String, runId: Long): List<WorkflowArtifactItem> =
        api.getJson<WorkflowArtifactsResponse>(
            "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/actions/runs/$runId/artifacts?per_page=50"
        ).artifacts

    // --- Releases & Tags Management ---

    suspend fun deleteRelease(owner: String, repo: String, releaseId: Long) {
        api.sendNoContent(
            method = "DELETE",
            url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/releases/$releaseId",
        )
    }

    // --- GitHub Discussions (GraphQL on https://api.github.com/graphql) ---

    suspend fun listDiscussions(owner: String, repo: String): List<DiscussionItem> {
        val query = """
            query(${"$"}owner: String!, ${"$"}name: String!) {
              repository(owner: ${"$"}owner, name: ${"$"}name) {
                discussions(first: 25, orderBy: {field: UPDATED_AT, direction: DESC}) {
                  nodes {
                    number
                    title
                    bodyText
                    createdAt
                    url
                    author { login }
                    category { name }
                    comments { totalCount }
                  }
                }
              }
            }
        """.trimIndent()

        val body = buildJsonObject {
            put("query", query)
            put("variables", buildJsonObject {
                put("owner", owner)
                put("name", repo)
            })
        }.toString()

        val raw = api.postRawJson("$baseUrl/graphql", body)
        return parseDiscussionsGraphQl(raw)
    }

    // --- Notifications Inbox ---

    suspend fun listNotifications(
        includeRead: Boolean = false,
        perPage: Int = 40,
        page: Int = 1,
    ): List<GitHubNotificationItem> =
        api.getJson("$baseUrl/notifications?all=$includeRead&per_page=$perPage&page=$page")

    suspend fun markNotificationRead(threadId: String) {
        api.sendNoContent("PATCH", "$baseUrl/notifications/threads/${api.enc(threadId)}")
    }

    suspend fun markAllNotificationsRead() {
        api.sendNoContent("PUT", "$baseUrl/notifications", """{"read":true}""")
    }


    // --- Repository Settings, Labels & Code Search (v2.1.0) ---

    suspend fun updateRepository(
        owner: String,
        repo: String,
        request: UpdateRepoRequest,
    ): GitHubRepoDetail =
        api.patchJson("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}", request)

    suspend fun listRepoLabels(owner: String, repo: String): List<GitHubLabel> =
        api.getJson("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/labels?per_page=100")

    suspend fun addLabels(
        owner: String,
        repo: String,
        issueNumber: Int,
        labels: List<String>,
    ): List<GitHubLabel> =
        api.postJson(
            "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/issues/$issueNumber/labels",
            AddLabelsRequest(labels = labels),
        )

    suspend fun removeLabel(
        owner: String,
        repo: String,
        issueNumber: Int,
        labelName: String,
    ) {
        api.sendNoContent(
            method = "DELETE",
            url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/issues/$issueNumber/labels/${api.enc(labelName)}",
        )
    }

    suspend fun searchRepositoryCode(
        owner: String,
        repo: String,
        query: String,
        perPage: Int = 25,
    ): CodeSearchResponse {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return CodeSearchResponse()
        val fullQuery = "$trimmed repo:$owner/$repo"
        return api.getJson("$baseUrl/search/code?q=${api.enc(fullQuery)}&per_page=$perPage")
    }

    // --- Actions Re-run Failed, Releases Edit/Delete Tag, PR/Issue Edit & Assignees, Watch & Topics (v2.3.0) ---

    suspend fun rerunFailedJobs(owner: String, repo: String, runId: Long) {
        api.sendNoContent(
            method = "POST",
            url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/actions/runs/$runId/rerun-failed-jobs",
        )
    }

    suspend fun updateRelease(
        owner: String,
        repo: String,
        releaseId: Long,
        request: UpdateReleaseRequest,
    ): GitHubRelease = api.patchJson(
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/releases/$releaseId",
        payload = request,
    )

    suspend fun deleteTag(owner: String, repo: String, tagName: String) {
        validateTagDeletionAllowed(tagName)
        api.sendNoContent(
            method = "DELETE",
            url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/git/refs/tags/${api.encPath(tagName.trim())}",
        )
    }

    suspend fun updatePullRequestBranch(
        owner: String,
        repo: String,
        number: Int,
        expectedHeadSha: String? = null,
    ): UpdatePullRequestBranchResponse = api.putJson(
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/pulls/$number/update-branch",
        payload = UpdatePullRequestBranchRequest(expectedHeadSha = expectedHeadSha?.trim()?.ifBlank { null }),
    )

    suspend fun editPullRequest(
        owner: String,
        repo: String,
        number: Int,
        title: String,
        body: String,
    ): GitHubPullRequestItem = api.patchJson(
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/pulls/$number",
        payload = EditPullRequestRequest(title = title.trim(), body = body.trim()),
    )

    suspend fun editIssue(
        owner: String,
        repo: String,
        number: Int,
        title: String,
        body: String,
    ): GitHubIssueItem = api.patchJson(
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/issues/$number",
        payload = EditIssueRequest(title = title.trim(), body = body.trim()),
    )

    suspend fun addIssueAssignees(
        owner: String,
        repo: String,
        number: Int,
        assignees: List<String>,
    ): GitHubIssueItem = api.postJson(
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/issues/$number/assignees",
        payload = IssueAssigneesRequest(assignees = assignees),
    )

    suspend fun removeIssueAssignees(
        owner: String,
        repo: String,
        number: Int,
        assignees: List<String>,
    ): GitHubIssueItem = api.deleteJson(
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/issues/$number/assignees",
        payload = IssueAssigneesRequest(assignees = assignees),
    )

    suspend fun isRepoWatched(owner: String, repo: String): Boolean {
        val url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/subscription"
        return try {
            api.getJson<RepoSubscriptionResponse>(url).subscribed
        } catch (e: GitHubApiException) {
            if (e.statusCode == 404) false else throw e
        }
    }

    suspend fun setRepoWatched(owner: String, repo: String, watched: Boolean) {
        val url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/subscription"
        if (watched) {
            api.putJson<RepoSubscriptionRequest, RepoSubscriptionResponse>(
                url = url,
                payload = RepoSubscriptionRequest(subscribed = true, ignored = false),
            )
        } else {
            api.sendNoContent("DELETE", url)
        }
    }

    suspend fun replaceRepoTopics(
        owner: String,
        repo: String,
        topics: List<String>,
    ): List<String> {
        val normalized = normalizeRepoTopics(topics)
        return api.putJson<RepoTopicsRequest, RepoTopicsResponse>(
            url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/topics",
            payload = RepoTopicsRequest(names = normalized),
        ).names
    }

    // --- Browse GitHub: Explore Repositories, Users, Starred & README (v2.4.0) ---

    suspend fun searchRepositories(
        query: String,
        sort: String = "",
        page: Int = 1,
        perPage: Int = 25,
    ): RepoSearchResponse {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return RepoSearchResponse()
        val sortParam = if (sort.isNotBlank()) "&sort=${api.enc(sort)}&order=desc" else ""
        return api.getJson(
            "$baseUrl/search/repositories?q=${api.enc(trimmed)}$sortParam&per_page=$perPage&page=$page"
        )
    }

    suspend fun searchUsers(
        query: String,
        page: Int = 1,
        perPage: Int = 25,
    ): UserSearchResponse {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return UserSearchResponse()
        return api.getJson(
            "$baseUrl/search/users?q=${api.enc(trimmed)}&per_page=$perPage&page=$page"
        )
    }

    suspend fun getRepositoryAsSearchItem(owner: String, repo: String): RepoSearchItem =
        api.getJson("$baseUrl/repos/${api.enc(owner.trim())}/${api.enc(repo.trim())}")

    suspend fun getUserProfile(username: String): GitHubUserProfile =
        api.getJson("$baseUrl/users/${api.enc(username.trim())}")

    suspend fun listUserPublicRepos(
        username: String,
        page: Int = 1,
        perPage: Int = 30,
    ): List<RepoSearchItem> =
        api.getJson(
            "$baseUrl/users/${api.enc(username.trim())}/repos?sort=updated&direction=desc&per_page=$perPage&page=$page"
        )

    suspend fun listMyStarredRepos(
        page: Int = 1,
        perPage: Int = 30,
    ): List<RepoSearchItem> =
        api.getJson(
            "$baseUrl/user/starred?sort=updated&direction=desc&per_page=$perPage&page=$page"
        )

    suspend fun getRepoReadme(owner: String, repo: String): String? {
        val url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/readme"
        return try {
            val res: RepoReadmeResponse = api.getJson(url)
            decodeReadmeContent(res)
        } catch (e: GitHubApiException) {
            if (e.statusCode == 404) null else throw e
        }
    }

    companion object {
        fun validateBranchDeletionAllowed(branch: String, defaultBranch: String) {
            require(branch.isNotBlank()) { "Branch name cannot be blank" }
            require(branch != defaultBranch) {
                "Refusing to delete the repository's default branch '$defaultBranch'"
            }
        }

        fun validateTagDeletionAllowed(tagName: String) {
            require(tagName.isNotBlank()) { "Tag name cannot be blank" }
        }

        private val TOPIC_PATTERN = Regex("^[a-z0-9][a-z0-9-]{0,49}$")

        fun normalizeRepoTopics(rawTopics: List<String>): List<String> =
            rawTopics
                .map { it.trim().lowercase().replace(' ', '-') }
                .filter { it.isNotEmpty() && TOPIC_PATTERN.matches(it) }
                .distinct()
                .take(20)

        private val OWNER_REPO_REGEX = Regex("^([A-Za-z0-9](?:[A-Za-z0-9-]{0,38}))/([A-Za-z0-9._-]{1,100})$")

        /**
         * Recognizes direct `owner/repo` inputs or pasted `https://github.com/owner/repo` URLs
         * so users can jump straight to any GitHub repository from the Explore search bar.
         */
        fun parseOwnerRepoQuery(raw: String): Pair<String, String>? {
            var cleaned = raw.trim()
            if (cleaned.isEmpty()) return null
            cleaned = cleaned
                .removePrefix("https://www.github.com/")
                .removePrefix("http://www.github.com/")
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .removePrefix("www.github.com/")
                .removePrefix("github.com/")
                .substringBefore('?')
                .substringBefore('#')
                .trimEnd('/')
                .removeSuffix(".git")
            val segments = cleaned.split('/')
            if (segments.size < 2) return null
            val candidate = "${segments[0]}/${segments[1]}"
            val match = OWNER_REPO_REGEX.matchEntire(candidate) ?: return null
            return match.groupValues[1] to match.groupValues[2]
        }

        fun decodeReadmeContent(readme: RepoReadmeResponse): String {
            if (readme.content.isBlank()) return ""
            if (readme.encoding.isNotEmpty() && !readme.encoding.equals("base64", ignoreCase = true)) {
                return readme.content
            }
            val cleaned = buildString(readme.content.length) {
                for (ch in readme.content) {
                    if (ch != '\n' && ch != '\r') append(ch)
                }
            }
            return cleaned.decodeBase64()?.utf8() ?: ""
        }

        fun filterPureIssues(items: List<GitHubIssueItem>): List<GitHubIssueItem> =
            items.filterNot { it.isPullRequest }

        private val graphJson = Json { ignoreUnknownKeys = true }

        fun parseDiscussionsGraphQl(rawJson: String): List<DiscussionItem> {
            val root = graphJson.parseToJsonElement(rawJson).jsonObject
            val nodes = root["data"]
                ?.let { it as? JsonObject }
                ?.get("repository")
                ?.let { it as? JsonObject }
                ?.get("discussions")
                ?.let { it as? JsonObject }
                ?.get("nodes")
                ?.jsonArray
            if (nodes == null) {
                val errMsg = (root["errors"] as? kotlinx.serialization.json.JsonArray)
                    ?.firstOrNull()
                    ?.let { it as? JsonObject }
                    ?.get("message")
                    ?.let { it as? JsonPrimitive }
                    ?.contentOrNull
                if (!errMsg.isNullOrBlank()) {
                    throw GitHubApiException(200, "GraphQL error: $errMsg")
                }
                return emptyList()
            }

            return nodes.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val number = (obj["number"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
                val title = (obj["title"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                DiscussionItem(
                    number = number,
                    title = title,
                    bodyText = (obj["bodyText"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                    authorLogin = (obj["author"] as? JsonObject)?.get("login")?.jsonPrimitive?.contentOrNull.orEmpty(),
                    categoryName = (obj["category"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty(),
                    commentCount = (obj["comments"] as? JsonObject)?.get("totalCount")?.jsonPrimitive?.intOrNull ?: 0,
                    createdAt = (obj["createdAt"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                    url = (obj["url"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                )
            }
        }
    }
}
