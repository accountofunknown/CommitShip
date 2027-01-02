package io.commitship.core.github

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okio.ByteString.Companion.decodeBase64

private val sharedGitHubJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
}

// ── Pure helpers (tested on JVM) ─────────────────────────────────────────────

/**
 * Parses a unified diff patch into paired left/right rows for Side-by-Side diff rendering.
 */
fun parseSideBySideDiff(patch: String): List<SideBySideDiffRow> {
    if (patch.isBlank()) return emptyList()
    val rows = mutableListOf<SideBySideDiffRow>()
    var leftLine = 1
    var rightLine = 1
    val hunkRe = Regex("""^@@ -(\d+)(?:,\d+)? \+(\d+)(?:,\d+)? @@.*""")
    val removedBuf = mutableListOf<Pair<Int, String>>()
    val addedBuf = mutableListOf<Pair<Int, String>>()

    fun flushPending() {
        val count = maxOf(removedBuf.size, addedBuf.size)
        for (i in 0 until count) {
            val l = removedBuf.getOrNull(i)
            val r = addedBuf.getOrNull(i)
            rows += SideBySideDiffRow(
                leftLineNum = l?.first,
                leftText = l?.second ?: "",
                leftType = if (l != null) '-' else ' ',
                rightLineNum = r?.first,
                rightText = r?.second ?: "",
                rightType = if (r != null) '+' else ' ',
            )
        }
        removedBuf.clear()
        addedBuf.clear()
    }

    for (raw in patch.lines()) {
        val hm = hunkRe.matchEntire(raw)
        if (hm != null) {
            flushPending()
            leftLine = hm.groupValues[1].toIntOrNull() ?: 1
            rightLine = hm.groupValues[2].toIntOrNull() ?: 1
            rows += SideBySideDiffRow(null, raw, 'H', null, raw, 'H')
            continue
        }
        when {
            raw.startsWith("-") && !raw.startsWith("---") -> {
                removedBuf += leftLine to raw.drop(1)
                leftLine++
            }
            raw.startsWith("+") && !raw.startsWith("+++") -> {
                addedBuf += rightLine to raw.drop(1)
                rightLine++
            }
            raw.startsWith("\\") -> Unit
            else -> {
                flushPending()
                val text = if (raw.startsWith(" ")) raw.drop(1) else raw
                rows += SideBySideDiffRow(leftLine, text, ' ', rightLine, text, ' ')
                leftLine++
                rightLine++
            }
        }
    }
    flushPending()
    return rows
}

/**
 * Parses a GitHub CODEOWNERS file into pattern -> owners rules.
 */
fun parseCodeowners(content: String): List<CodeownersRule> =
    content.lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .mapNotNull { line ->
            val parts = line.split(Regex("""\s+"""))
            if (parts.size < 2) null
            else CodeownersRule(pattern = parts.first(), owners = parts.drop(1))
        }

/**
 * Toggles the N-th Markdown tasklist checkbox (`- [ ]` <-> `- [x]`) in an issue/PR body.
 */
fun toggleMarkdownTaskItem(body: String, taskIndex: Int): String {
    val lines = body.lines().toMutableList()
    val re = Regex("""^(\s*[-*+]\s+\[)([ xX])(\].*)$""")
    var seen = 0
    for (i in lines.indices) {
        val m = re.matchEntire(lines[i]) ?: continue
        if (seen == taskIndex) {
            val next = if (m.groupValues[2].equals("x", ignoreCase = true)) " " else "x"
            lines[i] = "${m.groupValues[1]}$next${m.groupValues[3]}"
            break
        }
        seen++
    }
    return lines.joinToString("\n")
}

/**
 * Extracts `(checkedCount, totalCount)` for Markdown tasklist checkboxes in [body].
 */
fun countMarkdownTasks(body: String): Pair<Int, Int> {
    val re = Regex("""^\s*[-*+]\s+\[([ xX])\]""")
    var checked = 0
    var total = 0
    for (line in body.lines()) {
        val m = re.find(line) ?: continue
        total++
        if (m.groupValues[1].equals("x", ignoreCase = true)) checked++
    }
    return checked to total
}

/**
 * Parses `.gitmodules` INI content into [GitSubmoduleItem] entries.
 */
fun parseGitmodules(content: String): List<GitSubmoduleItem> {
    val result = mutableListOf<GitSubmoduleItem>()
    var curName: String? = null
    var curPath = ""
    var curUrl = ""
    fun flush() {
        val n = curName
        if (!n.isNullOrBlank() && curPath.isNotBlank()) {
            result += GitSubmoduleItem(name = n, path = curPath, url = curUrl)
        }
        curName = null
        curPath = ""
        curUrl = ""
    }
    val headerRe = Regex("""^\[submodule\s+"([^"]+)"\]$""")
    for (raw in content.lines()) {
        val line = raw.trim()
        val hm = headerRe.matchEntire(line)
        if (hm != null) {
            flush()
            curName = hm.groupValues[1]
            continue
        }
        val eq = line.indexOf('=')
        if (eq > 0 && curName != null) {
            val k = line.substring(0, eq).trim()
            val v = line.substring(eq + 1).trim()
            if (k == "path") curPath = v
            if (k == "url") curUrl = v
        }
    }
    flush()
    return result
}

/**
 * Parses Git LFS tracked patterns from `.gitattributes`.
 */
fun parseGitLfsPatterns(gitattributes: String): List<String> =
    gitattributes.lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains("filter=lfs") }
        .map { it.substringBefore(' ').trim() }
        .distinct()

/**
 * Parses GraphQL `contributionsCollection.contributionCalendar` JSON into [ContributionCalendarSummary].
 */
fun parseContributionCalendarGraphQl(rawJson: String): ContributionCalendarSummary {
    val root = sharedGitHubJson.parseToJsonElement(rawJson).jsonObject
    val cal = root["data"]?.jsonObject
        ?.get("viewer")?.jsonObject
        ?.get("contributionsCollection")?.jsonObject
        ?.get("contributionCalendar")?.jsonObject
        ?: return ContributionCalendarSummary()
    val total = cal["totalContributions"]?.jsonPrimitive?.intOrNull ?: 0
    val days = mutableListOf<ContributionDayItem>()
    val weeks = cal["weeks"]?.jsonArray ?: return ContributionCalendarSummary(total, emptyList())
    for (w in weeks) {
        val cdays = w.jsonObject["contributionDays"]?.jsonArray ?: continue
        for (d in cdays) {
            val obj = d.jsonObject
            val date = obj["date"]?.jsonPrimitive?.content ?: continue
            val count = obj["contributionCount"]?.jsonPrimitive?.intOrNull ?: 0
            days += ContributionDayItem(date = date, count = count)
        }
    }
    return ContributionCalendarSummary(totalContributions = total, recentDays = days.takeLast(84))
}

// ── Screen #7: PR Timeline, CODEOWNERS, Pending Review, Revert PR ────────────

suspend fun GitHubExtendedApi.listPrTimelineEvents(
    owner: String,
    repo: String,
    prNumber: Int,
): List<PrTimelineEventItem> =
    api.getJson("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/issues/$prNumber/timeline?per_page=50")

suspend fun GitHubExtendedApi.loadCodeownersRules(owner: String, repo: String): List<CodeownersRule> {
    val candidates = listOf(".github/CODEOWNERS", "CODEOWNERS", "docs/CODEOWNERS")
    for (path in candidates) {
        val text = runCatching { fetchRepoTextFile(owner, repo, path) }.getOrNull()
        if (!text.isNullOrBlank()) return parseCodeowners(text)
    }
    return emptyList()
}

internal suspend fun GitHubExtendedApi.fetchRepoTextFile(owner: String, repo: String, path: String): String {
    val obj = api.getJson<JsonObject>("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/contents/${api.encPath(path)}")
    val b64 = obj["content"]?.jsonPrimitive?.content?.replace("\n", "")?.replace("\r", "").orEmpty()
    if (b64.isBlank()) return ""
    return b64.decodeBase64()?.utf8().orEmpty()
}

suspend fun GitHubExtendedApi.submitBatchedPrReview(
    owner: String,
    repo: String,
    prNumber: Int,
    event: String, // COMMENT, APPROVE, REQUEST_CHANGES
    body: String,
    comments: List<PendingReviewDraftComment>,
) {
    val payload = buildJsonObject {
        put("event", event)
        if (body.isNotBlank()) put("body", body)
        if (comments.isNotEmpty()) {
            put(
                "comments",
                buildJsonArray {
                    for (c in comments) {
                        add(
                            buildJsonObject {
                                put("path", c.path)
                                put("line", c.line)
                                put("side", c.side)
                                put("body", c.body)
                            },
                        )
                    }
                },
            )
        }
    }.toString()
    api.postRawJson("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/pulls/$prNumber/reviews", payload)
}

suspend fun GitHubExtendedApi.revertPullRequest(prNodeId: String, title: String? = null) {
    val query = """
        mutation(${'$'}id: ID!, ${'$'}title: String) {
          revertPullRequest(input: {pullRequestId: ${'$'}id, title: ${'$'}title}) {
            revertPullRequest { number url }
          }
        }
    """.trimIndent()
    val payload = buildJsonObject {
        put("query", query)
        put(
            "variables",
            buildJsonObject {
                put("id", prNodeId)
                if (!title.isNullOrBlank()) put("title", title)
            },
        )
    }.toString()
    api.postRawJson("$baseUrl/graphql", payload)
}

// ── Screen #8: Issue Templates, Sub-Issues, Transfer, Convert, Minimize, Community, Projects v2 Draft

suspend fun GitHubExtendedApi.listIssueTemplates(owner: String, repo: String): List<RepoContentEntry> =
    runCatching {
        api.getJson<List<RepoContentEntry>>(
            "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/contents/.github/ISSUE_TEMPLATE",
        )
    }.getOrDefault(emptyList())

suspend fun GitHubExtendedApi.updateIssueBody(
    owner: String,
    repo: String,
    issueNumber: Int,
    newBody: String,
) {
    val payload = buildJsonObject { put("body", newBody) }.toString()
    api.sendNoContent("PATCH", "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/issues/$issueNumber", payload)
}

suspend fun GitHubExtendedApi.listSubIssues(owner: String, repo: String, issueNumber: Int): List<SubIssueItem> =
    runCatching {
        api.getJson<List<SubIssueItem>>(
            "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/issues/$issueNumber/sub_issues?per_page=30",
        )
    }.getOrDefault(emptyList())

suspend fun GitHubExtendedApi.transferIssue(issueNodeId: String, targetRepoNodeId: String) {
    val query = """
        mutation(${'$'}issueId: ID!, ${'$'}repoId: ID!) {
          transferIssue(input: {issueId: ${'$'}issueId, repositoryId: ${'$'}repoId}) {
            issue { number url }
          }
        }
    """.trimIndent()
    val payload = buildJsonObject {
        put("query", query)
        put("variables", buildJsonObject { put("issueId", issueNodeId); put("repoId", targetRepoNodeId) })
    }.toString()
    api.postRawJson("$baseUrl/graphql", payload)
}

suspend fun GitHubExtendedApi.convertIssueToDiscussion(issueNodeId: String, categoryId: String) {
    val query = """
        mutation(${'$'}issueId: ID!, ${'$'}catId: ID!) {
          convertIssueToDiscussion(input: {issueId: ${'$'}issueId, categoryId: ${'$'}catId}) {
            discussion { number url }
          }
        }
    """.trimIndent()
    val payload = buildJsonObject {
        put("query", query)
        put("variables", buildJsonObject { put("issueId", issueNodeId); put("catId", categoryId) })
    }.toString()
    api.postRawJson("$baseUrl/graphql", payload)
}

suspend fun GitHubExtendedApi.minimizeComment(commentNodeId: String, classifier: String = "OFF_TOPIC") {
    val query = """
        mutation(${'$'}id: ID!, ${'$'}reason: ReportedContentClassifiers!) {
          minimizeComment(input: {subjectId: ${'$'}id, classifier: ${'$'}reason}) {
            minimizedComment { isMinimized }
          }
        }
    """.trimIndent()
    val payload = buildJsonObject {
        put("query", query)
        put("variables", buildJsonObject { put("id", commentNodeId); put("reason", classifier) })
    }.toString()
    api.postRawJson("$baseUrl/graphql", payload)
}

suspend fun GitHubExtendedApi.addProjectV2DraftIssue(projectId: String, title: String, body: String = "") {
    val query = """
        mutation(${'$'}projectId: ID!, ${'$'}title: String!, ${'$'}body: String) {
          addProjectV2DraftIssue(input: {projectId: ${'$'}projectId, title: ${'$'}title, body: ${'$'}body}) {
            projectItem { id }
          }
        }
    """.trimIndent()
    val payload = buildJsonObject {
        put("query", query)
        put(
            "variables",
            buildJsonObject {
                put("projectId", projectId)
                put("title", title)
                if (body.isNotBlank()) put("body", body)
            },
        )
    }.toString()
    api.postRawJson("$baseUrl/graphql", payload)
}

suspend fun GitHubExtendedApi.getCommunityProfile(owner: String, repo: String): CommunityProfileResponse =
    api.getJson("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/community/profile")

// ── Screen #9: Check-Run Annotations, Delete Release Asset, Pages, GHCR ──────

suspend fun GitHubExtendedApi.listCheckRunAnnotations(
    owner: String,
    repo: String,
    checkRunId: Long,
): List<CheckRunAnnotationItem> =
    api.getJson("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/check-runs/$checkRunId/annotations?per_page=30")

suspend fun GitHubExtendedApi.deleteReleaseAsset(owner: String, repo: String, assetId: Long) {
    api.sendNoContent("DELETE", "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/releases/assets/$assetId")
}

suspend fun GitHubExtendedApi.getGitHubPagesInfo(owner: String, repo: String): GitHubPagesInfo? =
    runCatching { api.getJson<GitHubPagesInfo>("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/pages") }.getOrNull()

suspend fun GitHubExtendedApi.listUserContainerPackages(): List<GitHubPackageItem> =
    runCatching { api.getJson<List<GitHubPackageItem>>("$baseUrl/user/packages?package_type=container&per_page=20") }
        .getOrDefault(emptyList())

// ── Screen #10: Security Advisories, Tag Protection, Autolinks, Traffic, Webhooks, Deploy Keys, Transfer

suspend fun GitHubExtendedApi.listSecurityAdvisories(owner: String, repo: String): List<SecurityAdvisoryItem> =
    runCatching { api.getJson<List<SecurityAdvisoryItem>>("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/security-advisories") }
        .getOrDefault(emptyList())

suspend fun GitHubExtendedApi.createDraftSecurityAdvisory(
    owner: String,
    repo: String,
    summary: String,
    description: String,
    severity: String = "medium",
) {
    val payload = buildJsonObject {
        put("summary", summary)
        put("description", description)
        put("severity", severity)
    }.toString()
    api.postRawJson("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/security-advisories", payload)
}

suspend fun GitHubExtendedApi.listTagProtection(owner: String, repo: String): List<TagProtectionItem> =
    runCatching { api.getJson<List<TagProtectionItem>>("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/tags/protection") }
        .getOrDefault(emptyList())

suspend fun GitHubExtendedApi.listAutolinks(owner: String, repo: String): List<RepoAutolinkItem> =
    runCatching { api.getJson<List<RepoAutolinkItem>>("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/autolinks") }
        .getOrDefault(emptyList())

suspend fun GitHubExtendedApi.createAutolink(
    owner: String,
    repo: String,
    keyPrefix: String,
    urlTemplate: String,
) {
    val payload = buildJsonObject {
        put("key_prefix", keyPrefix)
        put("url_template", urlTemplate)
        put("is_alphanumeric", true)
    }.toString()
    api.postRawJson("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/autolinks", payload)
}

suspend fun GitHubExtendedApi.getTopTrafficReferrers(owner: String, repo: String): List<TrafficReferrerItem> =
    runCatching { api.getJson<List<TrafficReferrerItem>>("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/traffic/popular/referrers") }
        .getOrDefault(emptyList())

suspend fun GitHubExtendedApi.getTopTrafficPaths(owner: String, repo: String): List<TrafficPathItem> =
    runCatching { api.getJson<List<TrafficPathItem>>("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/traffic/popular/paths") }
        .getOrDefault(emptyList())

suspend fun GitHubExtendedApi.listRepoWebhooks(owner: String, repo: String): List<RepoWebhookItem> =
    runCatching { api.getJson<List<RepoWebhookItem>>("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/hooks?per_page=20") }
        .getOrDefault(emptyList())

suspend fun GitHubExtendedApi.redeliverLatestWebhook(owner: String, repo: String, hookId: Long): Boolean {
    val deliveries = runCatching {
        api.getJson<List<WebhookDeliveryItem>>("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/hooks/$hookId/deliveries?per_page=1")
    }.getOrDefault(emptyList())
    val latest = deliveries.firstOrNull() ?: return false
    api.sendNoContent("POST", "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/hooks/$hookId/deliveries/${latest.id}/attempts")
    return true
}

suspend fun GitHubExtendedApi.listRepoDeployKeys(owner: String, repo: String): List<RepoDeployKeyItem> =
    runCatching { api.getJson<List<RepoDeployKeyItem>>("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/keys?per_page=20") }
        .getOrDefault(emptyList())

suspend fun GitHubExtendedApi.transferRepository(owner: String, repo: String, newOwner: String) {
    val payload = buildJsonObject { put("new_owner", newOwner) }.toString()
    api.postRawJson("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/transfer", payload)
}

// ── Screen #11: Discussion Pin/Delete/Answer, Commit Comments, Submodules/LFS ─

suspend fun GitHubExtendedApi.pinDiscussion(discussionNodeId: String) {
    val query = """
        mutation(${'$'}id: ID!) {
          pinDiscussion(input: {discussionId: ${'$'}id}) { discussion { id } }
        }
    """.trimIndent()
    api.postRawJson(
        "$baseUrl/graphql",
        buildJsonObject {
            put("query", query)
            put("variables", buildJsonObject { put("id", discussionNodeId) })
        }.toString(),
    )
}

suspend fun GitHubExtendedApi.deleteDiscussion(discussionNodeId: String) {
    val query = """
        mutation(${'$'}id: ID!) {
          deleteDiscussion(input: {id: ${'$'}id}) { discussion { id } }
        }
    """.trimIndent()
    api.postRawJson(
        "$baseUrl/graphql",
        buildJsonObject {
            put("query", query)
            put("variables", buildJsonObject { put("id", discussionNodeId) })
        }.toString(),
    )
}

suspend fun GitHubExtendedApi.markDiscussionCommentAsAnswer(commentNodeId: String) {
    val query = """
        mutation(${'$'}id: ID!) {
          markDiscussionCommentAsAnswer(input: {id: ${'$'}id}) { discussion { id } }
        }
    """.trimIndent()
    api.postRawJson(
        "$baseUrl/graphql",
        buildJsonObject {
            put("query", query)
            put("variables", buildJsonObject { put("id", commentNodeId) })
        }.toString(),
    )
}

suspend fun GitHubExtendedApi.listCommitComments(owner: String, repo: String, sha: String): List<CommitLineCommentItem> =
    runCatching {
        api.getJson<List<CommitLineCommentItem>>("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/commits/${api.enc(sha)}/comments?per_page=30")
    }.getOrDefault(emptyList())

suspend fun GitHubExtendedApi.createCommitComment(
    owner: String,
    repo: String,
    sha: String,
    body: String,
    path: String? = null,
    line: Int? = null,
) {
    val payload = buildJsonObject {
        put("body", body)
        if (!path.isNullOrBlank()) put("path", path)
        if (line != null && line > 0) put("position", line)
    }.toString()
    api.postRawJson("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/commits/${api.enc(sha)}/comments", payload)
}

suspend fun GitHubExtendedApi.loadRepoSubmodulesAndLfs(
    owner: String,
    repo: String,
): Pair<List<GitSubmoduleItem>, List<String>> {
    val subText = runCatching { fetchRepoTextFile(owner, repo, ".gitmodules") }.getOrDefault("")
    val attrText = runCatching { fetchRepoTextFile(owner, repo, ".gitattributes") }.getOrDefault("")
    return parseGitmodules(subText) to parseGitLfsPatterns(attrText)
}

// ── Screen #12: Tag from Commit, Gist Revisions, Codespace Export ───────────

suspend fun GitHubExtendedApi.createLightweightTag(owner: String, repo: String, tagName: String, commitSha: String) {
    val payload = buildJsonObject {
        put("ref", "refs/tags/$tagName")
        put("sha", commitSha)
    }.toString()
    api.postRawJson("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/git/refs", payload)
}

suspend fun GitHubExtendedApi.listGistRevisions(gistId: String): List<GistRevisionItem> =
    runCatching { api.getJson<List<GistRevisionItem>>("$baseUrl/gists/${api.enc(gistId)}/commits?per_page=20") }
        .getOrDefault(emptyList())

suspend fun GitHubExtendedApi.exportCodespaceToBranch(codespaceName: String) {
    api.sendNoContent("POST", "$baseUrl/user/codespaces/${api.enc(codespaceName)}/exports")
}

// ── Screen #13 & #14: Search Commits/Topics, Emails, Notif Done, Rename, Custom Props, Orgs, Activity, Contributions

suspend fun GitHubExtendedApi.searchCommits(query: String): List<CommitSearchResultItem> =
    api.getJson<CommitSearchResponse>("$baseUrl/search/commits?q=${api.enc(query)}&per_page=20").items

suspend fun GitHubExtendedApi.searchTopics(query: String): List<TopicSearchItem> =
    api.getJson<TopicSearchResponse>("$baseUrl/search/topics?q=${api.enc(query)}&per_page=20").items

suspend fun GitHubExtendedApi.listMyEmails(): List<UserEmailItem> =
    runCatching { api.getJson<List<UserEmailItem>>("$baseUrl/user/emails") }.getOrDefault(emptyList())

suspend fun GitHubExtendedApi.markNotificationDone(threadId: String) {
    api.sendNoContent("DELETE", "$baseUrl/notifications/threads/${api.enc(threadId)}")
}

suspend fun GitHubExtendedApi.renameRepository(owner: String, repo: String, newName: String) {
    val payload = buildJsonObject { put("name", newName) }.toString()
    api.sendNoContent("PATCH", "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}", payload)
}

suspend fun GitHubExtendedApi.listRepoCustomProperties(owner: String, repo: String): List<RepoCustomPropertyItem> =
    runCatching { api.getJson<List<RepoCustomPropertyItem>>("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/properties/values") }
        .getOrDefault(emptyList())

suspend fun GitHubExtendedApi.listMyOrganizations(): List<GitHubOrgItem> =
    runCatching { api.getJson<List<GitHubOrgItem>>("$baseUrl/user/orgs?per_page=30") }.getOrDefault(emptyList())

suspend fun GitHubExtendedApi.listUserActivityFeed(username: String): List<UserActivityEventItem> =
    runCatching { api.getJson<List<UserActivityEventItem>>("$baseUrl/users/${api.enc(username)}/received_events?per_page=25") }
        .getOrDefault(emptyList())

suspend fun GitHubExtendedApi.getMyContributionCalendar(): ContributionCalendarSummary {
    val query = """
        query {
          viewer {
            contributionsCollection {
              contributionCalendar {
                totalContributions
                weeks {
                  contributionDays { date contributionCount }
                }
              }
            }
          }
        }
    """.trimIndent()
    val raw = api.postRawJson("$baseUrl/graphql", buildJsonObject { put("query", query) }.toString())
    return parseContributionCalendarGraphQl(raw)
}
