package io.commitship.core.git

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentFormatParsersTest {

    @Test
    fun `MarkdownParser parses headings, code blocks, quotes, task lists, tables, and dividers`() {
        val md = """
            <!-- comment -->
            <div align="center"><h1>CommitShip</h1></div>
            [![CI](https://example.com/badge.svg)](https://example.com)

            ## Features
            - [x] Atomic commits
            - [ ] Offline sync
            1. First step
            2. Second step

            > Strict `api.github.com` host lock

            | Module | Role |
            | --- | --- |
            | core-git | Pure JVM engine |
            | app | Compose UI |

            ---

            ```kotlin
            val x = 42
            ```
        """.trimIndent()

        val blocks = MarkdownParser.parseBlocks(md)
        assertTrue(blocks.any { it is MarkdownBlock.Heading && it.level == 1 && it.text == "CommitShip" })
        assertTrue(blocks.any { it is MarkdownBlock.Heading && it.level == 2 && it.text == "Features" })
        assertTrue(blocks.any { it is MarkdownBlock.BulletItem && it.checked == true && it.text == "Atomic commits" })
        assertTrue(blocks.any { it is MarkdownBlock.BulletItem && it.checked == false && it.text == "Offline sync" })
        assertTrue(blocks.any { it is MarkdownBlock.OrderedItem && it.number == 1 && it.text == "First step" })
        assertTrue(blocks.any { it is MarkdownBlock.Quote && it.lines.first().contains("api.github.com") })
        val table = blocks.filterIsInstance<MarkdownBlock.Table>().single()
        assertEquals(listOf("Module", "Role"), table.headers)
        assertEquals(2, table.rows.size)
        assertEquals(listOf("core-git", "Pure JVM engine"), table.rows[0])
        assertTrue(blocks.any { it is MarkdownBlock.Divider })
        val code = blocks.filterIsInstance<MarkdownBlock.CodeBlock>().single()
        assertEquals("kotlin", code.language)
        assertEquals("val x = 42", code.code)
    }

    @Test
    fun `MarkdownParser parses inline bold, italic, strikethrough, code, and links`() {
        val spans = MarkdownParser.parseInline(
            "Use **CommitShip** for *atomic* ~~legacy~~ `git` pushes on [GitHub](https://github.com/accountofunknown/CommitShip)."
        )
        assertTrue(spans.any { it is MarkdownInlineSpan.Bold && it.text == "CommitShip" })
        assertTrue(spans.any { it is MarkdownInlineSpan.Italic && it.text == "atomic" })
        assertTrue(spans.any { it is MarkdownInlineSpan.Strikethrough && it.text == "legacy" })
        assertTrue(spans.any { it is MarkdownInlineSpan.InlineCode && it.code == "git" })
        assertTrue(
            spans.any {
                it is MarkdownInlineSpan.Link &&
                    it.label == "GitHub" &&
                    it.url == "https://github.com/accountofunknown/CommitShip"
            }
        )
    }

    @Test
    fun `DelimitedTableParser handles RFC-4180 quoted commas and escaped quotes`() {
        val csv = listOf(
            "Name,Notes,Count",
            "\"CommitShip, Android\",\"Says \"\"Hello\"\"\",42",
            "core-git,Pure JVM,81",
        ).joinToString("\n")
        val table = DelimitedTableParser.parse(csv, ',')
        assertEquals(listOf("Name", "Notes", "Count"), table.headers)
        assertEquals(2, table.totalRowCount)
        assertFalse(table.truncated)
        assertEquals(listOf("CommitShip, Android", "Says \"Hello\"", "42"), table.rows[0])
    }

    @Test
    fun `JsonPreviewFormatter validates and pretty-prints JSON and JSONL`() {
        val ok = JsonPreviewFormatter.format("""{"name":"CommitShip","stars":99}""")
        assertTrue(ok.valid)
        assertTrue(ok.summary.contains("2 key(s)"))
        assertTrue(ok.formattedText.contains("\"name\": \"CommitShip\""))

        val jsonl = JsonPreviewFormatter.format("{\"a\":1}\n{\"a\":2}", isJsonLines = true)
        assertTrue(jsonl.valid)
        assertTrue(jsonl.summary.contains("2 JSONL record(s)"))

        val bad = JsonPreviewFormatter.format("{broken")
        assertFalse(bad.valid)
    }

    @Test
    fun `MarkdownParser preserves heading immediately following stripped HTML tags`() {
        val md = listOf(
            "<p align=\"center\"><img src=\"logo.png\" width=\"120\"/></p>",
            "## Next Section",
            "Body paragraph stays intact.",
        ).joinToString("\n")

        val blocks = MarkdownParser.parseBlocks(md)
        assertTrue(blocks.any { it is MarkdownBlock.Heading && it.level == 2 && it.text == "Next Section" })
        assertTrue(blocks.any { it is MarkdownBlock.Paragraph && it.text == "Body paragraph stays intact." })
    }
}
