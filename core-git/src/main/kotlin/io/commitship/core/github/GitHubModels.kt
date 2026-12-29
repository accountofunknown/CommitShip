package io.commitship.core.github

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GitHubUser(
    val login: String,
    val name: String? = null,
    val email: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("html_url") val htmlUrl: String? = null,
)

@Serializable
data class GitHubOwner(
    val login: String,
    @SerialName("avatar_url") val avatarUrl: String? = null,
)

@Serializable
data class GitHubRepo(
    val id: Long,
    val name: String,
    @SerialName("full_name") val fullName: String,
    val owner: GitHubOwner,
    val private: Boolean = false,
    val description: String? = null,
    @SerialName("default_branch") val defaultBranch: String = "main",
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("pushed_at") val pushedAt: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class GitHubBranch(
    val name: String,
    val commit: BranchCommitRef,
    val protected: Boolean = false,
)

@Serializable
data class BranchCommitRef(
    val sha: String,
)

@Serializable
data class GitRefResponse(
    val ref: String,
    @SerialName("object") val gitObject: GitRefObject,
)

@Serializable
data class GitRefObject(
    val sha: String,
    val type: String = "commit",
)

@Serializable
data class GitCommitDetailResponse(
    val sha: String,
    val tree: GitTreeRef,
    val message: String = "",
)

@Serializable
data class GitTreeRef(
    val sha: String,
)

@Serializable
data class GitTreeResponse(
    val sha: String,
    val truncated: Boolean = false,
    val tree: List<GitTreeEntryDto> = emptyList(),
)

@Serializable
data class GitTreeEntryDto(
    val path: String,
    val mode: String,
    val type: String,
    val sha: String,
    val size: Long? = null,
)

@Serializable
data class GitBlobResponse(
    val sha: String,
    val size: Long = 0,
    val content: String = "",
    val encoding: String = "base64",
)

@Serializable
data class CreateBlobRequest(
    val content: String,
    val encoding: String = "base64",
)

@Serializable
data class CreateBlobResponse(
    val sha: String,
)

@Serializable
data class CreateTreeRequest(
    @SerialName("base_tree") val baseTree: String,
    val tree: List<CreateTreeEntryDto>,
)

/**
 * When deleting a file from a base_tree, GitHub's Git Data API requires `"sha": null`
 * to be explicitly serialized in JSON.
 */
@Serializable
data class CreateTreeEntryDto(
    val path: String,
    val mode: String,
    val type: String = "blob",
    val sha: String?,
)

@Serializable
data class CreateTreeResponse(
    val sha: String,
)

@Serializable
data class CreateCommitRequest(
    val message: String,
    val tree: String,
    val parents: List<String>,
)

@Serializable
data class CreateCommitResponse(
    val sha: String,
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class UpdateRefRequest(
    val sha: String,
    val force: Boolean = false,
)

@Serializable
data class CreateRefRequest(
    val ref: String,
    val sha: String,
)

@Serializable
data class CreatePullRequestRequest(
    val title: String,
    val body: String,
    val head: String,
    val base: String,
)

@Serializable
data class PullRequestResponse(
    val number: Int,
    @SerialName("html_url") val htmlUrl: String,
    val title: String = "",
)

@Serializable
data class CommitListItem(
    val sha: String,
    val commit: CommitInner,
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class CommitInner(
    val message: String,
    val author: CommitAuthor? = null,
)

@Serializable
data class CommitAuthor(
    val name: String = "",
    val date: String = "",
)

@Serializable
data class RepoTagItem(
    val name: String,
    val commit: BranchCommitRef,
)

@Serializable
data class CreateTagObjectRequest(
    val tag: String,
    val message: String,
    @SerialName("object") val objectSha: String,
    val type: String = "commit",
)

@Serializable
data class CreateTagObjectResponse(
    val sha: String,
    val tag: String,
)

@Serializable
data class GitHubRelease(
    val id: Long,
    @SerialName("tag_name") val tagName: String,
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class CreateReleaseRequest(
    @SerialName("tag_name") val tagName: String,
    @SerialName("target_commitish") val targetCommitish: String? = null,
    val name: String,
    val body: String,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
)

@Serializable
data class WorkflowRunsResponse(
    @SerialName("total_count") val totalCount: Int = 0,
    @SerialName("workflow_runs") val workflowRuns: List<WorkflowRun> = emptyList(),
)

@Serializable
data class WorkflowRun(
    val id: Long,
    val name: String? = null,
    @SerialName("display_title") val displayTitle: String? = null,
    @SerialName("head_branch") val headBranch: String? = null,
    @SerialName("head_sha") val headSha: String = "",
    val status: String = "",
    val conclusion: String? = null,
    @SerialName("run_number") val runNumber: Int = 0,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class GitHubErrorBody(
    val message: String? = null,
    @SerialName("documentation_url") val documentationUrl: String? = null,
)
