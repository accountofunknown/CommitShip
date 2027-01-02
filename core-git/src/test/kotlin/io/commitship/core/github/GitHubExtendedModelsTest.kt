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


    @Test
    fun `normalizeRepoTopics lowercases trims deduplicates and filters invalid topics`() {
        val input = listOf(" Android ", "kotlin", "Kotlin", "jetpack compose", "bad_topic!", "-leading", "", "foss-app")
        val normalized = GitHubExtendedApi.normalizeRepoTopics(input)
        assertEquals(listOf("android", "kotlin", "jetpack-compose", "foss-app"), normalized)
    }

    @Test
    fun `validateTagDeletionAllowed rejects blank tags and accepts semver tags`() {
        GitHubExtendedApi.validateTagDeletionAllowed("v2.3.0")
        try {
            GitHubExtendedApi.validateTagDeletionAllowed("   ")
            fail("Expected IllegalArgumentException for blank tag")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("Tag name"))
        }
    }

    @Test
    fun `GitHubIssueItem decodes assignees list`() {
        val payload = """
            {"id":5,"number":42,"title":"Add watch toggle","state":"open","assignees":[{"login":"octocat"}]}
        """.trimIndent()
        val item = json.decodeFromString(GitHubIssueItem.serializer(), payload)
        assertEquals(1, item.assignees.size)
        assertEquals("octocat", item.assignees.first().login)
    }

    @Test
    fun `v230 request and response models serialize cleanly`() {
        val relJson = json.encodeToString(
            UpdateReleaseRequest.serializer(),
            UpdateReleaseRequest(name = "v2.3.0", body = "Release notes", draft = false, prerelease = true),
        )
        assertTrue(relJson.contains("v2.3.0"))
        assertTrue(relJson.contains("prerelease"))

        val prBranchJson = json.encodeToString(
            UpdatePullRequestBranchRequest.serializer(),
            UpdatePullRequestBranchRequest(expectedHeadSha = "abc1234"),
        )
        assertTrue(prBranchJson.contains("expected_head_sha"))

        val topicsJson = json.encodeToString(
            RepoTopicsRequest.serializer(),
            RepoTopicsRequest(names = listOf("android", "git")),
        )
        assertTrue(topicsJson.contains("android"))

        val subRes = json.decodeFromString(
            RepoSubscriptionResponse.serializer(),
            """{"subscribed":true,"ignored":false}""",
        )
        assertTrue(subRes.subscribed)
    }


    @Test
    fun `parseOwnerRepoQuery extracts owner and repo from shorthand and GitHub URLs`() {
        assertEquals("accountofunknown" to "CommitShip", GitHubExtendedApi.parseOwnerRepoQuery("accountofunknown/CommitShip"))
        assertEquals("JetBrains" to "kotlin", GitHubExtendedApi.parseOwnerRepoQuery("https://github.com/JetBrains/kotlin"))
        assertEquals("torvalds" to "linux", GitHubExtendedApi.parseOwnerRepoQuery("github.com/torvalds/linux.git/"))
        assertEquals(null, GitHubExtendedApi.parseOwnerRepoQuery("android jetpack compose"))
        assertEquals(null, GitHubExtendedApi.parseOwnerRepoQuery(""))
    }

    @Test
    fun `decodeReadmeContent decodes multiline base64 README cleanly`() {
        val decoded = GitHubExtendedApi.decodeReadmeContent(
            RepoReadmeResponse(name = "README.md", content = "IyBIZWxsb\nw==", encoding = "base64")
        )
        assertEquals("# Hello", decoded)
    }

    @Test
    fun `RepoSearchResponse and UserSearchResponse deserialize cleanly`() {
        val repoPayload = """
            {
              "total_count": 1,
              "items": [
                {
                  "id": 99,
                  "name": "CommitShip",
                  "full_name": "accountofunknown/CommitShip",
                  "owner": {"login": "accountofunknown"},
                  "description": "FOSS Android Git client",
                  "language": "Kotlin",
                  "stargazers_count": 42,
                  "forks_count": 5,
                  "default_branch": "main",
                  "topics": ["android", "kotlin"]
                }
              ]
            }
        """.trimIndent()
        val parsed = json.decodeFromString(RepoSearchResponse.serializer(), repoPayload)
        assertEquals(1, parsed.items.size)
        val item = parsed.items.first()
        assertEquals("Kotlin", item.language)
        assertEquals(42, item.stargazersCount)
        assertEquals("accountofunknown/CommitShip", item.toGitHubRepo().fullName)

        val userPayload = """
            {"total_count": 1, "items": [{"id": 7, "login": "octocat", "type": "User"}]}
        """.trimIndent()
        val users = json.decodeFromString(UserSearchResponse.serializer(), userPayload)
        assertEquals("octocat", users.items.first().login)
    }

    @Test
    fun `parseOwnerRepoQuery handles www prefix and query or fragment suffixes`() {
        assertEquals(
            "JetBrains" to "compose-multiplatform",
            GitHubExtendedApi.parseOwnerRepoQuery("https://www.github.com/JetBrains/compose-multiplatform?tab=readme-ov-file#install"),
        )
        assertEquals(
            "accountofunknown" to "CommitShip",
            GitHubExtendedApi.parseOwnerRepoQuery("www.github.com/accountofunknown/CommitShip.git/"),
        )
        assertEquals(
            "square" to "okhttp",
            GitHubExtendedApi.parseOwnerRepoQuery("https://github.com/square/okhttp#readme"),
        )
    }

    @Test
    fun `GitHubReactionsSummary deserializes and increments reaction counts`() {
        val payload = """
            {"total_count":4,"+1":2,"-1":0,"laugh":1,"hooray":0,"confused":0,"heart":1,"rocket":0,"eyes":0}
        """.trimIndent()
        val summary = json.decodeFromString(GitHubReactionsSummary.serializer(), payload)
        assertEquals(4, summary.totalCount)
        assertEquals(2, summary.countFor("+1"))
        assertEquals(1, summary.countFor("heart"))
        val updated = summary.incrementing("rocket")
        assertEquals(5, updated.totalCount)
        assertEquals(1, updated.countFor("rocket"))
    }

    @Test
    fun `GitHubMilestone computes progress and normalizes due dates`() {
        val payload = """
            {"id":7,"number":3,"title":"v2.8.0","description":"","state":"open","open_issues":2,"closed_issues":6,"due_on":"2027-02-01T23:59:59Z"}
        """.trimIndent()
        val ms = json.decodeFromString(GitHubMilestone.serializer(), payload)
        assertEquals(8, ms.totalIssues)
        assertEquals(0.75f, ms.completionProgress, 0.001f)
        assertEquals("2027-02-01T23:59:59Z", GitHubExtendedApi.normalizeMilestoneDueOn("2027-02-01"))
        assertEquals(null, GitHubExtendedApi.normalizeMilestoneDueOn("   "))
    }

    @Test
    fun `normalizeLabelColorHex strips hash lowercases and falls back safely`() {
        assertEquals("b2c5ff", GitHubExtendedApi.normalizeLabelColorHex("#B2C5FF"))
        assertEquals("0e8a16", GitHubExtendedApi.normalizeLabelColorHex(" 0e8a16 "))
        assertEquals("6e7781", GitHubExtendedApi.normalizeLabelColorHex("not-hex"))
    }

    @Test
    fun `SyncForkResponse GeneratedReleaseNotes and parent repo deserialize cleanly`() {
        val sync = json.decodeFromString(
            SyncForkResponse.serializer(),
            """{"message":"Successfully fetched and fast-forwarded from upstream.","merge_type":"fast-forward","base_branch":"upstream:main"}""",
        )
        assertEquals("fast-forward", sync.mergeType)
        assertEquals("upstream:main", sync.baseBranch)

        val notes = json.decodeFromString(
            GeneratedReleaseNotes.serializer(),
            """{"name":"v2.8.0","body":"## What's Changed\n* Added reactions"}""",
        )
        assertEquals("v2.8.0", notes.name)
        assertTrue(notes.body.contains("What's Changed"))

        val detail = json.decodeFromString(
            GitHubRepoDetail.serializer(),
            """{"id":1,"name":"CommitShip","full_name":"user/CommitShip","owner":{"login":"user"},"fork":true,"parent":{"full_name":"accountofunknown/CommitShip","default_branch":"main"}}""",
        )
        assertTrue(detail.fork)
        assertEquals("accountofunknown/CommitShip", detail.parent?.fullName)
    }
}
