package io.commitship.app.ui

import io.commitship.core.github.CodeSearchItem
import io.commitship.core.github.CommitDetailResponse
import io.commitship.core.github.GitHubLabel
import io.commitship.core.github.GitHubMilestone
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
import io.commitship.core.github.ActionsVariableItem
import io.commitship.core.github.BranchProtectionInfo
import io.commitship.core.github.CodespaceItem
import io.commitship.core.github.SbomDocument
import io.commitship.core.github.SocialUserItem
import io.commitship.core.github.UserGpgKeyItem
import io.commitship.core.github.BlameRangeItem
import io.commitship.core.github.CommitListItem
import io.commitship.core.github.DiscussionCategoryItem
import io.commitship.core.github.ActionsCacheItem
import io.commitship.core.github.ActionsRunnerItem
import io.commitship.core.github.PendingDeploymentItem
import io.commitship.core.github.PrReviewThreadItem
import io.commitship.core.github.CheckRunAnnotationItem
import io.commitship.core.github.CodeownersRule
import io.commitship.core.github.CommitLineCommentItem
import io.commitship.core.github.CommitSearchResultItem
import io.commitship.core.github.CommunityProfileResponse
import io.commitship.core.github.ContributionCalendarSummary
import io.commitship.core.github.GistRevisionItem
import io.commitship.core.github.GitHubOrgItem
import io.commitship.core.github.GitHubPackageItem
import io.commitship.core.github.GitHubPagesInfo
import io.commitship.core.github.GitSubmoduleItem
import io.commitship.core.github.PendingReviewDraftComment
import io.commitship.core.github.PrTimelineEventItem
import io.commitship.core.github.RepoAutolinkItem
import io.commitship.core.github.RepoContentEntry
import io.commitship.core.github.RepoCustomPropertyItem
import io.commitship.core.github.RepoDeployKeyItem
import io.commitship.core.github.RepoWebhookItem
import io.commitship.core.github.SecurityAdvisoryItem
import io.commitship.core.github.SubIssueItem
import io.commitship.core.github.TagProtectionItem
import io.commitship.core.github.TopicSearchItem
import io.commitship.core.github.TrafficPathItem
import io.commitship.core.github.TrafficReferrerItem
import io.commitship.core.github.UserActivityEventItem
import io.commitship.core.github.ActionsSecretItem
import io.commitship.core.github.UserEmailItem
import io.commitship.core.github.PrMergeQueueInfo
import io.commitship.core.github.ReleaseAttestationItem
import io.commitship.core.github.StarListItem
import io.commitship.core.github.WikiSnapshot
import io.commitship.core.github.ProjectV2Item
import io.commitship.core.github.RepoRulesetItem
import io.commitship.core.github.SecretScanningAlertItem
import io.commitship.core.github.UserSshKeyItem
import io.commitship.core.github.CheckRunItem
import io.commitship.core.github.CodeScanningAlertItem
import io.commitship.core.github.DependabotAlertItem
import io.commitship.core.github.GitHubGistItem
import io.commitship.core.github.PullRequestReviewCommentItem
import io.commitship.core.github.RepoContributorItem
import io.commitship.core.github.RepoDeploymentItem
import io.commitship.core.github.RepoEnvironmentItem
import io.commitship.core.github.TrafficCountResponse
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
    val checkRuns: List<CheckRunItem> = emptyList(),
    val reviewComments: List<PullRequestReviewCommentItem> = emptyList(),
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
    // Repository Labels, Milestones & Release Notes (v2.1.0 + v2.8.0 )
    val repoLabels: List<GitHubLabel> = emptyList(),
    val milestones: List<GitHubMilestone> = emptyList(),
    val milestonesLoading: Boolean = false,
    val releaseNotesLoading: Boolean = false,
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
    // Actions Variables/Deployments, Repo Insights & Security, Gists
    val actionsVariables: List<ActionsVariableItem> = emptyList(),
    val environments: List<RepoEnvironmentItem> = emptyList(),
    val deployments: List<RepoDeploymentItem> = emptyList(),
    val deploymentsLoading: Boolean = false,
    val repoLanguages: Map<String, Long> = emptyMap(),
    val trafficViews: TrafficCountResponse? = null,
    val trafficClones: TrafficCountResponse? = null,
    val contributors: List<RepoContributorItem> = emptyList(),
    val dependabotAlerts: List<DependabotAlertItem> = emptyList(),
    val codeScanningAlerts: List<CodeScanningAlertItem> = emptyList(),
    val insightsLoading: Boolean = false,
    val insightsNote: String? = null,
    val gists: List<GitHubGistItem> = emptyList(),
    val gistsLoading: Boolean = false,
    val selectedGistDetail: GitHubGistItem? = null,
    // Social Follow Graph & Branch Protection
    val followers: List<SocialUserItem> = emptyList(),
    val following: List<SocialUserItem> = emptyList(),
    val socialLoading: Boolean = false,
    val checkedFollowTarget: String? = null,
    val checkedFollowState: Boolean? = null,
    val branchProtectionTarget: String? = null,
    val branchProtectionInfo: BranchProtectionInfo? = null,
    val branchProtectionMessage: String? = null,
    // SBOM, SSH/GPG Keys & Codespaces
    val sbomDocument: SbomDocument? = null,
    val sbomLoading: Boolean = false,
    val sshKeys: List<UserSshKeyItem> = emptyList(),
    val gpgKeys: List<UserGpgKeyItem> = emptyList(),
    val codespaces: List<CodespaceItem> = emptyList(),
    val accountExtrasLoading: Boolean = false,
    // Discussions Write, Projects v2, File History/Blame, Blocked Users
    val discussionRepoId: String = "",
    val discussionCategories: List<DiscussionCategoryItem> = emptyList(),
    val projectsV2: List<ProjectV2Item> = emptyList(),
    val projectsV2Loading: Boolean = false,
    val fileHistoryPath: String = "",
    val fileHistoryCommits: List<CommitListItem> = emptyList(),
    val fileBlameRanges: List<BlameRangeItem> = emptyList(),
    val fileHistoryLoading: Boolean = false,
    val blockedUsers: List<SocialUserItem> = emptyList(),
    // Actions Caches/Runners/Pending Deployments, PR Threads, Secret Scanning & Rulesets
    val actionsCaches: List<ActionsCacheItem> = emptyList(),
    val actionsRunners: List<ActionsRunnerItem> = emptyList(),
    val pendingDeploymentRunId: Long? = null,
    val pendingDeployments: List<PendingDeploymentItem> = emptyList(),
    val prReviewThreads: List<PrReviewThreadItem> = emptyList(),
    val secretScanningAlerts: List<SecretScanningAlertItem> = emptyList(),
    val repoRulesets: List<RepoRulesetItem> = emptyList(),
    // Full Stitch 15-Screen Completion
    val prTimelineEvents: List<PrTimelineEventItem> = emptyList(),
    val prCodeowners: List<CodeownersRule> = emptyList(),
    val pendingReviewDrafts: List<PendingReviewDraftComment> = emptyList(),
    val issueTemplates: List<RepoContentEntry> = emptyList(),
    val issueSubIssues: List<SubIssueItem> = emptyList(),
    val communityProfile: CommunityProfileResponse? = null,
    val checkRunAnnotations: List<CheckRunAnnotationItem> = emptyList(),
    val githubPagesInfo: GitHubPagesInfo? = null,
    val ghcrPackages: List<GitHubPackageItem> = emptyList(),
    val securityAdvisories: List<SecurityAdvisoryItem> = emptyList(),
    val tagProtections: List<TagProtectionItem> = emptyList(),
    val repoAutolinks: List<RepoAutolinkItem> = emptyList(),
    val topTrafficReferrers: List<TrafficReferrerItem> = emptyList(),
    val topTrafficPaths: List<TrafficPathItem> = emptyList(),
    val repoWebhooks: List<RepoWebhookItem> = emptyList(),
    val repoDeployKeys: List<RepoDeployKeyItem> = emptyList(),
    val repoCustomProperties: List<RepoCustomPropertyItem> = emptyList(),
    val commitComments: List<CommitLineCommentItem> = emptyList(),
    val repoSubmodules: List<GitSubmoduleItem> = emptyList(),
    val repoLfsPatterns: List<String> = emptyList(),
    val gistRevisions: List<GistRevisionItem> = emptyList(),
    val myEmails: List<UserEmailItem> = emptyList(),
    val myOrganizations: List<GitHubOrgItem> = emptyList(),
    val myActivityFeed: List<UserActivityEventItem> = emptyList(),
    val myContributions: ContributionCalendarSummary = ContributionCalendarSummary(),
    val commitSearchResults: List<CommitSearchResultItem> = emptyList(),
    val topicSearchResults: List<TopicSearchItem> = emptyList(),
    // Actions Secrets, Repo Wiki, Raw Job Logs & Artifact ZIP
    val actionsSecrets: List<ActionsSecretItem> = emptyList(),
    val wikiSnapshot: WikiSnapshot? = null,
    val wikiLoading: Boolean = false,
    val wikiError: String? = null,
    val rawJobLogLoading: Boolean = false,
    val rawJobLogText: String? = null,
    val lastArtifactSummary: String? = null,
    // Star Lists, PR Merge Queue, Attestations, Step Summary & Patch/Archive Exports
    val starLists: List<StarListItem> = emptyList(),
    val prMergeQueue: PrMergeQueueInfo? = null,
    val releaseAttestations: List<ReleaseAttestationItem> = emptyList(),
    val jobStepSummary: String? = null,
    val exportedPatchPreview: String? = null,
    val exportedArchiveNote: String? = null,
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
