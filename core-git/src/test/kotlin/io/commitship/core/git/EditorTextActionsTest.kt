package io.commitship.core.git

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorTextActionsTest {

    @Test
    fun `surround selection wraps selected text with matching closing delimiter`() {
        val res = EditorTextActions.insertOrSurround("hello world", 6, 11, "(")
        assertEquals("hello (world)", res.text)
        assertEquals(7, res.selectionStart)
        assertEquals(12, res.selectionEnd)
    }

    @Test
    fun `toggle line comment adds and removes language-specific comment tokens`() {
        val ktCommented = EditorTextActions.toggleLineComment("    val x = 1", 8, "Main.kt")
        assertEquals("    // val x = 1", ktCommented.text)
        val ktUncommented = EditorTextActions.toggleLineComment(ktCommented.text, 8, "Main.kt")
        assertEquals("    val x = 1", ktUncommented.text)

        val ymlCommented = EditorTextActions.toggleLineComment("name: CI", 2, "ci.yml")
        assertEquals("# name: CI", ymlCommented.text)

        val htmlCommented = EditorTextActions.toggleLineComment("<p>Hi</p>", 3, "index.html")
        assertEquals("<!-- <p>Hi</p> -->", htmlCommented.text)
        val htmlUncommented = EditorTextActions.toggleLineComment(htmlCommented.text, 6, "index.html")
        assertEquals("<p>Hi</p>", htmlUncommented.text)
    }

    @Test
    fun `duplicate line clones current line directly underneath`() {
        val res = EditorTextActions.duplicateLine("line1\nline2\nline3", 8)
        assertEquals("line1\nline2\nline2\nline3", res.text)
    }

    @Test
    fun `offset for line jumps to exact line start`() {
        val text = "a\nbb\nccc"
        assertEquals(0, EditorTextActions.offsetForLine(text, 1))
        assertEquals(2, EditorTextActions.offsetForLine(text, 2))
        assertEquals(5, EditorTextActions.offsetForLine(text, 3))
    }

    @Test
    fun `format code pretty-prints json and indents kotlin braces`() {
        val formattedJson = EditorTextActions.formatCode("""{"b":1,"a":[2,3]}""", "data.json")
        assertTrue(formattedJson.contains("\n"))
        assertTrue(formattedJson.contains("    \"b\": 1"))

        val formattedKt = EditorTextActions.formatCode("fun a() {\nval x = 1\n}", "Main.kt")
        assertEquals("fun a() {\n    val x = 1\n}", formattedKt)
    }

    @Test
    fun `syntax validator catches invalid json and unbalanced braces`() {
        assertTrue(EditorTextActions.validateSyntax("""{"ok": true}""", "a.json").valid)
        assertFalse(EditorTextActions.validateSyntax("""{"ok": }""", "a.json").valid)

        assertTrue(EditorTextActions.validateSyntax("fun a() { val s = \"{\" }", "A.kt").valid)
        val bad = EditorTextActions.validateSyntax("fun a() {\n  val x = (1 + 2\n}", "A.kt")
        assertFalse(bad.valid)
        assertTrue(bad.message.contains("Unmatched") || bad.message.contains("Unclosed"))

        // Apostrophes and unmatched delimiters inside comments must not break validation
        val withComments = "fun ok() {\n  // don't trip on ( or ' here\n  /* block's [comment] */\n  val y = 1\n}"
        assertTrue(EditorTextActions.validateSyntax(withComments, "A.kt").valid)
        val pyComment = "def f():\n  # it's fine (\n  return (1 + 2)\n"
        assertTrue(EditorTextActions.validateSyntax(pyComment, "main.py").valid)
    }

    @Test
    fun `suggest completions returns language-aware snippets`() {
        val js = EditorTextActions.suggestCompletions("cons", 4, "app.js")
        assertTrue(js.any { it.trigger == "const" || it.trigger == "console" })

        val html = EditorTextActions.suggestCompletions("htm", 3, "index.html")
        assertTrue(html.any { it.trigger == "html" })
    }

    @Test
    fun `findMatchRanges and replaceAllMatches support case sensitivity and regex safely`() {
        val sample = "Foo foo FOO bar123 bar456"
        assertEquals(3, EditorTextActions.findMatchRanges(sample, "foo", ignoreCase = true).size)
        assertEquals(1, EditorTextActions.findMatchRanges(sample, "foo", ignoreCase = false).size)
        assertEquals(2, EditorTextActions.findMatchRanges(sample, "bar\\d+", useRegex = true).size)
        assertEquals(0, EditorTextActions.findMatchRanges(sample, "[unclosed", useRegex = true).size)
        assertFalse(EditorTextActions.isValidRegex("[unclosed"))
        assertTrue(EditorTextActions.isValidRegex("bar\\d+"))

        val replaced = EditorTextActions.replaceAllMatches(sample, "bar\\d+", "X", useRegex = true)
        assertEquals("Foo foo FOO X X", replaced)
    }

    @Test
    fun `moveLineUp and moveLineDown swap adjacent lines and keep cursor aligned`() {
        val text = "first\nsecond\nthird"
        val movedUp = EditorTextActions.moveLineUp(text, 8) // inside "second"
        assertEquals("second\nfirst\nthird", movedUp.text)

        val movedDown = EditorTextActions.moveLineDown(text, 8) // inside "second"
        assertEquals("first\nthird\nsecond", movedDown.text)
    }

    @Test
    fun `deleteLine removes current line cleanly`() {
        val text = "alpha\nbeta\ngamma"
        val result = EditorTextActions.deleteLine(text, 7) // inside "beta"
        assertEquals("alpha\ngamma", result.text)
    }

    @Test
    fun `sortLines sorts full file or selected range case-insensitively`() {
        val text = "zebra\nApple\nmango"
        assertEquals("Apple\nmango\nzebra", EditorTextActions.sortLines(text, 0, 0).text)

        val partial = "keep\nzebra\nApple\nend"
        val sortedPartial = EditorTextActions.sortLines(partial, 5, 16) // lines 2..3 (zebra, Apple)
        assertEquals("keep\nApple\nzebra\nend", sortedPartial.text)
    }
}
