package io.commitship.app.ui

import io.commitship.core.github.CodeSearchItem
import io.commitship.core.github.CommitDetailResponse
import io.commitship.core.github.GitHubLabel
import io.commitship.core.github.CommitFileChange
import io.commitship.core.github.CompareCommitsResponse
import io.commitship.core.github.DiscussionItem
import io.commitship.core.github.GitHubIssueItem
import io.commitship.core.github.GitHubNotificationItem
import io.commitship.core.github.GitHubPullRequestItem
import io.commitship.core.github.GitHubRepoDetail
import io.commitship.core.github.IssueCommentItem
import io.commitship.core.github.RepoCollaborator
import io.commitship.core.github.RepoWorkflowItem
import io.commitship.core.github.WorkflowArtifactItem
import io.commitship.core.github.WorkflowJobItem
import io.commitship.core.github.WorkflowRun

enum class HubSection(val label: String) {
    ACTIONS_CI("Actions & CI"),
    PULL_REQUESTS("PRs"),
    ISSUES("Issues"),
    BRANCHES_COMMITS("Branches"),
    RELEASES_TAGS("Releases"),
    DISCUSSIONS("Discussions"),
    CODE_SEARCH("Search"),
    REPO_TEAM("Repo"),
}

data class PullRequestDetailState(
    val pr: GitHubPullRequestItem,
    val loading: Boolean = false,
    val files: List<CommitFileChange> = emptyList(),
    val comments: List<IssueCommentItem> = emptyList(),
    val actionBusy: Boolean = false,
)

data class IssueDetailState(
    val issue: GitHubIssueItem,
    val loading: Boolean = false,
    val comments: List<IssueCommentItem> = emptyList(),
    val actionBusy: Boolean = false,
)

data class WorkflowRunInspectorState(
    val run: WorkflowRun,
    val loading: Boolean = false,
    val jobs: List<WorkflowJobItem> = emptyList(),
    val artifacts: List<WorkflowArtifactItem> = emptyList(),
    val actionBusy: Boolean = false,
)

data class GitHubHubState(
    val activeSection: HubSection = HubSection.ACTIONS_CI,
    val loading: Boolean = false,
    val actionBusy: Boolean = false,
    // Pull Requests
    val prFilterState: String = "open",
    val pullRequests: List<GitHubPullRequestItem> = emptyList(),
    val prPage: Int = 1,
    val hasMorePrs: Boolean = false,
    val selectedPrDetail: PullRequestDetailState? = null,
    // Issues
    val issueFilterState: String = "open",
    val issues: List<GitHubIssueItem> = emptyList(),
    val issuePage: Int = 1,
    val hasMoreIssues: Boolean = false,
    val selectedIssueDetail: IssueDetailState? = null,
    // Discussions
    val discussions: List<DiscussionItem> = emptyList(),
    val discussionsMessage: String? = null,
    // Repository Labels & Code Search (v2.1.0)
    val repoLabels: List<GitHubLabel> = emptyList(),
    val codeSearchQuery: String = "",
    val codeSearchResults: List<CodeSearchItem> = emptyList(),
    val codeSearchTotal: Int = 0,
    val codeSearchLoading: Boolean = false,
    val codeSearchError: String? = null,
    // Repo Details & Collaborators
    val repoDetail: GitHubRepoDetail? = null,
    val isStarred: Boolean = false,
    val isWatched: Boolean = false,
    val collaborators: List<RepoCollaborator> = emptyList(),
    val collaboratorsMessage: String? = null,
    // Git Compare & Commit Detail
    val compareResult: CompareCommitsResponse? = null,
    val compareBase: String? = null,
    val compareHead: String? = null,
    val commitDetail: CommitDetailResponse? = null,
    val commitDetailLoading: Boolean = false,
    // Workflows & Run Inspector (shared with Releases & CI tab)
    val workflows: List<RepoWorkflowItem> = emptyList(),
    val runInspector: WorkflowRunInspectorState? = null,
    // Notifications Inbox
    val showNotifications: Boolean = false,
    val notificationsLoading: Boolean = false,
    val showAllNotifications: Boolean = false,
    val notifications: List<GitHubNotificationItem> = emptyList(),
    val notificationsPage: Int = 1,
    val hasMoreNotifications: Boolean = false,
    val notificationsError: String? = null,
) {
    val unreadNotificationCount: Int get() = notifications.count { it.unread }
}
