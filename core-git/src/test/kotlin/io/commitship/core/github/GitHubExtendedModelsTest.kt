package io.commitship.core.github

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GitHubExtendedModelsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `filterPureIssues excludes pull requests returned by GitHub issues endpoint`() {
        val payload = """
            [
              {"id":1,"number":10,"title":"Real bug","state":"open"},
              {"id":2,"number":11,"title":"Feature PR","state":"open","pull_request":{"url":"https://api.github.com/repos/a/b/pulls/11"}}
            ]
        """.trimIndent()
        val parsed = json.decodeFromString<List<GitHubIssueItem>>(payload)
        val pure = GitHubExtendedApi.filterPureIssues(parsed)
        assertEquals(1, pure.size)
        assertEquals(10, pure.first().number)
    }

    @Test
    fun `validateBranchDeletionAllowed blocks default branch deletion`() {
        GitHubExtendedApi.validateBranchDeletionAllowed("feature/login", "main")
        try {
            GitHubExtendedApi.validateBranchDeletionAllowed("main", "main")
            fail("Expected IllegalArgumentException for default branch deletion")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("default branch"))
        }
    }

    @Test
    fun `parseDiscussionsGraphQl decodes GitHub GraphQL discussion nodes`() {
        val sample = """
            {
              "data": {
                "repository": {
                  "discussions": {
                    "nodes": [
                      {
                        "number": 4,
                        "title": "v2.0 Roadmap",
                        "bodyText": "Let's discuss full GitHub client support.",
                        "createdAt": "2026-12-30T00:00:00Z",
                        "url": "https://github.com/accountofunknown/CommitShip/discussions/4",
                        "author": { "login": "accountofunknown" },
                        "category": { "name": "Ideas" },
                        "comments": { "totalCount": 3 }
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()

        val discussions = GitHubExtendedApi.parseDiscussionsGraphQl(sample)
        assertEquals(1, discussions.size)
        assertEquals(4, discussions[0].number)
        assertEquals("v2.0 Roadmap", discussions[0].title)
        assertEquals("Ideas", discussions[0].categoryName)
        assertEquals(3, discussions[0].commentCount)
    }

    @Test
    fun `GraphQL endpoint passes strict api github com HTTPS host validation`() {
        GitHubApiClient.validateAllowedEndpoint("https", "api.github.com")
    }
}
