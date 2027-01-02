package io.commitship.core.github

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// --- Social Follow Graph, Collaborator Invites & Branch Protection ---

@Serializable
data class SocialUserItem(
    val id: Long = 0L,
    val login: String = "",
    val type: String = "User",
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class InviteCollaboratorRequest(
    val permission: String = "push", // pull, triage, push, maintain, admin
)

@Serializable
data class BranchProtectionFlag(
    val enabled: Boolean = false,
)

@Serializable
data class RequiredStatusChecksInfo(
    val strict: Boolean = false,
    val contexts: List<String> = emptyList(),
)

@Serializable
data class RequiredPullRequestReviewsInfo(
    @SerialName("required_approving_review_count") val requiredApprovingReviewCount: Int = 0,
    @SerialName("dismiss_stale_reviews") val dismissStaleReviews: Boolean = false,
    @SerialName("require_code_owner_reviews") val requireCodeOwnerReviews: Boolean = false,
)

@Serializable
data class BranchProtectionInfo(
    @SerialName("enforce_admins") val enforceAdmins: BranchProtectionFlag? = null,
    @SerialName("allow_force_pushes") val allowForcePushes: BranchProtectionFlag? = null,
    @SerialName("allow_deletions") val allowDeletions: BranchProtectionFlag? = null,
    @SerialName("required_status_checks") val requiredStatusChecks: RequiredStatusChecksInfo? = null,
    @SerialName("required_pull_request_reviews") val requiredPullRequestReviews: RequiredPullRequestReviewsInfo? = null,
)
