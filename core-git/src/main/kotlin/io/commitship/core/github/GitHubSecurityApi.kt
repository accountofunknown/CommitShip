package io.commitship.core.github

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// --- (v2.9.0) REST API Extensions strictly on https://api.github.com ---

private val ACTIONS_VAR_NAME_REGEX = Regex("^[A-Z_][A-Z0-9_]{0,99}$")

/** Normalizes an Actions variable name to uppercase `A-Z0-9_`, rejecting invalid names. */
fun normalizeActionsVariableName(raw: String): String {
    val clean = raw.trim().uppercase().replace(' ', '_').replace('-', '_')
    require(ACTIONS_VAR_NAME_REGEX.matches(clean)) {
        "Variable name must start with a letter or underscore and contain only A-Z, 0-9, _"
    }
    return clean
}

/** Converts GitHub `/languages` byte counts into sorted `(language, percentage)` pairs. */
fun computeLanguagePercentages(rawBytes: Map<String, Long>): List<Pair<String, Float>> {
    val total = rawBytes.values.filter { it > 0L }.sum()
    if (total <= 0L) return emptyList()
    return rawBytes.entries
        .filter { it.value > 0L }
        .sortedByDescending { it.value }
        .map { (lang, bytes) -> lang to (bytes.toFloat() / total.toFloat()) }
}

// --- PR Check Runs, Inline Review Comments & Requested Reviewers ---

suspend fun GitHubExtendedApi.listCommitCheckRuns(
    owner: String,
    repo: String,
    ref: String,
): List<CheckRunItem> = api.getJson<CheckRunsResponse>(
    "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/commits/${api.enc(ref)}/check-runs?per_page=50"
).checkRuns

suspend fun GitHubExtendedApi.listPullRequestReviewComments(
    owner: String,
    repo: String,
    pullNumber: Int,
): List<PullRequestReviewCommentItem> = api.getJson(
    "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/pulls/$pullNumber/comments?per_page=50"
)

suspend fun GitHubExtendedApi.requestPullRequestReviewers(
    owner: String,
    repo: String,
    pullNumber: Int,
    reviewers: List<String>,
): GitHubPullRequestItem {
    val cleaned = reviewers.map { it.trim().removePrefix("@") }.filter { it.isNotEmpty() }.distinct()
    require(cleaned.isNotEmpty()) { "Enter at least one reviewer username" }
    return api.postJson(
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/pulls/$pullNumber/requested_reviewers",
        payload = RequestReviewersPayload(reviewers = cleaned),
    )
}

// --- Actions Variables CRUD, Environments & Deployments ---

suspend fun GitHubExtendedApi.listActionsVariables(
    owner: String,
    repo: String,
): List<ActionsVariableItem> = api.getJson<ActionsVariablesResponse>(
    "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/actions/variables?per_page=50"
).variables

suspend fun GitHubExtendedApi.createActionsVariable(
    owner: String,
    repo: String,
    name: String,
    value: String,
) {
    val normalized = normalizeActionsVariableName(name)
    val payload = buildJsonObject {
        put("name", normalized)
        put("value", value)
    }.toString()
    api.sendNoContent(
        method = "POST",
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/actions/variables",
        jsonBody = payload,
    )
}

suspend fun GitHubExtendedApi.updateActionsVariable(
    owner: String,
    repo: String,
    name: String,
    value: String,
) {
    val normalized = normalizeActionsVariableName(name)
    val payload = buildJsonObject {
        put("name", normalized)
        put("value", value)
    }.toString()
    api.sendNoContent(
        method = "PATCH",
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/actions/variables/${api.enc(normalized)}",
        jsonBody = payload,
    )
}

suspend fun GitHubExtendedApi.deleteActionsVariable(
    owner: String,
    repo: String,
    name: String,
) {
    api.sendNoContent(
        method = "DELETE",
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/actions/variables/${api.enc(name.trim())}",
    )
}

suspend fun GitHubExtendedApi.listRepoEnvironments(
    owner: String,
    repo: String,
): List<RepoEnvironmentItem> = api.getJson<RepoEnvironmentsResponse>(
    "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/environments?per_page=30"
).environments

suspend fun GitHubExtendedApi.listRepoDeployments(
    owner: String,
    repo: String,
): List<RepoDeploymentItem> = api.getJson(
    "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/deployments?per_page=30"
)

// --- Repo Insights (Languages, Traffic, Contributors) & Security Alerts ---

suspend fun GitHubExtendedApi.getRepoLanguages(
    owner: String,
    repo: String,
): Map<String, Long> = api.getJson(
    "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/languages"
)

suspend fun GitHubExtendedApi.getRepoTrafficViews(
    owner: String,
    repo: String,
): TrafficCountResponse = api.getJson(
    "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/traffic/views"
)

suspend fun GitHubExtendedApi.getRepoTrafficClones(
    owner: String,
    repo: String,
): TrafficCountResponse = api.getJson(
    "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/traffic/clones"
)

suspend fun GitHubExtendedApi.listRepoContributors(
    owner: String,
    repo: String,
): List<RepoContributorItem> = api.getJson(
    "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/contributors?per_page=20"
)

suspend fun GitHubExtendedApi.listDependabotAlerts(
    owner: String,
    repo: String,
): List<DependabotAlertItem> = api.getJson(
    "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/dependabot/alerts?state=open&per_page=30"
)

suspend fun GitHubExtendedApi.listCodeScanningAlerts(
    owner: String,
    repo: String,
): List<CodeScanningAlertItem> = api.getJson(
    "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/code-scanning/alerts?state=open&per_page=30"
)

// --- Gists ---

suspend fun GitHubExtendedApi.listUserGists(): List<GitHubGistItem> =
    api.getJson("$baseUrl/gists?per_page=40")

suspend fun GitHubExtendedApi.getGistDetail(gistId: String): GitHubGistItem =
    api.getJson("$baseUrl/gists/${api.enc(gistId)}")

suspend fun GitHubExtendedApi.createGist(
    filename: String,
    content: String,
    description: String,
    isPublic: Boolean,
): GitHubGistItem {
    val cleanFile = filename.trim()
    require(cleanFile.isNotEmpty()) { "Filename cannot be empty" }
    require(content.isNotEmpty()) { "Gist content cannot be empty" }
    val payload = buildJsonObject {
        put("description", description.trim())
        put("public", isPublic)
        put(
            "files",
            buildJsonObject {
                put(cleanFile, buildJsonObject { put("content", content) })
            },
        )
    }
    return api.postJson(url = "$baseUrl/gists", payload = payload)
}

suspend fun GitHubExtendedApi.deleteGist(gistId: String) {
    api.sendNoContent(
        method = "DELETE",
        url = "$baseUrl/gists/${api.enc(gistId)}",
    )
}
