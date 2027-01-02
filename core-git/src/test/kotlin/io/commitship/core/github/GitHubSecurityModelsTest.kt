package io.commitship.core.github

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GitHubSecurityModelsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `normalizeActionsVariableName uppercases and validates identifier rules`() {
        assertEquals("BUILD_FLAVOR", normalizeActionsVariableName(" build-flavor "))
        assertEquals("_API_LEVEL_36", normalizeActionsVariableName("_api level 36"))
        try {
            normalizeActionsVariableName("123BAD")
            fail("Expected IllegalArgumentException for digit-leading variable name")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("Variable name"))
        }
    }

    @Test
    fun `computeLanguagePercentages sorts descending and sums to one`() {
        val result = computeLanguagePercentages(mapOf("XML" to 250L, "Kotlin" to 750L, "Empty" to 0L))
        assertEquals(2, result.size)
        assertEquals("Kotlin", result[0].first)
        assertEquals(0.75f, result[0].second, 0.001f)
        assertEquals("XML", result[1].first)
        assertEquals(0.25f, result[1].second, 0.001f)
    }

    @Test
    fun `CheckRunsResponse and PullRequestReviewCommentItem deserialize cleanly`() {
        val checks = json.decodeFromString(
            CheckRunsResponse.serializer(),
            """{"total_count":1,"check_runs":[{"id":10,"name":"build-apk","status":"completed","conclusion":"success","html_url":"https://github.com/a/b/runs/10"}]}""",
        )
        assertEquals(1, checks.totalCount)
        assertEquals("success", checks.checkRuns.first().conclusion)

        val comment = json.decodeFromString(
            PullRequestReviewCommentItem.serializer(),
            """{"id":22,"path":"app/build.gradle.kts","line":42,"body":"Pin AGP version","user":{"login":"reviewer"}}""",
        )
        assertEquals("app/build.gradle.kts", comment.path)
        assertEquals(42, comment.line)
        assertEquals("reviewer", comment.user?.login)
    }

    @Test
    fun `ActionsVariablesResponse Deployments Security Alerts and Gists deserialize cleanly`() {
        val vars = json.decodeFromString(
            ActionsVariablesResponse.serializer(),
            """{"total_count":1,"variables":[{"name":"RELEASE_CHANNEL","value":"stable"}]}""",
        )
        assertEquals("RELEASE_CHANNEL", vars.variables.first().name)

        val dep = json.decodeFromString(
            RepoDeploymentItem.serializer(),
            """{"id":5,"environment":"production","ref":"main","sha":"abc1234567"}""",
        )
        assertEquals("production", dep.environment)

        val alert = json.decodeFromString(
            DependabotAlertItem.serializer(),
            """{"number":3,"state":"open","security_advisory":{"summary":"Prototype pollution","severity":"high","cve_id":"CVE-2026-0001"}}""",
        )
        assertEquals("high", alert.securityAdvisory?.severity)

        val gist = json.decodeFromString(
            GitHubGistItem.serializer(),
            """{"id":"g1","description":"Kotlin snippet","public":true,"files":{"Main.kt":{"filename":"Main.kt","language":"Kotlin","size":42,"content":"fun main() {}"}}}""",
        )
        assertTrue(gist.isPublic)
        assertEquals("fun main() {}", gist.files["Main.kt"]?.content)
    }
}
