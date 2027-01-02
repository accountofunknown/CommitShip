package io.commitship.core.github

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// --- SBOM, SSH/GPG Keys, Codespaces, Profile & Repo Admin ---

@Serializable
data class SbomPackageItem(
    val name: String = "",
    @SerialName("versionInfo") val versionInfo: String? = null,
    @SerialName("downloadLocation") val downloadLocation: String? = null,
)

@Serializable
data class SbomDocument(
    val spdxVersion: String = "",
    val name: String = "",
    val packages: List<SbomPackageItem> = emptyList(),
)

@Serializable
data class RepoSbomResponse(
    val sbom: SbomDocument? = null,
)

@Serializable
data class UserSshKeyItem(
    val id: Long = 0L,
    val title: String = "",
    val key: String = "",
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class UserGpgKeyItem(
    val id: Long = 0L,
    val name: String? = null,
    @SerialName("key_id") val keyId: String = "",
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class CodespaceRepoRef(
    @SerialName("full_name") val fullName: String = "",
)

@Serializable
data class CodespaceMachineRef(
    @SerialName("display_name") val displayName: String = "",
)

@Serializable
data class CodespaceItem(
    val id: Long = 0L,
    val name: String = "",
    @SerialName("display_name") val displayName: String? = null,
    val state: String = "",
    val repository: CodespaceRepoRef? = null,
    val machine: CodespaceMachineRef? = null,
    @SerialName("web_url") val webUrl: String = "",
)

@Serializable
data class CodespacesListResponse(
    @SerialName("total_count") val totalCount: Int = 0,
    val codespaces: List<CodespaceItem> = emptyList(),
)
