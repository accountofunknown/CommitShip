package io.commitship.core.github

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

// --- Actions Caches/Runners/Deployments, PR Threads, Secret Scanning & Rulesets, Notification Mute, User Status, Discussion Moderation ---


fun formatCacheSizeMb(sizeInBytes: Long): String {
    if (sizeInBytes <= 0L) return "0 MB"
    val mb = sizeInBytes / (1024.0 * 1024.0)
    return if (mb < 0.1) "<0.1 MB" else String.format(java.util.Locale.US, "%.1f MB", mb)
}

suspend fun GitHubExtendedApi.listActionsCaches(owner: String, repo: String): List<ActionsCacheItem> {
    val resp = api.getJson<ActionsCachesResponse>(
        "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/actions/caches?per_page=30"
    )
    return resp.actionsCaches
}

suspend fun GitHubExtendedApi.deleteActionsCache(owner: String, repo: String, cacheId: Long) {
    api.sendNoContent("DELETE", "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/actions/caches/$cacheId")
}

suspend fun GitHubExtendedApi.listActionsRunners(owner: String, repo: String): List<ActionsRunnerItem> {
    val resp = api.getJson<ActionsRunnersResponse>(
        "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/actions/runners?per_page=30"
    )
    return resp.runners
}

suspend fun GitHubExtendedApi.listPendingDeployments(owner: String, repo: String, runId: Long): List<PendingDeploymentItem> {
    return api.getJson("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/actions/runs/$runId/pending_deployments")
}

suspend fun GitHubExtendedApi.reviewPendingDeployment(
    owner: String,
    repo: String,
    runId: Long,
    environmentIds: List<Long>,
    approve: Boolean,
    comment: String = "",
) {
    val payload = buildJsonObject {
        put("environment_ids", buildJsonArray { environmentIds.forEach { add(JsonPrimitive(it)) } })
        put("state", if (approve) "approved" else "rejected")
        put("comment", comment.trim().ifBlank { if (approve) "Approved via CommitShip" else "Rejected via CommitShip" })
    }.toString()
    api.postRawJson("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/actions/runs/$runId/pending_deployments", payload)
}

fun parsePrReviewThreadsGraphQl(rawJson: String): List<PrReviewThreadItem> {
    val root = sharedGitHubJson.parseToJsonElement(rawJson).jsonObject
    val nodes = root["data"]?.jsonObject
        ?.get("repository")?.jsonObject
        ?.get("pullRequest")?.jsonObject
        ?.get("reviewThreads")?.jsonObject
        ?.get("nodes") as? JsonArray ?: return emptyList()
    return nodes.mapNotNull { elem ->
        val obj = elem as? JsonObject ?: return@mapNotNull null
        val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val isResolved = obj["isResolved"]?.jsonPrimitive?.booleanOrNull ?: false
        val path = obj["path"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val line = obj["line"]?.jsonPrimitive?.intOrNull
        val firstComment = (obj["comments"]?.jsonObject?.get("nodes") as? JsonArray)
            ?.firstOrNull() as? JsonObject
        val body = firstComment?.get("bodyText")?.jsonPrimitive?.contentOrNull.orEmpty()
        val author = firstComment?.get("author")?.jsonObject?.get("login")?.jsonPrimitive?.contentOrNull.orEmpty()
        PrReviewThreadItem(
            id = id,
            isResolved = isResolved,
            path = path,
            line = line,
            previewBody = body,
            authorLogin = author,
        )
    }
}

suspend fun GitHubExtendedApi.listPrReviewThreads(
    owner: String,
    repo: String,
    pullNumber: Int,
): List<PrReviewThreadItem> {
    val query = """
        query(${'$'}owner: String!, ${'$'}name: String!, ${'$'}number: Int!) {
          repository(owner: ${'$'}owner, name: ${'$'}name) {
            pullRequest(number: ${'$'}number) {
              reviewThreads(first: 30) {
                nodes {
                  id
                  isResolved
                  path
                  line
                  comments(first: 1) {
                    nodes {
                      bodyText
                      author { login }
                    }
                  }
                }
              }
            }
          }
        }
    """.trimIndent()
    val payload = buildJsonObject {
        put("query", query)
        put("variables", buildJsonObject {
            put("owner", owner)
            put("name", repo)
            put("number", pullNumber)
        })
    }.toString()
    val raw = api.postRawJson("$baseUrl/graphql", payload)
    return parsePrReviewThreadsGraphQl(raw)
}

suspend fun GitHubExtendedApi.setPrReviewThreadResolved(threadId: String, resolve: Boolean) {
    val mutationName = if (resolve) "resolveReviewThread" else "unresolveReviewThread"
    val query = """
        mutation(${'$'}threadId: ID!) {
          $mutationName(input: {threadId: ${'$'}threadId}) {
            thread { id isResolved }
          }
        }
    """.trimIndent()
    val payload = buildJsonObject {
        put("query", query)
        put("variables", buildJsonObject { put("threadId", threadId) })
    }.toString()
    val raw = api.postRawJson("$baseUrl/graphql", payload)
    val root = sharedGitHubJson.parseToJsonElement(raw).jsonObject
    val errors = root["errors"]?.jsonArray
    if (!errors.isNullOrEmpty()) {
        val msg = errors.firstOrNull()?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
            ?: "GraphQL thread mutation failed"
        throw GitHubApiException(422, msg)
    }
}

suspend fun GitHubExtendedApi.listSecretScanningAlerts(owner: String, repo: String): List<SecretScanningAlertItem> {
    return api.getJson("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/secret-scanning/alerts?state=open&per_page=20")
}

suspend fun GitHubExtendedApi.listRepoRulesets(owner: String, repo: String): List<RepoRulesetItem> {
    return api.getJson("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/rulesets?per_page=20")
}

suspend fun GitHubExtendedApi.muteNotificationThread(threadId: String) {
    val payload = buildJsonObject {
        put("subscribed", false)
        put("ignored", true)
    }.toString()
    api.sendNoContent("PUT", "$baseUrl/notifications/threads/${api.enc(threadId)}/subscription", payload)
}

suspend fun GitHubExtendedApi.changeMyUserStatus(
    emoji: String,
    message: String,
    busy: Boolean,
) {
    val query = """
        mutation(${'$'}emoji: String, ${'$'}message: String, ${'$'}busy: Boolean) {
          changeUserStatus(input: {emoji: ${'$'}emoji, message: ${'$'}message, limitedAvailability: ${'$'}busy}) {
            status { emoji message indicatesLimitedAvailability }
          }
        }
    """.trimIndent()
    val payload = buildJsonObject {
        put("query", query)
        put("variables", buildJsonObject {
            if (emoji.isNotBlank()) put("emoji", emoji.trim())
            put("message", message.trim())
            put("busy", busy)
        })
    }.toString()
    val raw = api.postRawJson("$baseUrl/graphql", payload)
    val root = sharedGitHubJson.parseToJsonElement(raw).jsonObject
    val errors = root["errors"]?.jsonArray
    if (!errors.isNullOrEmpty()) {
        val msg = errors.firstOrNull()?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
            ?: "User status update failed"
        throw GitHubApiException(422, msg)
    }
}

suspend fun GitHubExtendedApi.upvoteDiscussion(discussionId: String) {
    val query = """
        mutation(${'$'}subjectId: ID!) {
          addUpvote(input: {subjectId: ${'$'}subjectId}) {
            subject { upvoteCount }
          }
        }
    """.trimIndent()
    val payload = buildJsonObject {
        put("query", query)
        put("variables", buildJsonObject { put("subjectId", discussionId) })
    }.toString()
    val raw = api.postRawJson("$baseUrl/graphql", payload)
    val root = sharedGitHubJson.parseToJsonElement(raw).jsonObject
    val errors = root["errors"]?.jsonArray
    if (!errors.isNullOrEmpty()) {
        val msg = errors.firstOrNull()?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
            ?: "Upvote failed"
        throw GitHubApiException(422, msg)
    }
}

suspend fun GitHubExtendedApi.setDiscussionLocked(discussionId: String, lock: Boolean) {
    val op = if (lock) "lockLockable" else "unlockLockable"
    val query = """
        mutation(${'$'}id: ID!) {
          $op(input: {lockableId: ${'$'}id}) {
            lockedRecord { locked }
          }
        }
    """.trimIndent()
    val payload = buildJsonObject {
        put("query", query)
        put("variables", buildJsonObject { put("id", discussionId) })
    }.toString()
    val raw = api.postRawJson("$baseUrl/graphql", payload)
    val root = sharedGitHubJson.parseToJsonElement(raw).jsonObject
    val errors = root["errors"]?.jsonArray
    if (!errors.isNullOrEmpty()) {
        val msg = errors.firstOrNull()?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
            ?: "Lock toggle failed"
        throw GitHubApiException(422, msg)
    }
}

suspend fun GitHubExtendedApi.closeDiscussion(discussionId: String) {
    val query = """
        mutation(${'$'}id: ID!) {
          closeDiscussion(input: {discussionId: ${'$'}id, reason: RESOLVED}) {
            discussion { closed }
          }
        }
    """.trimIndent()
    val payload = buildJsonObject {
        put("query", query)
        put("variables", buildJsonObject { put("id", discussionId) })
    }.toString()
    val raw = api.postRawJson("$baseUrl/graphql", payload)
    val root = sharedGitHubJson.parseToJsonElement(raw).jsonObject
    val errors = root["errors"]?.jsonArray
    if (!errors.isNullOrEmpty()) {
        val msg = errors.firstOrNull()?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
            ?: "Close discussion failed"
        throw GitHubApiException(422, msg)
    }
}
