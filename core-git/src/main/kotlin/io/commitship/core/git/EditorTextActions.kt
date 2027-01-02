package io.commitship.core.git

import kotlinx.coroutines.CancellationException

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

data class TextEditResult(
    val text: String,
    val selectionStart: Int,
    val selectionEnd: Int,
)

data class SyntaxValidationResult(
    val valid: Boolean,
    val message: String,
)

data class CodeSnippet(
    val trigger: String,
    val label: String,
    val body: String,
)

/**
 * Pure-Kotlin, unit-tested code editor operations (comment/uncomment, duplicate line,
 * jump to line, surround selection, code formatting, syntax validation, and keyword/snippet suggestions).
 */
object EditorTextActions {

    private val prettyJson = Json { prettyPrint = true }

    private val SURROUND_PAIRS = mapOf(
        "(" to ")",
        "{" to "}",
        "[" to "]",
        "<" to ">",
        "\"" to "\"",
        "'" to "'",
        "`" to "`",
    )

    fun insertOrSurround(
        text: String,
        selectionStart: Int,
        selectionEnd: Int,
        symbol: String,
    ): TextEditResult {
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, text.length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(start, text.length)
        val closing = SURROUND_PAIRS[symbol]

        if (end > start && closing != null) {
            val selected = text.substring(start, end)
            val updated = text.substring(0, start) + symbol + selected + closing + text.substring(end)
            return TextEditResult(
                text = updated,
                selectionStart = start + symbol.length,
                selectionEnd = end + symbol.length,
            )
        }

        val updated = text.substring(0, start) + symbol + text.substring(end)
        val cursor = start + symbol.length
        return TextEditResult(updated, cursor, cursor)
    }

    fun toggleLineComment(
        text: String,
        cursorOffset: Int,
        fileName: String,
    ): TextEditResult {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val (prefix, suffix) = when (ext) {
            "html", "htm", "xml", "svg", "md" -> "<!-- " to " -->"
            "py", "sh", "yml", "yaml", "toml", "properties" -> "# " to ""
            else -> "// " to ""
        }

        val safeCursor = cursorOffset.coerceIn(0, text.length)
        val lineStart = text.lastIndexOf('\n', (safeCursor - 1).coerceAtLeast(0))
            .let { if (it == -1 || safeCursor == 0) 0 else it + 1 }
        val lineEnd = text.indexOf('\n', safeCursor).let { if (it == -1) text.length else it }
        val line = text.substring(lineStart, lineEnd)
        val leadingSpaces = line.takeWhile { it == ' ' || it == '\t' }
        val content = line.substring(leadingSpaces.length)

        val newLine = if (content.startsWith(prefix.trim()) && (suffix.isEmpty() || content.endsWith(suffix.trim()))) {
            var stripped = if (content.startsWith(prefix)) {
                content.removePrefix(prefix)
            } else {
                content.removePrefix(prefix.trim())
            }
            if (suffix.isNotEmpty()) {
                stripped = if (stripped.endsWith(suffix)) {
                    stripped.removeSuffix(suffix)
                } else {
                    stripped.removeSuffix(suffix.trim())
                }
            }
            leadingSpaces + stripped
        } else {
            leadingSpaces + prefix + content + suffix
        }

        val updated = text.substring(0, lineStart) + newLine + text.substring(lineEnd)
        val newCursor = (lineStart + newLine.length).coerceAtMost(updated.length)
        return TextEditResult(updated, newCursor, newCursor)
    }

    fun duplicateLine(text: String, cursorOffset: Int): TextEditResult {
        val safeCursor = cursorOffset.coerceIn(0, text.length)
        val lineStart = text.lastIndexOf('\n', (safeCursor - 1).coerceAtLeast(0))
            .let { if (it == -1 || safeCursor == 0) 0 else it + 1 }
        val lineEnd = text.indexOf('\n', safeCursor).let { if (it == -1) text.length else it }
        val line = text.substring(lineStart, lineEnd)
        val updated = text.substring(0, lineEnd) + "\n" + line + text.substring(lineEnd)
        val newCursor = lineEnd + 1 + line.length
        return TextEditResult(updated, newCursor, newCursor)
    }

    fun offsetForLine(text: String, targetLineOneBased: Int): Int {
        if (targetLineOneBased <= 1 || text.isEmpty()) return 0
        var currentLine = 1
        for (i in text.indices) {
            if (text[i] == '\n') {
                currentLine++
                if (currentLine == targetLineOneBased) {
                    return (i + 1).coerceAtMost(text.length)
                }
            }
        }
        return text.length
    }

    fun isValidRegex(pattern: String): Boolean {
        if (pattern.isEmpty()) return true
        return try {
            Regex(pattern)
            true
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            false
        }
    }

    fun findMatchRanges(
        text: String,
        query: String,
        ignoreCase: Boolean = true,
        useRegex: Boolean = false,
    ): List<IntRange> {
        if (query.isEmpty()) return emptyList()
        if (useRegex) {
            val regex = try {
                if (ignoreCase) Regex(query, setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
                else Regex(query, setOf(RegexOption.MULTILINE))
            } catch (e: Exception) {
            if (e is CancellationException) throw e
                return emptyList()
            }
            return regex.findAll(text)
                .map { it.range }
                .filter { !it.isEmpty() }
                .take(2_000)
                .toList()
        }
        val matches = mutableListOf<IntRange>()
        var index = text.indexOf(query, startIndex = 0, ignoreCase = ignoreCase)
        while (index >= 0) {
            matches.add(index until (index + query.length))
            index = text.indexOf(query, startIndex = index + query.length, ignoreCase = ignoreCase)
        }
        return matches
    }

    fun replaceAllMatches(
        text: String,
        query: String,
        replacement: String,
        ignoreCase: Boolean = true,
        useRegex: Boolean = false,
    ): String {
        if (query.isEmpty()) return text
        if (useRegex) {
            val regex = try {
                if (ignoreCase) Regex(query, setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
                else Regex(query, setOf(RegexOption.MULTILINE))
            } catch (e: Exception) {
            if (e is CancellationException) throw e
                return text
            }
            return try {
                regex.replace(text, replacement)
            } catch (e: Exception) {
            if (e is CancellationException) throw e
                regex.replace(text) { replacement }
            }
        }
        return text.replace(query, replacement, ignoreCase = ignoreCase)
    }

    fun moveLineUp(text: String, cursorOffset: Int): TextEditResult {
        val pos = cursorOffset.coerceIn(0, text.length)
        val lines = text.split("\n").toMutableList()
        val lineIdx = text.substring(0, pos).count { it == '\n' }
        if (lineIdx <= 0 || lineIdx >= lines.size) return TextEditResult(text, pos, pos)
        val lineStart = if (lineIdx == 0) 0 else text.lastIndexOf('\n', pos - 1) + 1
        val col = (pos - lineStart).coerceAtLeast(0)
        val tmp = lines[lineIdx - 1]
        lines[lineIdx - 1] = lines[lineIdx]
        lines[lineIdx] = tmp
        val updated = lines.joinToString("\n")
        val newLineStart = offsetForLine(updated, lineIdx)
        val newCursor = (newLineStart + col).coerceAtMost(newLineStart + lines[lineIdx - 1].length)
        return TextEditResult(updated, newCursor, newCursor)
    }

    fun moveLineDown(text: String, cursorOffset: Int): TextEditResult {
        val pos = cursorOffset.coerceIn(0, text.length)
        val lines = text.split("\n").toMutableList()
        val lineIdx = text.substring(0, pos).count { it == '\n' }
        if (lineIdx < 0 || lineIdx >= lines.lastIndex) return TextEditResult(text, pos, pos)
        val lineStart = if (lineIdx == 0) 0 else text.lastIndexOf('\n', pos - 1) + 1
        val col = (pos - lineStart).coerceAtLeast(0)
        val tmp = lines[lineIdx + 1]
        lines[lineIdx + 1] = lines[lineIdx]
        lines[lineIdx] = tmp
        val updated = lines.joinToString("\n")
        val newLineStart = offsetForLine(updated, lineIdx + 2)
        val newCursor = (newLineStart + col).coerceAtMost(newLineStart + lines[lineIdx + 1].length)
        return TextEditResult(updated, newCursor, newCursor)
    }

    fun deleteLine(text: String, cursorOffset: Int): TextEditResult {
        if (text.isEmpty()) return TextEditResult("", 0, 0)
        val pos = cursorOffset.coerceIn(0, text.length)
        val lines = text.split("\n").toMutableList()
        val lineIdx = text.substring(0, pos).count { it == '\n' }.coerceIn(0, lines.lastIndex)
        lines.removeAt(lineIdx)
        val updated = lines.joinToString("\n")
        val targetLine = (lineIdx + 1).coerceAtMost(lines.size.coerceAtLeast(1))
        val newCursor = if (updated.isEmpty()) 0 else offsetForLine(updated, targetLine)
        return TextEditResult(updated, newCursor, newCursor)
    }

    fun sortLines(text: String, selectionStart: Int, selectionEnd: Int): TextEditResult {
        if (text.isEmpty()) return TextEditResult("", 0, 0)
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, text.length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(0, text.length)
        val lines = text.split("\n").toMutableList()
        if (start == end) {
            val sorted = lines.sortedWith(String.CASE_INSENSITIVE_ORDER).joinToString("\n")
            val pos = start.coerceAtMost(sorted.length)
            return TextEditResult(sorted, pos, pos)
        }
        val firstLine = text.substring(0, start).count { it == '\n' }
        val lastLine = text.substring(0, end).count { it == '\n' }.coerceIn(firstLine, lines.lastIndex)
        val sub = lines.subList(firstLine, lastLine + 1).sortedWith(String.CASE_INSENSITIVE_ORDER)
        for (i in sub.indices) {
            lines[firstLine + i] = sub[i]
        }
        val updated = lines.joinToString("\n")
        val pos = offsetForLine(updated, firstLine + 1)
        return TextEditResult(updated, pos, pos)
    }

    fun formatCode(text: String, fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext == "json") {
            return runCatching {
                val parsed = Json.parseToJsonElement(text)
                prettyJson.encodeToString(JsonElement.serializer(), parsed) + "\n"
            }.getOrElse { text }
        }
        // Clean trailing whitespace and normalize brace-based indentation for C/Kotlin/JS/CSS files
        val braceFormatted = ext in setOf("kt", "kts", "java", "js", "ts", "css", "gradle")
        if (!braceFormatted) {
            return text.lines().joinToString("\n") { it.trimEnd() }
        }
        var indent = 0
        return text.lines().joinToString("\n") { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) return@joinToString ""
            val startsWithClose = trimmed.startsWith("}")
            val effectiveIndent = if (startsWithClose) (indent - 1).coerceAtLeast(0) else indent
            val formatted = "    ".repeat(effectiveIndent) + trimmed
            val opens = trimmed.count { it == '{' }
            val closes = trimmed.count { it == '}' }
            indent = (indent + opens - closes).coerceAtLeast(0)
            formatted
        }
    }

    fun validateSyntax(text: String, fileName: String): SyntaxValidationResult {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext == "json") {
            return runCatching {
                Json.parseToJsonElement(text)
                SyntaxValidationResult(true, "Valid JSON")
            }.getOrElse { e ->
                SyntaxValidationResult(false, "JSON error: ${e.message?.lineSequence()?.firstOrNull() ?: "Invalid syntax"}")
            }
        }
        // Balanced delimiter check ignoring string literals and line/block comments
        val hashCommentExts = setOf("py", "sh", "bash", "yml", "yaml", "toml", "properties", "rb", "pl", "r")
        val supportsHashComment = ext in hashCommentExts
        val stack = ArrayDeque<Pair<Char, Int>>()
        var line = 1
        var inSingle = false
        var inDouble = false
        var inLineComment = false
        var inBlockComment = false
        var escaped = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            val next = if (i + 1 < text.length) text[i + 1] else '\u0000'
            if (ch == '\n') {
                line++
                escaped = false
                inLineComment = false
                i++
                continue
            }
            if (inLineComment) {
                i++
                continue
            }
            if (inBlockComment) {
                if (ch == '*' && next == '/') {
                    inBlockComment = false
                    i += 2
                } else {
                    i++
                }
                continue
            }
            if (escaped) {
                escaped = false
                i++
                continue
            }
            if (ch == '\\' && (inSingle || inDouble)) {
                escaped = true
                i++
                continue
            }
            if (!inSingle && !inDouble) {
                if (ch == '/' && next == '/') {
                    inLineComment = true
                    i += 2
                    continue
                }
                if (ch == '/' && next == '*') {
                    inBlockComment = true
                    i += 2
                    continue
                }
                if (ch == '#' && supportsHashComment) {
                    inLineComment = true
                    i++
                    continue
                }
            }
            if (ch == '"' && !inSingle) {
                inDouble = !inDouble
                i++
                continue
            }
            if (ch == '\'' && !inDouble) {
                inSingle = !inSingle
                i++
                continue
            }
            if (inSingle || inDouble) {
                i++
                continue
            }
            when (ch) {
                '(', '{', '[' -> stack.addLast(ch to line)
                ')', '}', ']' -> {
                    val expected = when (ch) {
                        ')' -> '('
                        '}' -> '{'
                        else -> '['
                    }
                    if (stack.isEmpty() || stack.last().first != expected) {
                        return SyntaxValidationResult(false, "Unmatched '$ch' at line $line")
                    }
                    stack.removeLast()
                }
            }
            i++
        }
        if (stack.isNotEmpty()) {
            val (unclosed, openLine) = stack.last()
            return SyntaxValidationResult(false, "Unclosed '$unclosed' opened at line $openLine")
        }
        return SyntaxValidationResult(true, "Syntax OK")
    }

    fun suggestCompletions(text: String, cursorOffset: Int, fileName: String): List<CodeSnippet> {
        val safeCursor = cursorOffset.coerceIn(0, text.length)
        val wordStart = (safeCursor - 1 downTo 0)
            .takeWhile { text[it].isLetterOrDigit() || text[it] == '_' || text[it] == '-' }
            .lastOrNull() ?: safeCursor
        val prefix = text.substring(wordStart, safeCursor).lowercase()
        if (prefix.length < 2) return emptyList()

        val ext = fileName.substringAfterLast('.', "").lowercase()
        val catalog = when (ext) {
            "kt", "kts" -> listOf(
                CodeSnippet("fun", "fun name()", "fun name() {\n    \n}"),
                CodeSnippet("data", "data class", "data class Name(\n    val id: String,\n)"),
                CodeSnippet("when", "when (x)", "when (value) {\n    else -> Unit\n}"),
                CodeSnippet("composable", "@Composable", "@Composable\nfun Component() {\n    \n}"),
                CodeSnippet("suspend", "suspend fun", "suspend fun fetch() {\n    \n}"),
            )
            "js", "ts" -> listOf(
                CodeSnippet("function", "function()", "function name() {\n    \n}"),
                CodeSnippet("const", "const = () =>", "const name = () => {\n    \n};"),
                CodeSnippet("console", "console.log()", "console.log();"),
                CodeSnippet("async", "async function", "async function run() {\n    \n}"),
                CodeSnippet("fetch", "fetch(url)", "const res = await fetch(url);\nconst data = await res.json();"),
            )
            "html", "htm" -> listOf(
                CodeSnippet("html", "HTML5 boilerplate", "<!DOCTYPE html>\n<html>\n<head>\n  <meta charset=\"UTF-8\">\n  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n  <title>Page</title>\n</head>\n<body>\n  \n</body>\n</html>"),
                CodeSnippet("div", "<div>", "<div>\n  \n</div>"),
                CodeSnippet("script", "<script>", "<script>\n  \n</script>"),
                CodeSnippet("style", "<style>", "<style>\n  \n</style>"),
                CodeSnippet("button", "<button>", "<button onclick=\"\">Click</button>"),
            )
            "css" -> listOf(
                CodeSnippet("flex", "display: flex", "display: flex;\nalign-items: center;\njustify-content: center;"),
                CodeSnippet("grid", "display: grid", "display: grid;\ngrid-template-columns: repeat(2, 1fr);\ngap: 12px;"),
                CodeSnippet("media", "@media", "@media (max-width: 768px) {\n  \n}"),
            )
            else -> listOf(
                CodeSnippet("todo", "TODO", "// TODO: "),
                CodeSnippet("name", "name:", "name: "),
            )
        }
        return catalog.filter { it.trigger.startsWith(prefix) || it.label.lowercase().contains(prefix) }.take(4)
    }

    fun projectTemplates(): Map<String, Pair<String, String>> = linkedMapOf(
        "HTML5 Web Page" to ("index.html" to """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Hello CommitShip</title>
  <style>
    body { font-family: system-ui, sans-serif; padding: 24px; background: #0f172a; color: #f8fafc; }
    button { padding: 10px 16px; border-radius: 8px; border: none; background: #38bdf8; color: #0f172a; font-weight: 600; }
  </style>
</head>
<body>
  <h1>Hello from CommitShip</h1>
  <button onclick="console.log('Clicked at ' + new Date().toISOString())">Test Console</button>
</body>
</html>
"""),
        "SVG Graphic" to ("assets/badge.svg" to """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 240 80">
  <rect width="240" height="80" rx="14" fill="#1e293b"/>
  <text x="120" y="47" fill="#38bdf8" font-family="sans-serif" font-size="22" font-weight="700" text-anchor="middle">CommitShip</text>
</svg>
"""),
        "Markdown Guide" to ("NOTES.md" to """# Project Notes

- Built and edited directly on Android with **CommitShip**
- Supports live Markdown preview and atomic GitHub commits
"""),
        "GitHub Actions Workflow" to (".github/workflows/ci.yml" to """name: CI

on:
  push:
    branches: [ main ]
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - run: echo "CI running"
"""),
    )
}
