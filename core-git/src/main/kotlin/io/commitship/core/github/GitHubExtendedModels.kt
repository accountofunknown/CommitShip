package io.commitship.core.github

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

// --- Repository Management & Permissions ---

@Serializable
data class CreateRepoRequest(
    val name: String,
    val description: String = "",
    @SerialName("private") val isPrivate: Boolean = true,
    @SerialName("auto_init") val autoInit: Boolean = true,
)

@Serializable
data class RepoLicenseInfo(
    val key: String = "",
    val name: String = "",
    @SerialName("spdx_id") val spdxId: String? = null,
)

@Serializable
data class RepoPermissionsInfo(
    val admin: Boolean = false,
    val maintain: Boolean = false,
    val push: Boolean = false,
    val triage: Boolean = false,
    val pull: Boolean = false,
)

@Serializable
data class GitHubRepoDetail(
    val id: Long,
    val name: String,
    @SerialName("full_name") val fullName: String,
    val owner: GitHubOwner,
    @SerialName("private") val isPrivate: Boolean = false,
    val description: String? = null,
    val homepage: String? = null,
    @SerialName("default_branch") val defaultBranch: String = "main",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("stargazers_count") val stargazersCount: Int = 0,
    @SerialName("forks_count") val forksCount: Int = 0,
    @SerialName("open_issues_count") val openIssuesCount: Int = 0,
    val language: String? = null,
    val topics: List<String> = emptyList(),
    val license: RepoLicenseInfo? = null,
    val permissions: RepoPermissionsInfo? = null,
    val archived: Boolean = false,
    val fork: Boolean = false,
    @SerialName("has_issues") val hasIssues: Boolean = true,
    @SerialName("has_discussions") val hasDiscussions: Boolean = false,
)

@Serializable
data class RepoCollaborator(
    val id: Long = 0L,
    val login: String,
    @SerialName("role_name") val roleName: String? = null,
    val permissions: RepoPermissionsInfo? = null,
)

// --- Commit Detail & Branch Compare / Merge ---

@Serializable
data class CommitFileChange(
    val filename: String,
    val status: String = "modified",
    val additions: Int = 0,
    val deletions: Int = 0,
    val changes: Int = 0,
    val patch: String? = null,
)

@Serializable
data class CommitStats(
    val total: Int = 0,
    val additions: Int = 0,
    val deletions: Int = 0,
)

@Serializable
data class CommitDetailResponse(
    val sha: String,
    val commit: CommitInner,
    @SerialName("html_url") val htmlUrl: String = "",
    val stats: CommitStats = CommitStats(),
    val files: List<CommitFileChange> = emptyList(),
)

@Serializable
data class CompareCommitsResponse(
    val status: String = "",
    @SerialName("ahead_by") val aheadBy: Int = 0,
    @SerialName("behind_by") val behindBy: Int = 0,
    @SerialName("total_commits") val totalCommits: Int = 0,
    @SerialName("html_url") val htmlUrl: String = "",
    val commits: List<CommitListItem> = emptyList(),
    val files: List<CommitFileChange> = emptyList(),
)

@Serializable
data class MergeBranchRequest(
    val base: String,
    val head: String,
    @SerialName("commit_message") val commitMessage: String? = null,
)

@Serializable
data class MergeBranchResponse(
    val sha: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
)

// --- Issues & Comments ---

@Serializable
data class GitHubLabel(
    val name: String,
    val color: String = "6e7781",
)

@Serializable
data class GitHubIssueItem(
    val id: Long = 0L,
    val number: Int,
    val title: String,
    val state: String = "open",
    val body: String? = null,
    val user: GitHubOwner? = null,
    val assignees: List<GitHubOwner> = emptyList(),
    val labels: List<GitHubLabel> = emptyList(),
    val comments: Int = 0,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("pull_request") val pullRequest: JsonElement? = null,
) {
    val isPullRequest: Boolean get() = pullRequest != null
}

@Serializable
data class CreateIssueRequest(
    val title: String,
    val body: String = "",
    val labels: List<String> = emptyList(),
)

@Serializable
data class UpdateIssueStateRequest(
    val state: String,
)

@Serializable
data class IssueCommentItem(
    val id: Long = 0L,
    val body: String = "",
    val user: GitHubOwner? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class CreateCommentRequest(
    val body: String,
)

// --- Pull Requests & Reviews ---

@Serializable
data class PullRequestBranchRef(
    val ref: String = "",
    val sha: String = "",
    val label: String = "",
)

@Serializable
data class GitHubPullRequestItem(
    val id: Long = 0L,
    val number: Int,
    val title: String,
    val state: String = "open",
    val body: String? = null,
    val draft: Boolean = false,
    val merged: Boolean = false,
    val mergeable: Boolean? = null,
    val user: GitHubOwner? = null,
    val head: PullRequestBranchRef = PullRequestBranchRef(),
    val base: PullRequestBranchRef = PullRequestBranchRef(),
    val labels: List<GitHubLabel> = emptyList(),
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class CreatePullRequestReviewRequest(
    val event: String, // APPROVE, REQUEST_CHANGES, COMMENT
    val body: String = "",
)

@Serializable
data class PullRequestReviewResponse(
    val id: Long = 0L,
    val state: String = "",
)

@Serializable
data class MergePullRequestRequest(
    @SerialName("commit_title") val commitTitle: String? = null,
    @SerialName("merge_method") val mergeMethod: String = "squash", // merge, squash, rebase
)

@Serializable
data class MergePullRequestResponse(
    val sha: String = "",
    val merged: Boolean = false,
    val message: String = "",
)

// --- GitHub Actions Workflows, Jobs & Artifacts ---

@Serializable
data class RepoWorkflowItem(
    val id: Long,
    val name: String,
    val path: String = "",
    val state: String = "active",
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class RepoWorkflowsResponse(
    val workflows: List<RepoWorkflowItem> = emptyList(),
)

@Serializable
data class WorkflowStepItem(
    val name: String,
    val status: String = "",
    val conclusion: String? = null,
    val number: Int = 0,
)

@Serializable
data class WorkflowJobItem(
    val id: Long,
    val name: String,
    val status: String = "",
    val conclusion: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    val steps: List<WorkflowStepItem> = emptyList(),
)

@Serializable
data class WorkflowJobsResponse(
    val jobs: List<WorkflowJobItem> = emptyList(),
)

@Serializable
data class WorkflowArtifactItem(
    val id: Long,
    val name: String,
    @SerialName("size_in_bytes") val sizeInBytes: Long = 0L,
    val expired: Boolean = false,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class WorkflowArtifactsResponse(
    val artifacts: List<WorkflowArtifactItem> = emptyList(),
)

// --- GitHub Discussions (GraphQL) ---

@Serializable
data class DiscussionItem(
    val number: Int,
    val title: String,
    val bodyText: String = "",
    val authorLogin: String = "",
    val categoryName: String = "",
    val commentCount: Int = 0,
    val createdAt: String = "",
    val url: String = "",
)

// --- GitHub Notifications ---

@Serializable
data class NotificationSubject(
    val title: String = "",
    val type: String = "",
    val url: String? = null,
)

@Serializable
data class NotificationRepo(
    @SerialName("full_name") val fullName: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class GitHubNotificationItem(
    val id: String,
    val unread: Boolean = false,
    val reason: String = "",
    @SerialName("updated_at") val updatedAt: String? = null,
    val subject: NotificationSubject = NotificationSubject(),
    val repository: NotificationRepo = NotificationRepo(),
)

// --- Repository Settings Update, Labels & Code Search (v2.1.0) ---

@Serializable
data class UpdateRepoRequest(
    val description: String? = null,
    val homepage: String? = null,
)

@Serializable
data class AddLabelsRequest(
    val labels: List<String>,
)

@Serializable
data class CodeSearchItem(
    val name: String,
    val path: String,
    val sha: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class CodeSearchResponse(
    @SerialName("total_count") val totalCount: Int = 0,
    @SerialName("incomplete_results") val incompleteResults: Boolean = false,
    val items: List<CodeSearchItem> = emptyList(),
)

// --- Releases, PR/Issue Editing, Assignees, Watch & Topics (v2.3.0) ---

@Serializable
data class UpdateReleaseRequest(
    val name: String,
    val body: String,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
)

@Serializable
data class EditPullRequestRequest(
    val title: String,
    val body: String,
)

@Serializable
data class UpdatePullRequestBranchRequest(
    @SerialName("expected_head_sha") val expectedHeadSha: String? = null,
)

@Serializable
data class UpdatePullRequestBranchResponse(
    val message: String = "",
    val url: String = "",
)

@Serializable
data class EditIssueRequest(
    val title: String,
    val body: String,
)

@Serializable
data class IssueAssigneesRequest(
    val assignees: List<String>,
)

@Serializable
data class RepoSubscriptionRequest(
    val subscribed: Boolean = true,
    val ignored: Boolean = false,
)

@Serializable
data class RepoSubscriptionResponse(
    val subscribed: Boolean = false,
    val ignored: Boolean = false,
)

@Serializable
data class RepoTopicsRequest(
    val names: List<String>,
)

@Serializable
data class RepoTopicsResponse(
    val names: List<String> = emptyList(),
)

// --- Browse GitHub: Explore Repositories, Users, Starred & README (v2.4.0) ---

@Serializable
data class RepoSearchItem(
    val id: Long,
    val name: String,
    @SerialName("full_name") val fullName: String,
    val owner: GitHubOwner,
    val private: Boolean = false,
    val description: String? = null,
    val language: String? = null,
    @SerialName("stargazers_count") val stargazersCount: Int = 0,
    @SerialName("forks_count") val forksCount: Int = 0,
    @SerialName("open_issues_count") val openIssuesCount: Int = 0,
    @SerialName("default_branch") val defaultBranch: String = "main",
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("pushed_at") val pushedAt: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    val topics: List<String> = emptyList(),
    val archived: Boolean = false,
    val fork: Boolean = false,
) {
    fun toGitHubRepo(): GitHubRepo = GitHubRepo(
        id = id,
        name = name,
        fullName = fullName,
        owner = owner,
        private = private,
        description = description,
        defaultBranch = defaultBranch,
        updatedAt = updatedAt,
        pushedAt = pushedAt,
        htmlUrl = htmlUrl,
    )
}

@Serializable
data class RepoSearchResponse(
    @SerialName("total_count") val totalCount: Int = 0,
    @SerialName("incomplete_results") val incompleteResults: Boolean = false,
    val items: List<RepoSearchItem> = emptyList(),
)

@Serializable
data class UserSearchItem(
    val id: Long = 0L,
    val login: String,
    val type: String = "User",
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class UserSearchResponse(
    @SerialName("total_count") val totalCount: Int = 0,
    val items: List<UserSearchItem> = emptyList(),
)

@Serializable
data class GitHubUserProfile(
    val id: Long = 0L,
    val login: String,
    val name: String? = null,
    val type: String = "User",
    val bio: String? = null,
    val company: String? = null,
    val location: String? = null,
    val blog: String? = null,
    @SerialName("public_repos") val publicRepos: Int = 0,
    val followers: Int = 0,
    val following: Int = 0,
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class RepoReadmeResponse(
    val name: String = "README.md",
    val path: String = "",
    val size: Long = 0L,
    val content: String = "",
    val encoding: String = "base64",
    @SerialName("html_url") val htmlUrl: String = "",
)
