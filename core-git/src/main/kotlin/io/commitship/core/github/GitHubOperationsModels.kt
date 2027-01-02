package io.commitship.core.github

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// --- Actions Caches/Runners/Deployment Approval, PR Review Threads, Secret Scanning & Rulesets ---

@Serializable
data class ActionsCacheItem(
    val id: Long = 0L,
    val ref: String = "",
    val key: String = "",
    @SerialName("size_in_bytes") val sizeInBytes: Long = 0L,
    @SerialName("last_accessed_at") val lastAccessedAt: String? = null,
)

@Serializable
data class ActionsCachesResponse(
    @SerialName("total_count") val totalCount: Int = 0,
    @SerialName("actions_caches") val actionsCaches: List<ActionsCacheItem> = emptyList(),
)

@Serializable
data class ActionsRunnerItem(
    val id: Long = 0L,
    val name: String = "",
    val os: String = "",
    val status: String = "",
    val busy: Boolean = false,
)

@Serializable
data class ActionsRunnersResponse(
    @SerialName("total_count") val totalCount: Int = 0,
    val runners: List<ActionsRunnerItem> = emptyList(),
)

@Serializable
data class PendingDeploymentEnvironment(
    val id: Long = 0L,
    val name: String = "",
)

@Serializable
data class PendingDeploymentItem(
    val environment: PendingDeploymentEnvironment = PendingDeploymentEnvironment(),
    @SerialName("wait_timer") val waitTimer: Int = 0,
    @SerialName("current_user_can_approve") val currentUserCanApprove: Boolean = false,
)

data class PrReviewThreadItem(
    val id: String,
    val isResolved: Boolean,
    val path: String = "",
    val line: Int? = null,
    val previewBody: String = "",
    val authorLogin: String = "",
)

@Serializable
data class SecretScanningAlertItem(
    val number: Int = 0,
    val state: String = "open",
    @SerialName("secret_type_display_name") val secretTypeDisplayName: String? = null,
    @SerialName("secret_type") val secretType: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class RepoRulesetItem(
    val id: Long = 0L,
    val name: String = "",
    val target: String = "branch",
    val enforcement: String = "active",
)
