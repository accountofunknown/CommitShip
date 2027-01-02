package io.commitship.core.github

import kotlinx.serialization.Serializable

// --- Discussions Write, Projects v2, Git Blame, PR Inline Comment ---

@Serializable
data class DiscussionCategoryItem(
    val id: String = "",
    val name: String = "",
)

data class RepoDiscussionMeta(
    val repositoryId: String = "",
    val categories: List<DiscussionCategoryItem> = emptyList(),
)

@Serializable
data class ProjectV2Item(
    val id: String = "",
    val number: Int = 0,
    val title: String = "",
    val shortDescription: String = "",
    val closed: Boolean = false,
    val url: String = "",
    val totalItems: Int = 0,
)

@Serializable
data class BlameRangeItem(
    val startingLine: Int = 1,
    val endingLine: Int = 1,
    val commitOid: String = "",
    val shortOid: String = "",
    val authorName: String = "",
    val headline: String = "",
)
