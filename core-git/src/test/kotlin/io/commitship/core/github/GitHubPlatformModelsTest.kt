package io.commitship.core.github

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubPlatformModelsTest {

    @Test
    fun parseSideBySideDiff_pairsDeletionsAndAdditions() {
        val patch = """
            @@ -10,3 +10,3 @@ fun demo() {
             val a = 1
            -val b = 2
            +val b = 42
             return a + b
        """.trimIndent()
        val rows = parseSideBySideDiff(patch)
        assertEquals(4, rows.size)
        assertEquals('H', rows[0].leftType)
        assertEquals('-', rows[2].leftType)
        assertEquals("val b = 2", rows[2].leftText)
        assertEquals('+', rows[2].rightType)
        assertEquals("val b = 42", rows[2].rightText)
    }

    @Test
    fun parseCodeowners_parsesRulesIgnoringComments() {
        val content = """
            # Global owners
            * @core-team
            app/ui/* @ui-owners @design-lead
        """.trimIndent()
        val rules = parseCodeowners(content)
        assertEquals(2, rules.size)
        assertEquals("app/ui/*", rules[1].pattern)
        assertEquals(listOf("@ui-owners", "@design-lead"), rules[1].owners)
    }

    @Test
    fun toggleMarkdownTaskItem_andCountTasks_workDeterministically() {
        val body = """
            Checklist:
            - [x] Adaptive scaffold
            - [ ] Home widget
            - [ ] Keyboard hints
        """.trimIndent()
        assertEquals(1 to 3, countMarkdownTasks(body))
        val updated = toggleMarkdownTaskItem(body, 1)
        assertEquals(2 to 3, countMarkdownTasks(updated))
        assertTrue(updated.contains("- [x] Home widget"))
    }

    @Test
    fun parseGitmodules_andLfsPatterns_extractEntries() {
        val gitmodules = """
            [submodule "vendor/libgit2"]
                path = vendor/libgit2
                url = https://github.com/libgit2/libgit2.git
        """.trimIndent()
        val subs = parseGitmodules(gitmodules)
        assertEquals(1, subs.size)
        assertEquals("vendor/libgit2", subs[0].path)

        val lfs = parseGitLfsPatterns("*.mp4 filter=lfs diff=lfs merge=lfs -text\n# comment\n*.bin filter=lfs")
        assertEquals(listOf("*.mp4", "*.bin"), lfs)
    }

    @Test
    fun parseContributionCalendarGraphQl_parsesTotalsAndDays() {
        val json = """
            {
              "data": {
                "viewer": {
                  "contributionsCollection": {
                    "contributionCalendar": {
                      "totalContributions": 842,
                      "weeks": [
                        {
                          "contributionDays": [
                            {"date": "2026-12-30", "contributionCount": 4},
                            {"date": "2026-12-31", "contributionCount": 9}
                          ]
                        }
                      ]
                    }
                  }
                }
              }
            }
        """.trimIndent()
        val cal = parseContributionCalendarGraphQl(json)
        assertEquals(842, cal.totalContributions)
        assertEquals(2, cal.recentDays.size)
        assertEquals(9, cal.recentDays[1].count)
    }
}
