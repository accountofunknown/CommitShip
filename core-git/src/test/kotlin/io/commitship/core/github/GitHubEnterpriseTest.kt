package io.commitship.core.github

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubEnterpriseTest {

    @Test
    fun normalizeApiBaseUrl_handlesGithubAndGhesAndBlocksInsecure() {
        assertEquals(GitHubApiClient.BASE_URL, GitHubApiClient.normalizeApiBaseUrl("github.com"))
        assertEquals(GitHubApiClient.BASE_URL, GitHubApiClient.normalizeApiBaseUrl("https://api.github.com"))
        assertEquals(
            "https://git.corp.dev/api/v3",
            GitHubApiClient.normalizeApiBaseUrl("git.corp.dev"),
        )
        assertEquals(
            "https://git.corp.dev/api/graphql",
            GitHubApiClient.toGraphqlUrl("https://git.corp.dev/api/v3"),
        )
        assertThrows(SecurityException::class.java) {
            GitHubApiClient.normalizeApiBaseUrl("http://git.corp.dev")
        }
        assertThrows(SecurityException::class.java) {
            GitHubApiClient.normalizeApiBaseUrl("localhost")
        }
    }

    @Test
    fun extractStepSummaryFromLog_extractsNoticesAndBuildMarkers() {
        val log = """
            2027-01-01T12:04:01Z > Task :core-git:testDebugUnitTest
            2027-01-01T12:04:04Z PASS 42 tests in 3.8s
            2027-01-01T12:04:05Z WARN Theme.kt:44 Unused import
            2027-01-01T12:04:06Z BUILD SUCCESSFUL in 14s
        """.trimIndent()
        val summary = extractStepSummaryFromLog(log)
        assertTrue(summary.contains("PASS 42 tests"))
        assertTrue(summary.contains("BUILD SUCCESSFUL"))
    }

    @Test
    fun applyDependencyVersionBump_updatesGradleAndNpmManifests() {
        val gradle = """implementation("com.squareup.okhttp3:okhttp:4.11.0")"""
        val bumpedGradle = applyDependencyVersionBump(gradle, "com.squareup.okhttp3:okhttp", "4.12.0")
        assertNotNull(bumpedGradle)
        assertTrue(bumpedGradle!!.contains("com.squareup.okhttp3:okhttp:4.12.0"))

        val toml = "okhttp = \"4.11.0\""
        val bumpedToml = applyDependencyVersionBump(toml, "com.squareup.okhttp3:okhttp", "4.12.0")
        assertNotNull(bumpedToml)
        assertTrue(bumpedToml!!.contains("okhttp = \"4.12.0\""))
    }
}
