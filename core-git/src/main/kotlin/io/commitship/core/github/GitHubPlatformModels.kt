package io.commitship.core.github

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ── Screen #7: PR Timeline, CODEOWNERS, Side-by-Side Diff, Pending Review ───

@Serializable
data class PrTimelineEventItem(
    val id: Long = 0L,
    val event: String = "",
    @SerialName("created_at") val createdAt: String = "",
    val actor: GitHubUser? = null,
    val label: GitHubLabel? = null,
    @SerialName("commit_id") val commitId: String? = null,
    val body: String? = null,
)

data class SideBySideDiffRow(
    val leftLineNum: Int?,
    val leftText: String,
    val leftType: Char, // ' ', '-', 'H' (hunk)
    val rightLineNum: Int?,
    val rightText: String,
    val rightType: Char, // ' ', '+', 'H'
)

data class CodeownersRule(
    val pattern: String,
    val owners: List<String>,
)

@Serializable
data class PendingReviewDraftComment(
    val path: String,
    val line: Int,
    val body: String,
    val side: String = "RIGHT",
)

// ── Screen #8: Issue Templates, Sub-Issues, Community Profile ───────────────

@Serializable
data class RepoContentEntry(
    val name: String = "",
    val path: String = "",
    val type: String = "file",
    val sha: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class SubIssueItem(
    val id: Long = 0L,
    val number: Int = 0,
    val title: String = "",
    val state: String = "open",
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class CommunityProfileFile(
    val name: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class CommunityProfileFiles(
    @SerialName("code_of_conduct") val codeOfConduct: CommunityProfileFile? = null,
    val contributing: CommunityProfileFile? = null,
    val license: CommunityProfileFile? = null,
    val readme: CommunityProfileFile? = null,
)

@Serializable
data class CommunityProfileResponse(
    @SerialName("health_percentage") val healthPercentage: Int = 0,
    val files: CommunityProfileFiles = CommunityProfileFiles(),
)

// ── Screen #9: Check-Run Annotations, GitHub Pages, GHCR Packages ───────────

@Serializable
data class CheckRunAnnotationItem(
    val path: String = "",
    @SerialName("start_line") val startLine: Int = 1,
    @SerialName("end_line") val endLine: Int = 1,
    @SerialName("annotation_level") val annotationLevel: String = "notice",
    val message: String = "",
    val title: String? = null,
)

@Serializable
data class GitHubPagesInfo(
    val status: String? = null,
    val cname: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("https_enforced") val httpsEnforced: Boolean = false,
)

@Serializable
data class GitHubPackageItem(
    val id: Long = 0L,
    val name: String = "",
    @SerialName("package_type") val packageType: String = "container",
    val visibility: String = "private",
    @SerialName("html_url") val htmlUrl: String = "",
)

// ── Screen #10: Security Advisories, Tag Protection, Autolinks, Traffic, Webhooks, Deploy Keys

@Serializable
data class SecurityAdvisoryItem(
    @SerialName("ghsa_id") val ghsaId: String = "",
    val summary: String = "",
    val severity: String = "medium",
    val state: String = "draft",
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class TagProtectionItem(
    val id: Long = 0L,
    val pattern: String = "",
)

@Serializable
data class RepoAutolinkItem(
    val id: Long = 0L,
    @SerialName("key_prefix") val keyPrefix: String = "",
    @SerialName("url_template") val urlTemplate: String = "",
    @SerialName("is_alphanumeric") val isAlphanumeric: Boolean = true,
)

@Serializable
data class TrafficReferrerItem(
    val referrer: String = "",
    val count: Int = 0,
    val uniques: Int = 0,
)

@Serializable
data class TrafficPathItem(
    val path: String = "",
    val title: String = "",
    val count: Int = 0,
    val uniques: Int = 0,
)

@Serializable
data class RepoWebhookConfig(
    val url: String = "",
    @SerialName("content_type") val contentType: String = "json",
)

@Serializable
data class RepoWebhookItem(
    val id: Long = 0L,
    val name: String = "web",
    val active: Boolean = true,
    val events: List<String> = emptyList(),
    val config: RepoWebhookConfig = RepoWebhookConfig(),
)

@Serializable
data class WebhookDeliveryItem(
    val id: Long = 0L,
    val event: String = "",
    val status: String = "",
    @SerialName("status_code") val statusCode: Int = 0,
    @SerialName("delivered_at") val deliveredAt: String = "",
)

@Serializable
data class RepoDeployKeyItem(
    val id: Long = 0L,
    val title: String = "",
    val key: String = "",
    @SerialName("read_only") val readOnly: Boolean = true,
    val verified: Boolean = true,
)

// ── Screen #11 & #12: Commit Comments, Submodules/LFS, Gist Revisions ───────

@Serializable
data class CommitLineCommentItem(
    val id: Long = 0L,
    val body: String = "",
    val path: String? = null,
    val line: Int? = null,
    @SerialName("commit_id") val commitId: String = "",
    val user: GitHubUser? = null,
    @SerialName("created_at") val createdAt: String = "",
)

data class GitSubmoduleItem(
    val name: String,
    val path: String,
    val url: String,
)

@Serializable
data class GistRevisionItem(
    val version: String = "",
    @SerialName("committed_at") val committedAt: String = "",
    val user: GitHubUser? = null,
)

// ── Screen #13 & #14: Emails, Custom Props, Orgs, Activity, Contributions ───

@Serializable
data class UserEmailItem(
    val email: String = "",
    val primary: Boolean = false,
    val verified: Boolean = false,
    val visibility: String? = null,
)

@Serializable
data class RepoCustomPropertyItem(
    @SerialName("property_name") val propertyName: String = "",
    val value: String? = null,
)

@Serializable
data class GitHubOrgItem(
    val id: Long = 0L,
    val login: String = "",
    val description: String? = null,
    @SerialName("avatar_url") val avatarUrl: String = "",
)

@Serializable
data class ActivityEventRepo(
    val name: String = "",
)

@Serializable
data class UserActivityEventItem(
    val id: String = "",
    val type: String = "",
    val repo: ActivityEventRepo = ActivityEventRepo(),
    @SerialName("created_at") val createdAt: String = "",
)

data class ContributionDayItem(
    val date: String,
    val count: Int,
)

data class ContributionCalendarSummary(
    val totalContributions: Int = 0,
    val recentDays: List<ContributionDayItem> = emptyList(),
)

@Serializable
data class CommitSearchResultItem(
    val sha: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val commit: CommitSearchMeta = CommitSearchMeta(),
    val repository: CommitSearchRepo = CommitSearchRepo(),
)

@Serializable
data class CommitSearchMeta(
    val message: String = "",
)

@Serializable
data class CommitSearchRepo(
    @SerialName("full_name") val fullName: String = "",
)

@Serializable
data class CommitSearchResponse(
    @SerialName("total_count") val totalCount: Int = 0,
    val items: List<CommitSearchResultItem> = emptyList(),
)

@Serializable
data class TopicSearchItem(
    val name: String = "",
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("short_description") val shortDescription: String? = null,
    val featured: Boolean = false,
)

@Serializable
data class TopicSearchResponse(
    @SerialName("total_count") val totalCount: Int = 0,
    val items: List<TopicSearchItem> = emptyList(),
)
