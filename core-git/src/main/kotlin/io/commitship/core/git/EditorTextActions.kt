package io.commitship.core.git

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

    fun findMatchRanges(text: String, query: String): List<IntRange> {
        if (query.isEmpty()) return emptyList()
        val matches = mutableListOf<IntRange>()
        var index = text.indexOf(query, startIndex = 0, ignoreCase = true)
        while (index >= 0) {
            matches.add(index until (index + query.length))
            index = text.indexOf(query, startIndex = index + query.length, ignoreCase = true)
        }
        return matches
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
            val startsWithClose = trimmed.startsWith("}") || trimmed.startsWith(")") || trimmed.startsWith("]")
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
        // Balanced delimiter check ignoring string literals
        val stack = ArrayDeque<Pair<Char, Int>>()
        var line = 1
        var inSingle = false
        var inDouble = false
        var escaped = false
        for (ch in text) {
            if (ch == '\n') {
                line++
                escaped = false
                continue
            }
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && (inSingle || inDouble)) {
                escaped = true
                continue
            }
            if (ch == '"' && !inSingle) {
                inDouble = !inDouble
                continue
            }
            if (ch == '\'' && !inDouble) {
                inSingle = !inSingle
                continue
            }
            if (inSingle || inDouble) continue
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
