package io.commitship.core.github

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubOperationsModelsTest {

    private val testJson = Json { ignoreUnknownKeys = true }

    @Test
    fun formatsActionsCacheSizesHumanReadably() {
        assertEquals("0 MB", formatCacheSizeMb(0L))
        assertEquals("<0.1 MB", formatCacheSizeMb(1024L))
        assertEquals("10.0 MB", formatCacheSizeMb(10L * 1024L * 1024L))
    }

    @Test
    fun parsesPrReviewThreadsGraphQlPayload() {
        val raw = """
            {
              "data": {
                "repository": {
                  "pullRequest": {
                    "reviewThreads": {
                      "nodes": [
                        {
                          "id": "PRRT_1",
                          "isResolved": false,
                          "path": "app/MainActivity.kt",
                          "line": 42,
                          "comments": {
                            "nodes": [
                              { "bodyText": "Check nullability here", "author": { "login": "octocat" } }
                            ]
                          }
                        },
                        {
                          "id": "PRRT_2",
                          "isResolved": true,
                          "path": "README.md",
                          "line": 5,
                          "comments": { "nodes": [] }
                        }
                      ]
                    }
                  }
                }
              }
            }
        """.trimIndent()
        val threads = parsePrReviewThreadsGraphQl(raw)
        assertEquals(2, threads.size)
        assertEquals("PRRT_1", threads[0].id)
        assertFalse(threads[0].isResolved)
        assertEquals("app/MainActivity.kt", threads[0].path)
        assertEquals(42, threads[0].line)
        assertEquals("octocat", threads[0].authorLogin)
        assertTrue(threads[1].isResolved)
    }

    @Test
    fun decodesCachesRunnersSecretScanningAndRulesets() {
        val caches = testJson.decodeFromString<ActionsCachesResponse>(
            """{"total_count":1,"actions_caches":[{"id":9,"ref":"refs/heads/main","key":"gradle-v1","size_in_bytes":5242880}]}"""
        )
        assertEquals(1, caches.actionsCaches.size)
        assertEquals("gradle-v1", caches.actionsCaches[0].key)

        val runners = testJson.decodeFromString<ActionsRunnersResponse>(
            """{"total_count":1,"runners":[{"id":3,"name":"pixel-arm64","os":"linux","status":"online","busy":false}]}"""
        )
        assertEquals("pixel-arm64", runners.runners[0].name)

        val secrets = testJson.decodeFromString<List<SecretScanningAlertItem>>(
            """[{"number":2,"state":"open","secret_type":"github_pat","secret_type_display_name":"GitHub PAT","html_url":"https://github.com/o/r/security/secret-scanning/2"}]"""
        )
        assertEquals("GitHub PAT", secrets[0].secretTypeDisplayName)

        val rulesets = testJson.decodeFromString<List<RepoRulesetItem>>(
            """[{"id":11,"name":"Protect main","target":"branch","enforcement":"active"}]"""
        )
        assertEquals("Protect main", rulesets[0].name)
    }
}
