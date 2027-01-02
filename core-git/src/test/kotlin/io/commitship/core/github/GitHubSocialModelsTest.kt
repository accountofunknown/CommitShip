package io.commitship.core.github

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubSocialModelsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `normalizeCollaboratorPermission validates and defaults safely`() {
        assertEquals("admin", normalizeCollaboratorPermission(" ADMIN "))
        assertEquals("triage", normalizeCollaboratorPermission("triage"))
        assertEquals("push", normalizeCollaboratorPermission("unknown_role"))
    }

    @Test
    fun `BranchProtectionInfo deserializes GitHub protection rules`() {
        val payload = """
            {
              "enforce_admins": {"enabled": true},
              "allow_force_pushes": {"enabled": false},
              "allow_deletions": {"enabled": false},
              "required_status_checks": {"strict": true, "contexts": ["build", "lintDebug"]},
              "required_pull_request_reviews": {"required_approving_review_count": 2, "dismiss_stale_reviews": true, "require_code_owner_reviews": false}
            }
        """.trimIndent()
        val info = json.decodeFromString(BranchProtectionInfo.serializer(), payload)
        assertTrue(info.enforceAdmins?.enabled == true)
        assertFalse(info.allowForcePushes?.enabled == true)
        assertEquals(2, info.requiredPullRequestReviews?.requiredApprovingReviewCount)
        assertEquals(listOf("build", "lintDebug"), info.requiredStatusChecks?.contexts)
    }

    @Test
    fun `SocialUserItem and InviteCollaboratorRequest serialize and deserialize cleanly`() {
        val user = json.decodeFromString(
            SocialUserItem.serializer(),
            """{"id":42,"login":"octocat","type":"User","html_url":"https://github.com/octocat"}""",
        )
        assertEquals("octocat", user.login)
        assertEquals("https://github.com/octocat", user.htmlUrl)

        val invite = json.encodeToString(
            InviteCollaboratorRequest.serializer(),
            InviteCollaboratorRequest(permission = "maintain"),
        )
        assertTrue(invite.contains("maintain"))
    }
}
