package io.commitship.core.github

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubGovernanceModelsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `buildIssueBranchName produces sanitized git-safe branch names`() {
        assertEquals("issue-42-fix-login-crash-on-api-24", buildIssueBranchName(42, "Fix Login Crash! (on API 24)"))
        assertEquals("issue-7", buildIssueBranchName(7, "   !!!   "))
    }

    @Test
    fun `RepoSbomResponse SSH GPG keys and Codespaces deserialize cleanly`() {
        val sbom = json.decodeFromString(
            RepoSbomResponse.serializer(),
            """{"sbom":{"spdxVersion":"SPDX-2.3","name":"CommitShip","packages":[{"name":"okhttp","versionInfo":"4.12.0"}]}}""",
        )
        assertEquals("SPDX-2.3", sbom.sbom?.spdxVersion)
        assertEquals(1, sbom.sbom?.packages?.size)

        val ssh = json.decodeFromString(
            UserSshKeyItem.serializer(),
            """{"id":1,"title":"Pixel-Key","key":"ssh-ed25519 AAAAC3Nza"}""",
        )
        assertEquals("Pixel-Key", ssh.title)

        val gpg = json.decodeFromString(
            UserGpgKeyItem.serializer(),
            """{"id":2,"name":"Signing","key_id":"ABCDEF123456"}""",
        )
        assertEquals("ABCDEF123456", gpg.keyId)

        val cs = json.decodeFromString(
            CodespacesListResponse.serializer(),
            """{"total_count":1,"codespaces":[{"id":9,"name":"solid-space","display_name":"CommitShip Dev","state":"Shutdown","repository":{"full_name":"accountofunknown/CommitShip"},"machine":{"display_name":"2-core"}}]}""",
        )
        assertEquals(1, cs.totalCount)
        assertEquals("Shutdown", cs.codespaces.first().state)
        assertTrue(cs.codespaces.first().repository?.fullName == "accountofunknown/CommitShip")
    }
}
