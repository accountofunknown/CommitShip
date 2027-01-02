package io.commitship.core.github

// --- (v3.0.0) REST API Extensions strictly on https://api.github.com ---

val COLLABORATOR_PERMISSIONS: Set<String> = setOf("pull", "triage", "push", "maintain", "admin")

/** Normalizes collaborator permission to a valid GitHub REST permission string (defaults to `push`). */
fun normalizeCollaboratorPermission(raw: String): String {
    val clean = raw.trim().lowercase()
    return if (clean in COLLABORATOR_PERMISSIONS) clean else "push"
}

// --- Social Follow Graph ---

suspend fun GitHubExtendedApi.isFollowingUser(username: String): Boolean {
    val clean = username.trim().removePrefix("@")
    require(clean.isNotEmpty()) { "Username cannot be empty" }
    return api.checkStatus("$baseUrl/user/following/${api.enc(clean)}") == 204
}

suspend fun GitHubExtendedApi.setFollowUser(username: String, follow: Boolean) {
    val clean = username.trim().removePrefix("@")
    require(clean.isNotEmpty()) { "Username cannot be empty" }
    api.sendNoContent(
        method = if (follow) "PUT" else "DELETE",
        url = "$baseUrl/user/following/${api.enc(clean)}",
    )
}

suspend fun GitHubExtendedApi.listUserFollowers(username: String): List<SocialUserItem> {
    val clean = username.trim().removePrefix("@")
    return api.getJson("$baseUrl/users/${api.enc(clean)}/followers?per_page=30")
}

suspend fun GitHubExtendedApi.listUserFollowing(username: String): List<SocialUserItem> {
    val clean = username.trim().removePrefix("@")
    return api.getJson("$baseUrl/users/${api.enc(clean)}/following?per_page=30")
}

// --- Collaborator Invites & Removal ---

suspend fun GitHubExtendedApi.inviteCollaborator(
    owner: String,
    repo: String,
    username: String,
    permission: String = "push",
) {
    val cleanUser = username.trim().removePrefix("@")
    require(cleanUser.isNotEmpty()) { "Collaborator username cannot be empty" }
    val perm = normalizeCollaboratorPermission(permission)
    api.sendNoContent(
        method = "PUT",
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/collaborators/${api.enc(cleanUser)}",
        jsonBody = """{"permission":"$perm"}""",
    )
}

suspend fun GitHubExtendedApi.removeCollaborator(
    owner: String,
    repo: String,
    username: String,
) {
    val cleanUser = username.trim().removePrefix("@")
    require(cleanUser.isNotEmpty()) { "Collaborator username cannot be empty" }
    api.sendNoContent(
        method = "DELETE",
        url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/collaborators/${api.enc(cleanUser)}",
    )
}

// --- Branch Protection Inspection ---

suspend fun GitHubExtendedApi.getBranchProtection(
    owner: String,
    repo: String,
    branch: String,
): BranchProtectionInfo = api.getJson(
    "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/branches/${api.encPath(branch)}/protection"
)
