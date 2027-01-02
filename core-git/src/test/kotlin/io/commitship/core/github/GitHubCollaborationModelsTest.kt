package io.commitship.core.github

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubCollaborationModelsTest {

    @Test
    fun `filterPatchHideWhitespace removes whitespace-only diff pairs while keeping real edits`() {
        val patch = """
            @@ -1,4 +1,4 @@
            -val x = 1
            +val   x   =   1
            -val y = 2
            +val y = 3
        """.trimIndent()
        val filtered = filterPatchHideWhitespace(patch)
        assertFalse(filtered.contains("val   x"))
        assertTrue(filtered.contains("+val y = 3"))
    }

    @Test
    fun `parseProjectsV2GraphQl decodes GitHub Projects v2 nodes`() {
        val raw = """
            {
              "data": {
                "repository": {
                  "projectsV2": {
                    "nodes": [
                      {
                        "id": "PVT_1",
                        "number": 2,
                        "title": "CommitShip Roadmap",
                        "shortDescription": "v3.2.0 milestones",
                        "closed": false,
                        "url": "https://github.com/users/a/projects/2",
                        "items": {"totalCount": 14}
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()
        val items = parseProjectsV2GraphQl(raw)
        assertEquals(1, items.size)
        assertEquals("CommitShip Roadmap", items.first().title)
        assertEquals(14, items.first().totalItems)
    }

    @Test
    fun `parseGitBlameGraphQl decodes blame ranges with commit metadata`() {
        val raw = """
            {
              "data": {
                "repository": {
                  "object": {
                    "blame": {
                      "ranges": [
                        {
                          "startingLine": 1,
                          "endingLine": 18,
                          "commit": {
                            "oid": "abcdef1234567890",
                            "abbreviatedOid": "abcdef1",
                            "messageHeadline": "feat: add Stitch theme",
                            "author": {"name": "Shashank"}
                          }
                        }
                      ]
                    }
                  }
                }
              }
            }
        """.trimIndent()
        val ranges = parseGitBlameGraphQl(raw)
        assertEquals(1, ranges.size)
        assertEquals(1, ranges.first().startingLine)
        assertEquals(18, ranges.first().endingLine)
        assertEquals("abcdef1", ranges.first().shortOid)
        assertEquals("Shashank", ranges.first().authorName)
    }
}
