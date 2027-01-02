package io.commitship.core.github

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

// --- (v3.1.0) REST & GraphQL Extensions strictly on https://api.github.com ---

private val BRANCH_SLUG_REGEX = Regex("[^a-z0-9]+")

/** Builds a Git-safe branch name for an issue (e.g. `issue-42-fix-login-crash`). */
fun buildIssueBranchName(issueNumber: Int, title: String): String {
    val slug = title
        .trim()
        .lowercase()
        .replace(BRANCH_SLUG_REGEX, "-")
        .trim('-')
        .take(36)
        .trimEnd('-')
    return if (slug.isEmpty()) "issue-$issueNumber" else "issue-$issueNumber-$slug"
}

private fun assertNoGraphQlErrors(rawJson: String) {
    val root = sharedGitHubJson.parseToJsonElement(rawJson).jsonObject
    val errMsg = (root["errors"] as? JsonArray)
        ?.firstOrNull()
        ?.let { it as? JsonObject }
        ?.get("message")
        ?.let { it as? JsonPrimitive }
        ?.contentOrNull
    if (!errMsg.isNullOrBlank()) {
        throw GitHubApiException(200, "GraphQL error: $errMsg")
    }
}

// --- PR Draft <-> Ready & Auto-Merge (GraphQL on https://api.github.com/graphql) ---

suspend fun GitHubExtendedApi.setPullRequestDraftState(
    pullRequestNodeId: String,
    convertToDraft: Boolean,
) {
    require(pullRequestNodeId.isNotBlank()) { "Pull request node_id is unavailable" }
    val mutation = if (convertToDraft) {
        """
            mutation(${"$"}id: ID!) {
              convertPullRequestToDraft(input: {pullRequestId: ${"$"}id}) {
                pullRequest { isDraft }
              }
            }
        """.trimIndent()
    } else {
        """
            mutation(${"$"}id: ID!) {
              markPullRequestReadyForReview(input: {pullRequestId: ${"$"}id}) {
                pullRequest { isDraft }
              }
            }
        """.trimIndent()
    }
    val payload = buildJsonObject {
        put("query", mutation)
        put("variables", buildJsonObject { put("id", pullRequestNodeId) })
    }.toString()
    val raw = api.postRawJson("$baseUrl/graphql", payload)
    assertNoGraphQlErrors(raw)
}

suspend fun GitHubExtendedApi.setPullRequestAutoMerge(
    pullRequestNodeId: String,
    enable: Boolean,
    mergeMethod: String = "SQUASH",
) {
    require(pullRequestNodeId.isNotBlank()) { "Pull request node_id is unavailable" }
    val cleanMethod = mergeMethod.uppercase().let { if (it in setOf("MERGE", "SQUASH", "REBASE")) it else "SQUASH" }
    val mutation = if (enable) {
        """
            mutation(${"$"}id: ID!, ${"$"}method: PullRequestMergeMethod!) {
              enablePullRequestAutoMerge(input: {pullRequestId: ${"$"}id, mergeMethod: ${"$"}method}) {
                pullRequest { id }
              }
            }
        """.trimIndent()
    } else {
        """
            mutation(${"$"}id: ID!) {
              disablePullRequestAutoMerge(input: {pullRequestId: ${"$"}id}) {
                pullRequest { id }
              }
            }
        """.trimIndent()
    }
    val payload = buildJsonObject {
        put("query", mutation)
        put(
            "variables",
            buildJsonObject {
                put("id", pullRequestNodeId)
                if (enable) put("method", cleanMethod)
            },
        )
    }.toString()
    val raw = api.postRawJson("$baseUrl/graphql", payload)
    assertNoGraphQlErrors(raw)
}

// --- Issue Lock / Unlock ---

suspend fun GitHubExtendedApi.setIssueLocked(
    owner: String,
    repo: String,
    issueNumber: Int,
    lock: Boolean,
    lockReason: String? = null,
) {
    val url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/issues/$issueNumber/lock"
    if (lock) {
        val body = lockReason?.trim()?.takeIf { it in setOf("off-topic", "too heated", "resolved", "spam") }
            ?.let { buildJsonObject { put("lock_reason", it) }.toString() }
        api.sendNoContent(method = "PUT", url = url, jsonBody = body)
    } else {
        api.sendNoContent(method = "DELETE", url = url)
    }
}

// --- Actions Workflow Enable / Disable & Delete Run ---

suspend fun GitHubExtendedApi.setWorkflowEnabled(
    owner: String,
    repo: String,
    workflowId: Long,
    enabled: Boolean,
) {
    val action = if (enabled) "enable" else "disable"
    api.sendNoContent(
        method = "PUT",
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/actions/workflows/$workflowId/$action",
    )
}

suspend fun GitHubExtendedApi.deleteWorkflowRun(
    owner: String,
    repo: String,
    runId: Long,
) {
    api.sendNoContent(
        method = "DELETE",
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/actions/runs/$runId",
    )
}

// --- Repo Visibility, Archive & SBOM ---

suspend fun GitHubExtendedApi.updateRepoAdminFlags(
    owner: String,
    repo: String,
    isPrivate: Boolean? = null,
    archived: Boolean? = null,
): GitHubRepoDetail {
    val payload = buildJsonObject {
        if (isPrivate != null) put("private", isPrivate)
        if (archived != null) put("archived", archived)
    }
    return api.patchJson(
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}",
        payload = payload,
    )
}

suspend fun GitHubExtendedApi.getRepoSbom(
    owner: String,
    repo: String,
): RepoSbomResponse = api.getJson(
    "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/dependency-graph/sbom"
)

// --- Profile Edit, SSH/GPG Keys & Codespaces ---

suspend fun GitHubExtendedApi.updateAuthenticatedProfile(
    name: String? = null,
    bio: String? = null,
    company: String? = null,
    location: String? = null,
    blog: String? = null,
): GitHubUserProfile {
    val payload = buildJsonObject {
        name?.let { put("name", it.trim()) }
        bio?.let { put("bio", it.trim()) }
        company?.let { put("company", it.trim()) }
        location?.let { put("location", it.trim()) }
        blog?.let { put("blog", it.trim()) }
    }
    return api.patchJson(url = "$baseUrl/user", payload = payload)
}

suspend fun GitHubExtendedApi.listUserSshKeys(): List<UserSshKeyItem> =
    api.getJson("$baseUrl/user/keys?per_page=30")

suspend fun GitHubExtendedApi.listUserGpgKeys(): List<UserGpgKeyItem> =
    api.getJson("$baseUrl/user/gpg_keys?per_page=30")

suspend fun GitHubExtendedApi.listUserCodespaces(): List<CodespaceItem> =
    api.getJson<CodespacesListResponse>("$baseUrl/user/codespaces?per_page=30").codespaces

suspend fun GitHubExtendedApi.controlCodespace(
    codespaceName: String,
    start: Boolean,
): CodespaceItem {
    val action = if (start) "start" else "stop"
    return api.postJson(
        url = "$baseUrl/user/codespaces/${api.enc(codespaceName)}/$action",
        payload = emptyMap<String, String>(),
    )
}
