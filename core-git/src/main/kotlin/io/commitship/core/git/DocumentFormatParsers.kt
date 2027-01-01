package io.commitship.core.git

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data class Quote(val lines: List<String>) : MarkdownBlock
    data class BulletItem(val text: String, val checked: Boolean? = null) : MarkdownBlock
    data class OrderedItem(val number: Int, val text: String) : MarkdownBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock
    data object Divider : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
}

sealed interface MarkdownInlineSpan {
    data class Plain(val text: String) : MarkdownInlineSpan
    data class Bold(val text: String) : MarkdownInlineSpan
    data class Italic(val text: String) : MarkdownInlineSpan
    data class Strikethrough(val text: String) : MarkdownInlineSpan
    data class InlineCode(val code: String) : MarkdownInlineSpan
    data class Link(val label: String, val url: String) : MarkdownInlineSpan
}

object MarkdownParser {

    private val HEADING_REGEX = Regex("^(#{1,6})\\s+(.+?)\\s*#*$")
    private val ORDERED_REGEX = Regex("^(\\d+)\\.\\s+(.+)$")
    private val HR_REGEX = Regex("^(\\*\\s*\\*\\s*\\*[\\s*]*|-\\s*-\\s*-[-\\s]*|_\\s*_\\s*_[\\s_]*)$")
    private val TABLE_SEP_REGEX = Regex("^\\|?\\s*:?-{3,}:?\\s*(\\|\\s*:?-{3,}:?\\s*)*\\|?$")
    private val HTML_HEADING_REGEX = Regex("<h([1-6])[^>]*>(.*?)</h\\1>", RegexOption.IGNORE_CASE)
    private val HTML_TAG_REGEX = Regex("</?(?:div|p|span|a|img|picture|source|details|summary|center|table|tr|td|th|thead|tbody|sup|sub|small|strong|em|b|i|code|pre|kbd|hr|br)[^>]*>", RegexOption.IGNORE_CASE)
    private val HTML_COMMENT_REGEX = Regex("<!--.*?-->", setOf(RegexOption.DOT_MATCHES_ALL))
    private val IMAGE_BADGE_LINE_REGEX = Regex("^\\s*(?:!\\[[^\\]]*]\\([^)]*\\)|\\[!\\[[^\\]]*]\\([^)]*\\)]\\([^)]*\\))\\s*$")
    private val INLINE_IMAGE_REGEX = Regex("!\\[([^\\]]*)]\\([^)]*\\)")
    private val MULTI_SPACE_REGEX = Regex("\\s{2,}")

    fun parseBlocks(markdown: String): List<MarkdownBlock> {
        if (markdown.isBlank()) return emptyList()
        val lines = markdown.replace("\r\n", "\n").replace('\r', '\n').lines()
        val blocks = mutableListOf<MarkdownBlock>()
        var i = 0
        var inHtmlComment = false

        while (i < lines.size) {
            val raw = lines[i]
            val trimmed = raw.trim()

            // Skip multi-line HTML comments outside code blocks
            if (inHtmlComment) {
                if (trimmed.contains("-->")) inHtmlComment = false
                i++
                continue
            }
            if (trimmed.startsWith("<!--")) {
                if (!trimmed.contains("-->")) inHtmlComment = true
                i++
                continue
            }

            // Fenced code block (``` or ~~~)
            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                val fence = if (trimmed.startsWith("```")) "```" else "~~~"
                val lang = trimmed.removePrefix(fence).trim().substringBefore(' ')
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith(fence)) {
                    codeLines.add(lines[i])
                    i++
                }
                blocks.add(MarkdownBlock.CodeBlock(language = lang, code = codeLines.joinToString("\n")))
                i++
                continue
            }

            if (trimmed.isEmpty()) {
                i++
                continue
            }

            // Skip standalone image / badge lines (remote images are blocked offline)
            if (IMAGE_BADGE_LINE_REGEX.matches(trimmed)) {
                i++
                continue
            }

            // HTML <hr> or Markdown horizontal rule
            if (trimmed.equals("<hr>", ignoreCase = true) ||
                trimmed.equals("<hr/>", ignoreCase = true) ||
                trimmed.equals("<hr />", ignoreCase = true) ||
                HR_REGEX.matches(trimmed)
            ) {
                blocks.add(MarkdownBlock.Divider)
                i++
                continue
            }

            // GFM Table: header row + separator row
            if (trimmed.contains('|') && i + 1 < lines.size && TABLE_SEP_REGEX.matches(lines[i + 1].trim())) {
                val headers = splitTableRow(trimmed)
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < lines.size) {
                    val rowLine = lines[i].trim()
                    if (rowLine.isEmpty() || !rowLine.contains('|')) break
                    val cells = splitTableRow(rowLine)
                    val normalized = List(headers.size) { idx -> cells.getOrElse(idx) { "" } }
                    rows.add(normalized)
                    i++
                }
                if (headers.isNotEmpty()) {
                    blocks.add(MarkdownBlock.Table(headers = headers, rows = rows))
                }
                continue
            }

            // Headings (#..######)
            val headingMatch = HEADING_REGEX.matchEntire(trimmed)
            if (headingMatch != null) {
                val level = headingMatch.groupValues[1].length
                val text = sanitizeHtmlLine(headingMatch.groupValues[2])
                if (text.isNotBlank()) {
                    blocks.add(MarkdownBlock.Heading(level = level, text = text))
                }
                i++
                continue
            }

            // HTML Heading (<h1>..<h6>)
            val htmlHeadingMatch = HTML_HEADING_REGEX.find(trimmed)
            if (htmlHeadingMatch != null) {
                val level = htmlHeadingMatch.groupValues[1].toIntOrNull()?.coerceIn(1, 6) ?: 2
                val text = sanitizeHtmlLine(htmlHeadingMatch.groupValues[2])
                if (text.isNotBlank()) {
                    blocks.add(MarkdownBlock.Heading(level = level, text = text))
                }
                i++
                continue
            }

            // Blockquote (> ...)
            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    val q = sanitizeHtmlLine(lines[i].trim().removePrefix(">").trim())
                    if (q.isNotBlank()) quoteLines.add(q)
                    i++
                }
                if (quoteLines.isNotEmpty()) {
                    blocks.add(MarkdownBlock.Quote(lines = quoteLines))
                }
                continue
            }

            // Task list or Unordered list (- [x], - [ ], -, *, +)
            if (trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("+ ")) {
                val rest = trimmed.drop(2).trim()
                val (checked, itemText) = when {
                    rest.startsWith("[x] ", ignoreCase = true) -> true to rest.drop(4).trim()
                    rest.startsWith("[ ] ") -> false to rest.drop(4).trim()
                    else -> null to rest
                }
                val cleanText = sanitizeHtmlLine(itemText)
                if (cleanText.isNotBlank()) {
                    blocks.add(MarkdownBlock.BulletItem(text = cleanText, checked = checked))
                }
                i++
                continue
            }

            // Ordered list (1. ...)
            val orderedMatch = ORDERED_REGEX.matchEntire(trimmed)
            if (orderedMatch != null) {
                val num = orderedMatch.groupValues[1].toIntOrNull() ?: 1
                val cleanText = sanitizeHtmlLine(orderedMatch.groupValues[2])
                if (cleanText.isNotBlank()) {
                    blocks.add(MarkdownBlock.OrderedItem(number = num, text = cleanText))
                }
                i++
                continue
            }

            // Paragraph (coalesce consecutive plain lines)
            val paraLines = mutableListOf<String>()
            val startI = i
            while (i < lines.size) {
                val cur = lines[i].trim()
                if (cur.isEmpty() ||
                    cur.startsWith("#") ||
                    cur.startsWith("```") ||
                    cur.startsWith("~~~") ||
                    cur.startsWith(">") ||
                    cur.startsWith("- ") ||
                    cur.startsWith("* ") ||
                    cur.startsWith("+ ") ||
                    ORDERED_REGEX.matches(cur) ||
                    HR_REGEX.matches(cur) ||
                    IMAGE_BADGE_LINE_REGEX.matches(cur) ||
                    (cur.contains('|') && i + 1 < lines.size && TABLE_SEP_REGEX.matches(lines[i + 1].trim()))
                ) {
                    break
                }
                val cleaned = sanitizeHtmlLine(cur)
                if (cleaned.isNotBlank()) paraLines.add(cleaned)
                i++
            }
            if (paraLines.isNotEmpty()) {
                blocks.add(MarkdownBlock.Paragraph(paraLines.joinToString(" ")))
            } else if (i == startI) {
                // Guard against zero-progress stalls without skipping the line after stripped HTML
                i++
            }
        }
        return blocks
    }

    private fun splitTableRow(row: String): List<String> {
        val inner = row.trim().removePrefix("|").removeSuffix("|")
        return inner.split('|').map { sanitizeHtmlLine(it.trim()) }
    }

    private fun sanitizeHtmlLine(line: String): String {
        val noComments = line.replace(HTML_COMMENT_REGEX, "")
        val noImages = noComments.replace(INLINE_IMAGE_REGEX, "")
        val noTags = noImages.replace(HTML_TAG_REGEX, " ")
        return noTags
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    /**
     * Parses inline Markdown spans (`**bold**`, `*italic*`, `~~strike~~`, `` `code` ``, `[label](url)`).
     */
    fun parseInline(text: String): List<MarkdownInlineSpan> {
        if (text.isEmpty()) return emptyList()
        val spans = mutableListOf<MarkdownInlineSpan>()
        val buf = StringBuilder()
        var i = 0
        val n = text.length

        fun flushPlain() {
            if (buf.isNotEmpty()) {
                spans.add(MarkdownInlineSpan.Plain(buf.toString()))
                buf.setLength(0)
            }
        }

        while (i < n) {
            // Inline code: `code`
            if (text[i] == '`') {
                val close = text.indexOf('`', i + 1)
                if (close > i + 1) {
                    flushPlain()
                    spans.add(MarkdownInlineSpan.InlineCode(text.substring(i + 1, close)))
                    i = close + 1
                    continue
                }
            }
            // Markdown link: [label](url)
            if (text[i] == '[') {
                val closeBracket = text.indexOf(']', i + 1)
                if (closeBracket > i + 1 && closeBracket + 1 < n && text[closeBracket + 1] == '(') {
                    val closeParen = text.indexOf(')', closeBracket + 2)
                    if (closeParen > closeBracket + 2) {
                        val label = text.substring(i + 1, closeBracket)
                        val url = text.substring(closeBracket + 2, closeParen).trim()
                        flushPlain()
                        spans.add(MarkdownInlineSpan.Link(label = label, url = url))
                        i = closeParen + 1
                        continue
                    }
                }
            }
            // Bold: **text** or __text__
            if (i + 1 < n && ((text[i] == '*' && text[i + 1] == '*') || (text[i] == '_' && text[i + 1] == '_'))) {
                val delim = text.substring(i, i + 2)
                val close = text.indexOf(delim, i + 2)
                if (close > i + 2) {
                    flushPlain()
                    spans.add(MarkdownInlineSpan.Bold(text.substring(i + 2, close)))
                    i = close + 2
                    continue
                }
            }
            // Strikethrough: ~~text~~
            if (i + 1 < n && text[i] == '~' && text[i + 1] == '~') {
                val close = text.indexOf("~~", i + 2)
                if (close > i + 2) {
                    flushPlain()
                    spans.add(MarkdownInlineSpan.Strikethrough(text.substring(i + 2, close)))
                    i = close + 2
                    continue
                }
            }
            // Italic: *text* (avoid matching standalone '* ' bullets)
            if (text[i] == '*' && i + 1 < n && text[i + 1] != ' ' && text[i + 1] != '*') {
                val close = text.indexOf('*', i + 1)
                if (close > i + 1 && text[close - 1] != ' ') {
                    flushPlain()
                    spans.add(MarkdownInlineSpan.Italic(text.substring(i + 1, close)))
                    i = close + 1
                    continue
                }
            }

            buf.append(text[i])
            i++
        }
        flushPlain()
        return spans
    }
}

data class DelimitedTable(
    val headers: List<String>,
    val rows: List<List<String>>,
    val totalRowCount: Int,
    val truncated: Boolean,
)

object DelimitedTableParser {

    fun parse(text: String, delimiter: Char, maxRows: Int = 250): DelimitedTable {
        val rawRows = parseRawRows(text, delimiter)
        if (rawRows.isEmpty()) {
            return DelimitedTable(emptyList(), emptyList(), 0, false)
        }
        val headers = rawRows.first()
        val colCount = headers.size.coerceAtLeast(1)
        val dataRows = rawRows.drop(1)
        val truncated = dataRows.size > maxRows
        val capped = dataRows.take(maxRows).map { row ->
            List(colCount) { idx -> row.getOrElse(idx) { "" } }
        }
        return DelimitedTable(
            headers = headers,
            rows = capped,
            totalRowCount = dataRows.size,
            truncated = truncated,
        )
    }

    private fun parseRawRows(text: String, delimiter: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        val n = text.length

        while (i < n) {
            val c = text[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < n && text[i + 1] == '"') {
                        field.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(c)
                }
            } else {
                when (c) {
                    '"' -> if (field.isEmpty()) inQuotes = true else field.append(c)
                    delimiter -> {
                        currentRow.add(field.toString().trim())
                        field.setLength(0)
                    }
                    '\r' -> {
                        if (i + 1 < n && text[i + 1] == '\n') i++
                        currentRow.add(field.toString().trim())
                        field.setLength(0)
                        if (currentRow.any { it.isNotEmpty() }) rows.add(currentRow.toList())
                        currentRow.clear()
                    }
                    '\n' -> {
                        currentRow.add(field.toString().trim())
                        field.setLength(0)
                        if (currentRow.any { it.isNotEmpty() }) rows.add(currentRow.toList())
                        currentRow.clear()
                    }
                    else -> field.append(c)
                }
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString().trim())
            if (currentRow.any { it.isNotEmpty() }) rows.add(currentRow.toList())
        }
        return rows
    }
}

data class JsonPreviewResult(
    val valid: Boolean,
    val summary: String,
    val formattedText: String,
    val error: String? = null,
)

object JsonPreviewFormatter {
    private val prettyJson = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    fun format(raw: String, isJsonLines: Boolean = false): JsonPreviewResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return JsonPreviewResult(valid = false, summary = "Empty document", formattedText = "", error = "No JSON content")
        }
        return try {
            if (isJsonLines) {
                val lines = trimmed.lines().filter { it.isNotBlank() }
                val parsed = lines.map { prettyJson.parseToJsonElement(it) }
                val formatted = parsed.joinToString("\n") {
                    prettyJson.encodeToString(JsonElement.serializer(), it)
                }
                JsonPreviewResult(
                    valid = true,
                    summary = "${parsed.size} JSONL record(s)",
                    formattedText = formatted,
                )
            } else {
                val elem = prettyJson.parseToJsonElement(trimmed)
                val summary = when (elem) {
                    is JsonObject -> "JSON Object · ${elem.size} key(s)"
                    is JsonArray -> "JSON Array · ${elem.size} item(s)"
                    is JsonPrimitive -> "JSON Primitive"
                }
                JsonPreviewResult(
                    valid = true,
                    summary = summary,
                    formattedText = prettyJson.encodeToString(JsonElement.serializer(), elem),
                )
            }
        } catch (e: Exception) {
            JsonPreviewResult(
                valid = false,
                summary = "Invalid JSON",
                formattedText = raw,
                error = e.message ?: "Parse error",
            )
        }
    }
}
