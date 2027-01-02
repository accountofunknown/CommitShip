package io.commitship.core.github

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// --- PR Check Runs, Review Comments, Actions Variables/Deployments, Insights/Security, Gists ---

@Serializable
data class CheckRunItem(
    val id: Long = 0L,
    val name: String = "",
    val status: String = "",
    val conclusion: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class CheckRunsResponse(
    @SerialName("total_count") val totalCount: Int = 0,
    @SerialName("check_runs") val checkRuns: List<CheckRunItem> = emptyList(),
)

@Serializable
data class PullRequestReviewCommentItem(
    val id: Long = 0L,
    val path: String = "",
    val line: Int? = null,
    @SerialName("original_line") val originalLine: Int? = null,
    val body: String = "",
    val user: GitHubOwner? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class RequestReviewersPayload(
    val reviewers: List<String>,
)

@Serializable
data class ActionsVariableItem(
    val name: String = "",
    val value: String = "",
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
)

@Serializable
data class ActionsVariablesResponse(
    @SerialName("total_count") val totalCount: Int = 0,
    val variables: List<ActionsVariableItem> = emptyList(),
)

@Serializable
data class ActionsVariableRequest(
    val name: String,
    val value: String,
)

@Serializable
data class RepoEnvironmentItem(
    val id: Long = 0L,
    val name: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class RepoEnvironmentsResponse(
    @SerialName("total_count") val totalCount: Int = 0,
    val environments: List<RepoEnvironmentItem> = emptyList(),
)

@Serializable
data class RepoDeploymentItem(
    val id: Long = 0L,
    val environment: String = "",
    val ref: String = "",
    val sha: String = "",
    val description: String? = null,
    val creator: GitHubOwner? = null,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class RepoContributorItem(
    val id: Long = 0L,
    val login: String = "",
    val contributions: Int = 0,
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class TrafficCountResponse(
    val count: Int = 0,
    val uniques: Int = 0,
)

@Serializable
data class DependabotAdvisory(
    val summary: String = "",
    val severity: String = "medium",
    @SerialName("cve_id") val cveId: String? = null,
)

@Serializable
data class DependabotAlertItem(
    val number: Int = 0,
    val state: String = "open",
    @SerialName("security_advisory") val securityAdvisory: DependabotAdvisory? = null,
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class CodeScanningRule(
    val id: String = "",
    val severity: String? = null,
    val description: String = "",
)

@Serializable
data class CodeScanningAlertItem(
    val number: Int = 0,
    val state: String = "open",
    val rule: CodeScanningRule? = null,
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class GistFileItem(
    val filename: String = "",
    val type: String? = null,
    val language: String? = null,
    val size: Long = 0L,
    val content: String? = null,
)

@Serializable
data class GitHubGistItem(
    val id: String = "",
    val description: String? = null,
    @SerialName("public") val isPublic: Boolean = false,
    val files: Map<String, GistFileItem> = emptyMap(),
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
)
