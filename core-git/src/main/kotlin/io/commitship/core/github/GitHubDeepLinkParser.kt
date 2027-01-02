package io.commitship.core.github

sealed class GitHubDeepLinkTarget {
    data class Repo(val owner: String, val repo: String) : GitHubDeepLinkTarget()
    data class PullRequest(val owner: String, val repo: String, val number: Int) : GitHubDeepLinkTarget()
    data class Issue(val owner: String, val repo: String, val number: Int) : GitHubDeepLinkTarget()
    data class Actions(val owner: String, val repo: String) : GitHubDeepLinkTarget()
    data class Releases(val owner: String, val repo: String) : GitHubDeepLinkTarget()
    data class Discussions(val owner: String, val repo: String) : GitHubDeepLinkTarget()
    data class FileBlob(val owner: String, val repo: String, val branch: String, val path: String) : GitHubDeepLinkTarget()
    data class UserProfile(val username: String) : GitHubDeepLinkTarget()
}

object GitHubDeepLinkParser {

    private val RESERVED_OWNERS = setOf(
        "settings", "notifications", "explore", "login", "signup", "join",
        "marketplace", "sponsors", "orgs", "topics", "search", "new",
        "pulls", "issues", "codespaces", "features", "pricing", "about",
    )

    fun parse(rawUrl: String?): GitHubDeepLinkTarget? {
        val url = rawUrl?.trim().orEmpty()
        if (url.isEmpty()) return null

        val withoutScheme = when {
            url.startsWith("https://github.com/", ignoreCase = true) -> url.substring("https://github.com/".length)
            url.startsWith("https://www.github.com/", ignoreCase = true) -> url.substring("https://www.github.com/".length)
            url.startsWith("http://github.com/", ignoreCase = true) -> url.substring("http://github.com/".length)
            url.startsWith("http://www.github.com/", ignoreCase = true) -> url.substring("http://www.github.com/".length)
            else -> return null
        }

        val cleanPath = withoutScheme.substringBefore('#').substringBefore('?').trim('/')
        if (cleanPath.isEmpty()) return null

        val segments = cleanPath.split('/').filter { it.isNotBlank() }
        if (segments.isEmpty()) return null

        val owner = segments[0]
        if (owner.lowercase() in RESERVED_OWNERS) return null

        if (segments.size == 1) {
            return GitHubDeepLinkTarget.UserProfile(owner)
        }

        val repo = segments[1].removeSuffix(".git")
        if (repo.isBlank()) return GitHubDeepLinkTarget.UserProfile(owner)

        if (segments.size == 2) {
            return GitHubDeepLinkTarget.Repo(owner, repo)
        }

        return when (segments[2].lowercase()) {
            "pull", "pulls" -> {
                val num = segments.getOrNull(3)?.toIntOrNull()
                if (num != null && num > 0) {
                    GitHubDeepLinkTarget.PullRequest(owner, repo, num)
                } else {
                    GitHubDeepLinkTarget.Repo(owner, repo)
                }
            }
            "issues", "issue" -> {
                val num = segments.getOrNull(3)?.toIntOrNull()
                if (num != null && num > 0) {
                    GitHubDeepLinkTarget.Issue(owner, repo, num)
                } else {
                    GitHubDeepLinkTarget.Repo(owner, repo)
                }
            }
            "actions" -> GitHubDeepLinkTarget.Actions(owner, repo)
            "releases" -> GitHubDeepLinkTarget.Releases(owner, repo)
            "discussions" -> GitHubDeepLinkTarget.Discussions(owner, repo)
            "blob" -> {
                val branch = segments.getOrNull(3).orEmpty()
                val filePath = if (segments.size > 4) segments.drop(4).joinToString("/") else ""
                if (branch.isNotBlank() && filePath.isNotBlank()) {
                    GitHubDeepLinkTarget.FileBlob(owner, repo, branch, filePath)
                } else {
                    GitHubDeepLinkTarget.Repo(owner, repo)
                }
            }
            else -> GitHubDeepLinkTarget.Repo(owner, repo)
        }
    }
}
