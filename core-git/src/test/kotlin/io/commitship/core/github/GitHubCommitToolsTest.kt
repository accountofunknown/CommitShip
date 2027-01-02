package io.commitship.core.github

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GitHubCommitToolsTest {

    @Test
    fun extractSuggestionBlock_andApplySuggestedLineChange_work() {
        val comment = "Please use explicit adaptiveInfo:\n```suggestion\nval info = currentWindowAdaptiveInfo()\n```\nThanks!"
        val rep = extractSuggestionBlock(comment)
        assertEquals("val info = currentWindowAdaptiveInfo()", rep)
        assertNull(extractSuggestionBlock("Looks good to me!"))

        val original = "line1\nval info = old()\nline3"
        val updated = applySuggestedLineChange(original, 2, 2, rep!!)
        assertEquals("line1\nval info = currentWindowAdaptiveInfo()\nline3", updated)
    }

    @Test
    fun applyUnifiedPatch_supportsForwardCherryPickAndReverseRevert() {
        val base = "fun greet() {\n    println(\"hi\")\n}"
        val patch = """
            @@ -1,3 +1,3 @@
             fun greet() {
            -    println("hi")
            +    println("hello world")
             }
        """.trimIndent()

        val cherryPicked = applyUnifiedPatch(base, patch, reverse = false)
        assertEquals("fun greet() {\n    println(\"hello world\")\n}", cherryPicked)

        val reverted = applyUnifiedPatch(cherryPicked, patch, reverse = true)
        assertEquals(base, reverted)
    }
}
