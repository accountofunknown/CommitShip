package io.commitship.core.github

import java.io.IOException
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

    @Test
    fun `decodeGitBlobContent decodes valid base64 with line breaks and allows empty 0-byte files`() {
        val decoded = decodeGitBlobContent(
            GitBlobResponse(sha = "abc", size = 5, content = "aGVs\nbG8=\n", encoding = "base64")
        )
        assertEquals("hello", decoded.decodeToString())

        val empty = decodeGitBlobContent(
            GitBlobResponse(sha = "empty", size = 0, content = "", encoding = "base64")
        )
        assertEquals(0, empty.size)
    }

    @Test(expected = IOException::class)
    fun `decodeGitBlobContent throws IOException on malformed base64`() {
        decodeGitBlobContent(
            GitBlobResponse(sha = "bad", size = 4, content = "!!!not-base64!!!", encoding = "base64")
        )
    }

    @Test(expected = IOException::class)
    fun `decodeGitBlobContent throws IOException on unsupported encoding`() {
        decodeGitBlobContent(
            GitBlobResponse(sha = "utf8", size = 5, content = "hello", encoding = "utf-8")
        )
    }

    @Test(expected = IOException::class)
    fun `decodeGitBlobContent throws IOException when non-zero blob returns empty content`() {
        decodeGitBlobContent(
            GitBlobResponse(sha = "trunc", size = 42, content = "", encoding = "base64")
        )
    }

    @Test
    fun `CodeSearchResponse deserializes GitHub code search payload`() {
        val payload = """
            {
              "total_count": 2,
              "incomplete_results": false,
              "items": [
                {"name": "EditorScreen.kt", "path": "app/src/main/java/EditorScreen.kt", "sha": "abc123", "html_url": "https://github.com/a/b/blob/main/EditorScreen.kt"}
              ]
            }
        """.trimIndent()
        val parsed = json.decodeFromString(CodeSearchResponse.serializer(), payload)
        assertEquals(2, parsed.totalCount)
        assertEquals(1, parsed.items.size)
        assertEquals("app/src/main/java/EditorScreen.kt", parsed.items[0].path)
    }

    @Test
    fun `UpdateRepoRequest and AddLabelsRequest serialize cleanly`() {
        val updateJson = json.encodeToString(UpdateRepoRequest.serializer(), UpdateRepoRequest(description = "Android Git client", homepage = "https://example.com"))
        assertTrue(updateJson.contains("Android Git client"))
        val labelsJson = json.encodeToString(AddLabelsRequest.serializer(), AddLabelsRequest(listOf("bug", "enhancement")))
        assertTrue(labelsJson.contains("enhancement"))
    }

    @Test(expected = SecurityException::class)
    fun `validateAllowedEndpoint rejects non-HTTPS scheme`() {
        GitHubApiClient.validateAllowedEndpoint("http", "api.github.com")
    }

    @Test(expected = SecurityException::class)
    fun `validateAllowedEndpoint rejects non-GitHub redirect host`() {
        GitHubApiClient.validateAllowedEndpoint("https", "evil.example.com")
    }

    @Test(expected = GitHubApiException::class)
    fun `parseDiscussionsGraphQl throws GitHubApiException when GraphQL returns errors`() {
        val errorPayload = """{"errors":[{"message":"Resource not accessible by personal access token"}]}"""
        GitHubExtendedApi.parseDiscussionsGraphQl(errorPayload)
    }
}
