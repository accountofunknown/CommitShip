package io.commitship.core.github

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

// --- (v3.2.0) REST & GraphQL Extensions strictly on https://api.github.com ---


private fun checkGraphQlErrors(rawJson: String): JsonObject {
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
    return root
}

/** Filters out whitespace-only added/removed lines in a unified diff patch for Hide-Whitespace mode. */
fun filterPatchHideWhitespace(patch: String): String {
    if (patch.isBlank()) return patch
    val lines = patch.lines()
    val result = ArrayList<String>(lines.size)
    var i = 0
    while (i < lines.size) {
        val cur = lines[i]
        if (cur.startsWith("-") && !cur.startsWith("---") && i + 1 < lines.size && lines[i + 1].startsWith("+") && !lines[i + 1].startsWith("+++")) {
            val removedNorm = cur.drop(1).replace(Regex("\\s+"), "")
            val addedNorm = lines[i + 1].drop(1).replace(Regex("\\s+"), "")
            if (removedNorm == addedNorm) {
                i += 2
                continue
            }
        }
        result.add(cur)
        i++
    }
    return result.joinToString("\n")
}

// --- Discussions Create & Reply (GraphQL on https://api.github.com/graphql) ---

suspend fun GitHubExtendedApi.getRepoDiscussionMeta(owner: String, repo: String): RepoDiscussionMeta {
    val query = """
        query(${"$"}owner: String!, ${"$"}name: String!) {
          repository(owner: ${"$"}owner, name: ${"$"}name) {
            id
            discussionCategories(first: 20) {
              nodes { id name }
            }
          }
        }
    """.trimIndent()
    val payload = buildJsonObject {
        put("query", query)
        put("variables", buildJsonObject { put("owner", owner); put("name", repo) })
    }.toString()
    val root = checkGraphQlErrors(api.postRawJson("$baseUrl/graphql", payload))
    val repoObj = root["data"]?.let { it as? JsonObject }?.get("repository")?.let { it as? JsonObject }
        ?: return RepoDiscussionMeta()
    val repoId = (repoObj["id"] as? JsonPrimitive)?.contentOrNull.orEmpty()
    val cats = repoObj["discussionCategories"]?.let { it as? JsonObject }?.get("nodes")?.jsonArray
        ?.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val id = (obj["id"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            val name = (obj["name"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            DiscussionCategoryItem(id = id, name = name)
        }.orEmpty()
    return RepoDiscussionMeta(repositoryId = repoId, categories = cats)
}

suspend fun GitHubExtendedApi.createDiscussion(
    repositoryId: String,
    categoryId: String,
    title: String,
    body: String,
) {
    require(repositoryId.isNotBlank() && categoryId.isNotBlank()) { "Discussion repository/category unavailable" }
    require(title.isNotBlank() && body.isNotBlank()) { "Title and body are required" }
    val mutation = """
        mutation(${"$"}repoId: ID!, ${"$"}catId: ID!, ${"$"}title: String!, ${"$"}body: String!) {
          createDiscussion(input: {repositoryId: ${"$"}repoId, categoryId: ${"$"}catId, title: ${"$"}title, body: ${"$"}body}) {
            discussion { id number }
          }
        }
    """.trimIndent()
    val payload = buildJsonObject {
        put("query", mutation)
        put(
            "variables",
            buildJsonObject {
                put("repoId", repositoryId)
                put("catId", categoryId)
                put("title", title.trim())
                put("body", body.trim())
            },
        )
    }.toString()
    checkGraphQlErrors(api.postRawJson("$baseUrl/graphql", payload))
}

suspend fun GitHubExtendedApi.addDiscussionComment(discussionId: String, body: String) {
    require(discussionId.isNotBlank()) { "Discussion ID unavailable" }
    require(body.isNotBlank()) { "Reply body cannot be empty" }
    val mutation = """
        mutation(${"$"}id: ID!, ${"$"}body: String!) {
          addDiscussionComment(input: {discussionId: ${"$"}id, body: ${"$"}body}) {
            comment { id }
          }
        }
    """.trimIndent()
    val payload = buildJsonObject {
        put("query", mutation)
        put("variables", buildJsonObject { put("id", discussionId); put("body", body.trim()) })
    }.toString()
    checkGraphQlErrors(api.postRawJson("$baseUrl/graphql", payload))
}

// --- PR Inline Diff Comment ---

suspend fun GitHubExtendedApi.createPullRequestReviewComment(
    owner: String,
    repo: String,
    pullNumber: Int,
    commitId: String,
    path: String,
    line: Int,
    body: String,
): PullRequestReviewCommentItem {
    require(commitId.isNotBlank() && path.isNotBlank() && body.isNotBlank() && line > 0) {
        "Valid file path, positive line number, and comment body are required"
    }
    val payload = buildJsonObject {
        put("body", body.trim())
        put("commit_id", commitId)
        put("path", path.trim())
        put("line", line)
        put("side", "RIGHT")
    }
    return api.postJson(
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/pulls/$pullNumber/comments",
        payload = payload,
    )
}

// --- Issue Pin / Unpin (GraphQL) ---

suspend fun GitHubExtendedApi.setIssuePinned(issueNodeId: String, pin: Boolean) {
    require(issueNodeId.isNotBlank()) { "Issue node_id is unavailable" }
    val op = if (pin) "pinIssue" else "unpinIssue"
    val mutation = """
        mutation(${"$"}id: ID!) {
          $op(input: {issueId: ${"$"}id}) {
            issue { id }
          }
        }
    """.trimIndent()
    val payload = buildJsonObject {
        put("query", mutation)
        put("variables", buildJsonObject { put("id", issueNodeId) })
    }.toString()
    checkGraphQlErrors(api.postRawJson("$baseUrl/graphql", payload))
}

// --- Projects v2 Viewer (GraphQL) ---

fun parseProjectsV2GraphQl(rawJson: String): List<ProjectV2Item> {
    val root = checkGraphQlErrors(rawJson)
    val nodes = root["data"]
        ?.let { it as? JsonObject }
        ?.get("repository")
        ?.let { it as? JsonObject }
        ?.get("projectsV2")
        ?.let { it as? JsonObject }
        ?.get("nodes")
        ?.jsonArray ?: return emptyList()
    return nodes.mapNotNull { el ->
        val obj = el as? JsonObject ?: return@mapNotNull null
        val id = (obj["id"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
        val title = (obj["title"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
        ProjectV2Item(
            id = id,
            number = (obj["number"] as? JsonPrimitive)?.intOrNull ?: 0,
            title = title,
            shortDescription = (obj["shortDescription"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
            closed = (obj["closed"] as? JsonPrimitive)?.booleanOrNull ?: false,
            url = (obj["url"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
            totalItems = (obj["items"] as? JsonObject)?.get("totalCount")?.let { it as? JsonPrimitive }?.intOrNull ?: 0,
        )
    }
}

suspend fun GitHubExtendedApi.listRepoProjectsV2(owner: String, repo: String): List<ProjectV2Item> {
    val query = """
        query(${"$"}owner: String!, ${"$"}name: String!) {
          repository(owner: ${"$"}owner, name: ${"$"}name) {
            projectsV2(first: 20) {
              nodes {
                id
                number
                title
                shortDescription
                closed
                url
                items { totalCount }
              }
            }
          }
        }
    """.trimIndent()
    val payload = buildJsonObject {
        put("query", query)
        put("variables", buildJsonObject { put("owner", owner); put("name", repo) })
    }.toString()
    return parseProjectsV2GraphQl(api.postRawJson("$baseUrl/graphql", payload))
}

// --- Dismiss Security Alerts ---

suspend fun GitHubExtendedApi.dismissDependabotAlert(
    owner: String,
    repo: String,
    alertNumber: Int,
    reason: String = "tolerable_risk",
) {
    val body = buildJsonObject {
        put("state", "dismissed")
        put("dismissed_reason", reason)
    }.toString()
    api.sendNoContent(
        method = "PATCH",
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/dependabot/alerts/$alertNumber",
        jsonBody = body,
    )
}

suspend fun GitHubExtendedApi.dismissCodeScanningAlert(
    owner: String,
    repo: String,
    alertNumber: Int,
    reason: String = "won't fix",
) {
    val body = buildJsonObject {
        put("state", "dismissed")
        put("dismissed_reason", reason)
    }.toString()
    api.sendNoContent(
        method = "PATCH",
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/code-scanning/alerts/$alertNumber",
        jsonBody = body,
    )
}

// --- Per-File Commit History & Git Blame (REST + GraphQL) ---

suspend fun GitHubExtendedApi.listFileCommits(
    owner: String,
    repo: String,
    path: String,
    branch: String,
): List<CommitListItem> = api.getJson(
    "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/commits?sha=${api.enc(branch)}&path=${api.enc(path.trim())}&per_page=20"
)

fun parseGitBlameGraphQl(rawJson: String): List<BlameRangeItem> {
    val root = checkGraphQlErrors(rawJson)
    val ranges = root["data"]
        ?.let { it as? JsonObject }
        ?.get("repository")
        ?.let { it as? JsonObject }
        ?.get("object")
        ?.let { it as? JsonObject }
        ?.get("blame")
        ?.let { it as? JsonObject }
        ?.get("ranges")
        ?.jsonArray ?: return emptyList()
    return ranges.mapNotNull { el ->
        val obj = el as? JsonObject ?: return@mapNotNull null
        val commit = obj["commit"] as? JsonObject ?: return@mapNotNull null
        val author = commit["author"] as? JsonObject
        BlameRangeItem(
            startingLine = (obj["startingLine"] as? JsonPrimitive)?.intOrNull ?: 1,
            endingLine = (obj["endingLine"] as? JsonPrimitive)?.intOrNull ?: 1,
            commitOid = (commit["oid"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
            shortOid = (commit["abbreviatedOid"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
            authorName = (author?.get("name") as? JsonPrimitive)?.contentOrNull.orEmpty(),
            headline = (commit["messageHeadline"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
        )
    }
}

suspend fun GitHubExtendedApi.getFileBlame(
    owner: String,
    repo: String,
    branch: String,
    path: String,
): List<BlameRangeItem> {
    val cleanPath = path.trim().removePrefix("/")
    require(cleanPath.isNotEmpty()) { "File path cannot be empty" }
    val query = """
        query(${"$"}owner: String!, ${"$"}name: String!, ${"$"}expr: String!, ${"$"}path: String!) {
          repository(owner: ${"$"}owner, name: ${"$"}name) {
            object(expression: ${"$"}expr) {
              ... on Commit {
                blame(path: ${"$"}path) {
                  ranges {
                    startingLine
                    endingLine
                    commit {
                      oid
                      abbreviatedOid
                      messageHeadline
                      author { name }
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
        put(
            "variables",
            buildJsonObject {
                put("owner", owner)
                put("name", repo)
                put("expr", branch)
                put("path", cleanPath)
            },
        )
    }.toString()
    return parseGitBlameGraphQl(api.postRawJson("$baseUrl/graphql", payload))
}

// --- Gist Edit & Fork ---

suspend fun GitHubExtendedApi.updateGist(
    gistId: String,
    filename: String,
    content: String,
    description: String,
): GitHubGistItem {
    val cleanFile = filename.trim()
    require(cleanFile.isNotEmpty() && content.isNotEmpty()) { "Filename and content are required" }
    val payload = buildJsonObject {
        put("description", description.trim())
        put(
            "files",
            buildJsonObject {
                put(cleanFile, buildJsonObject { put("content", content) })
            },
        )
    }
    return api.patchJson(url = "$baseUrl/gists/${api.enc(gistId)}", payload = payload)
}

suspend fun GitHubExtendedApi.forkGist(gistId: String): GitHubGistItem =
    api.postJson(url = "$baseUrl/gists/${api.enc(gistId)}/forks", payload = emptyMap<String, String>())

// --- User Block / Unblock ---

suspend fun GitHubExtendedApi.listBlockedUsers(): List<SocialUserItem> =
    api.getJson("$baseUrl/user/blocks?per_page=30")

suspend fun GitHubExtendedApi.setUserBlocked(username: String, block: Boolean) {
    val clean = username.trim().removePrefix("@")
    require(clean.isNotEmpty()) { "Username cannot be empty" }
    api.sendNoContent(
        method = if (block) "PUT" else "DELETE",
        url = "$baseUrl/user/blocks/${api.enc(clean)}",
    )
}
