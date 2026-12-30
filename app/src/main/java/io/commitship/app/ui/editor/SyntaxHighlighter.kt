package io.commitship.app.ui.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

enum class EditorColorTheme(val displayName: String) {
    DEFAULT("Default"),
    DRACULA("Dracula"),
    MONOKAI("Monokai"),
    SOLARIZED("Solarized"),
    GITHUB("GitHub"),
}

data class CodeSyntaxPalette(
    val background: Color?,
    val foreground: Color?,
    val gutterBackground: Color?,
    val keyword: Color,
    val string: Color,
    val comment: Color,
    val number: Color,
    val tagOrAnnotation: Color,
)

fun syntaxPaletteForTheme(
    isDark: Boolean,
    editorTheme: EditorColorTheme = EditorColorTheme.DEFAULT,
): CodeSyntaxPalette = when (editorTheme) {
    EditorColorTheme.DRACULA -> CodeSyntaxPalette(
        background = Color(0xFF282A36),
        foreground = Color(0xFFF8F8F2),
        gutterBackground = Color(0xFF21222C),
        keyword = Color(0xFFFF79C6),
        string = Color(0xFFF1FA8C),
        comment = Color(0xFF6272A4),
        number = Color(0xFFBD93F9),
        tagOrAnnotation = Color(0xFF8BE9FD),
    )
    EditorColorTheme.MONOKAI -> CodeSyntaxPalette(
        background = Color(0xFF272822),
        foreground = Color(0xFFF8F8F2),
        gutterBackground = Color(0xFF1E1F1C),
        keyword = Color(0xFFF92672),
        string = Color(0xFFE6DB74),
        comment = Color(0xFF75715E),
        number = Color(0xFFAE81FF),
        tagOrAnnotation = Color(0xFFA6E22E),
    )
    EditorColorTheme.SOLARIZED -> if (isDark) {
        CodeSyntaxPalette(
            background = Color(0xFF002B36),
            foreground = Color(0xFF839496),
            gutterBackground = Color(0xFF073642),
            keyword = Color(0xFF859900),
            string = Color(0xFF2AA198),
            comment = Color(0xFF586E75),
            number = Color(0xFFD33682),
            tagOrAnnotation = Color(0xFF268BD2),
        )
    } else {
        CodeSyntaxPalette(
            background = Color(0xFFFDF6E3),
            foreground = Color(0xFF586E75),
            gutterBackground = Color(0xFFEEE8D5),
            keyword = Color(0xFF859900),
            string = Color(0xFF2AA198),
            comment = Color(0xFF93A1A1),
            number = Color(0xFFD33682),
            tagOrAnnotation = Color(0xFF268BD2),
        )
    }
    EditorColorTheme.GITHUB -> if (isDark) {
        CodeSyntaxPalette(
            background = Color(0xFF0D1117),
            foreground = Color(0xFFC9D1D9),
            gutterBackground = Color(0xFF161B22),
            keyword = Color(0xFFFF7B72),
            string = Color(0xFFA5D6FF),
            comment = Color(0xFF8B949E),
            number = Color(0xFF79C0FF),
            tagOrAnnotation = Color(0xFFD2A8FF),
        )
    } else {
        CodeSyntaxPalette(
            background = Color(0xFFFFFFFF),
            foreground = Color(0xFF24292F),
            gutterBackground = Color(0xFFF6F8FA),
            keyword = Color(0xFFCF222E),
            string = Color(0xFF0A3069),
            comment = Color(0xFF6E7781),
            number = Color(0xFF0550AE),
            tagOrAnnotation = Color(0xFF8250DF),
        )
    }
    EditorColorTheme.DEFAULT -> if (isDark) {
        CodeSyntaxPalette(
            background = null,
            foreground = null,
            gutterBackground = null,
            keyword = Color(0xFFC792EA),
            string = Color(0xFFC3E88D),
            comment = Color(0xFF7F8C98),
            number = Color(0xFFF78C6C),
            tagOrAnnotation = Color(0xFF82AAFF),
        )
    } else {
        CodeSyntaxPalette(
            background = null,
            foreground = null,
            gutterBackground = null,
            keyword = Color(0xFF7C3AED),
            string = Color(0xFF15803D),
            comment = Color(0xFF64748B),
            number = Color(0xFFC2410C),
            tagOrAnnotation = Color(0xFF1D4ED8),
        )
    }
}

/**
 * Lightweight, zero-dependency syntax highlighter for mobile code editing.
 * Highlights keywords, strings, comments, numbers, annotations, and HTML/XML/SVG tags.
 */
class CodeSyntaxVisualTransformation(
    private val fileName: String,
    private val palette: CodeSyntaxPalette,
) : VisualTransformation {

    private val ext = fileName.substringAfterLast('.', "").lowercase()
    private var lastRaw: String? = null
    private var lastTransformed: TransformedText? = null

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.length > 60_000) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        if (raw == lastRaw) {
            lastTransformed?.let { return it }
        }
        val highlighted = highlightCode(raw, ext, palette)
        val result = TransformedText(highlighted, OffsetMapping.Identity)
        lastRaw = raw
        lastTransformed = result
        return result
    }

    companion object {
        private val CODE_KEYWORDS = Regex(
            """\b(package|import|class|interface|object|enum|sealed|data|fun|val|var|override|private|public|protected|internal|open|abstract|companion|return|if|else|when|for|while|do|try|catch|finally|throw|suspend|inline|const|true|false|null|function|export|default|async|await|let|new|this|super|void|int|long|boolean|string|final|static|extends|implements|def|from|as|in|not|and|or)\b"""
        )
        private val STRING_REGEX = Regex(""""(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'""")
        private val SLASH_COMMENT_REGEX = Regex("""//.*$""", RegexOption.MULTILINE)
        private val HASH_COMMENT_REGEX = Regex("""#.*$""", RegexOption.MULTILINE)
        private val BLOCK_COMMENT_REGEX = Regex("""/\*[\s\S]*?\*/""")
        private val HASH_COMMENT_EXTS = setOf("py", "sh", "bash", "yml", "yaml", "toml", "properties", "rb", "pl", "r")
        private val INLINE_CODE_REGEX = Regex("""`([^`]+)`""")
        private val BOLD_REGEX = Regex("""\*\*([^*]+)\*\*""")
        private val NUMBER_REGEX = Regex("""\b0x[0-9a-fA-F]+\b|\b\d+(?:\.\d+)?[fFdDlL]?\b""")
        private val ANNOTATION_REGEX = Regex("""@[A-Za-z_][A-Za-z0-9_]*""")
        private val TAG_REGEX = Regex("""</?[A-Za-z][A-Za-z0-9:_-]*|/>|>""")
        private val YAML_KEY_REGEX = Regex("""^(\s*[A-Za-z0-9_.-]+):""", RegexOption.MULTILINE)
        private val MD_HEADING_REGEX = Regex("""^#{1,6}\s+.*$""", RegexOption.MULTILINE)

        fun highlightCode(
            raw: String,
            ext: String,
            palette: CodeSyntaxPalette,
        ): AnnotatedString {
            val builder = AnnotatedString.Builder(raw)

            when (ext) {
                "xml", "html", "htm", "svg" -> {
                    for (m in TAG_REGEX.findAll(raw)) {
                        builder.addStyle(
                            SpanStyle(color = palette.tagOrAnnotation, fontWeight = FontWeight.Medium),
                            m.range.first,
                            m.range.last + 1,
                        )
                    }
                    for (m in STRING_REGEX.findAll(raw)) {
                        builder.addStyle(SpanStyle(color = palette.string), m.range.first, m.range.last + 1)
                    }
                }
                "yml", "yaml" -> {
                    for (m in YAML_KEY_REGEX.findAll(raw)) {
                        val g = m.groups[1] ?: continue
                        builder.addStyle(
                            SpanStyle(color = palette.tagOrAnnotation, fontWeight = FontWeight.Medium),
                            g.range.first,
                            g.range.last + 1,
                        )
                    }
                    for (m in STRING_REGEX.findAll(raw)) {
                        builder.addStyle(SpanStyle(color = palette.string), m.range.first, m.range.last + 1)
                    }
                    for (m in HASH_COMMENT_REGEX.findAll(raw)) {
                        builder.addStyle(
                            SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Normal),
                            m.range.first,
                            m.range.last + 1,
                        )
                    }
                }
                "md", "markdown" -> {
                    for (m in MD_HEADING_REGEX.findAll(raw)) {
                        builder.addStyle(
                            SpanStyle(color = palette.keyword, fontWeight = FontWeight.Bold),
                            m.range.first,
                            m.range.last + 1,
                        )
                    }
                }
                else -> {
                    for (m in CODE_KEYWORDS.findAll(raw)) {
                        builder.addStyle(
                            SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium),
                            m.range.first,
                            m.range.last + 1,
                        )
                    }
                    for (m in ANNOTATION_REGEX.findAll(raw)) {
                        builder.addStyle(SpanStyle(color = palette.tagOrAnnotation), m.range.first, m.range.last + 1)
                    }
                    for (m in NUMBER_REGEX.findAll(raw)) {
                        builder.addStyle(SpanStyle(color = palette.number), m.range.first, m.range.last + 1)
                    }
                    for (m in STRING_REGEX.findAll(raw)) {
                        builder.addStyle(
                            SpanStyle(color = palette.string, fontWeight = FontWeight.Normal),
                            m.range.first,
                            m.range.last + 1,
                        )
                    }
                    val lineCommentRegex = if (ext in HASH_COMMENT_EXTS) HASH_COMMENT_REGEX else SLASH_COMMENT_REGEX
                    for (m in lineCommentRegex.findAll(raw)) {
                        builder.addStyle(
                            SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Normal),
                            m.range.first,
                            m.range.last + 1,
                        )
                    }
                    for (m in BLOCK_COMMENT_REGEX.findAll(raw)) {
                        builder.addStyle(
                            SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Normal),
                            m.range.first,
                            m.range.last + 1,
                        )
                    }
                }
            }

            return builder.toAnnotatedString()
        }

        fun renderMarkdownToHtml(markdown: String, isDark: Boolean): String {
            val bg = if (isDark) "#0F172A" else "#FFFFFF"
            val fg = if (isDark) "#E2E8F0" else "#0F172A"
            val codeBg = if (isDark) "#1E293B" else "#F1F5F9"
            val border = if (isDark) "#334155" else "#CBD5E1"

            val body = buildString {
                var inCodeBlock = false
                var inList = false
                for (rawLine in markdown.lines()) {
                    val trimmed = rawLine.trim()
                    if (trimmed.startsWith("```")) {
                        if (inList) {
                            append("</ul>")
                            inList = false
                        }
                        if (inCodeBlock) {
                            append("</code></pre>")
                        } else {
                            append("<pre><code>")
                        }
                        inCodeBlock = !inCodeBlock
                        continue
                    }
                    if (inCodeBlock) {
                        append(escapeHtml(rawLine)).append("\n")
                        continue
                    }
                    when {
                        trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                            if (!inList) {
                                append("<ul>")
                                inList = true
                            }
                            append("<li>").append(formatInlineMarkdown(trimmed.drop(2))).append("</li>")
                        }
                        trimmed.startsWith("### ") -> {
                            if (inList) { append("</ul>"); inList = false }
                            append("<h3>").append(formatInlineMarkdown(trimmed.drop(4))).append("</h3>")
                        }
                        trimmed.startsWith("## ") -> {
                            if (inList) { append("</ul>"); inList = false }
                            append("<h2>").append(formatInlineMarkdown(trimmed.drop(3))).append("</h2>")
                        }
                        trimmed.startsWith("# ") -> {
                            if (inList) { append("</ul>"); inList = false }
                            append("<h1>").append(formatInlineMarkdown(trimmed.drop(2))).append("</h1>")
                        }
                        trimmed.isEmpty() -> {
                            if (inList) { append("</ul>"); inList = false }
                        }
                        else -> {
                            if (inList) { append("</ul>"); inList = false }
                            append("<p>").append(formatInlineMarkdown(trimmed)).append("</p>")
                        }
                    }
                }
                if (inList) append("</ul>")
                if (inCodeBlock) append("</code></pre>")
            }

            return """
                <!DOCTYPE html>
                <html>
                <head>
                  <meta name="viewport" content="width=device-width, initial-scale=1.0">
                  <meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; img-src data:;">
                  <style>
                    body { font-family: sans-serif; background: $bg; color: $fg; padding: 16px; line-height: 1.55; margin: 0; }
                    h1, h2, h3 { margin-top: 1.1em; border-bottom: 1px solid $border; padding-bottom: 4px; }
                    code { font-family: monospace; background: $codeBg; padding: 2px 5px; border-radius: 4px; }
                    pre { background: $codeBg; padding: 12px; border-radius: 8px; overflow-x: auto; }
                    pre code { padding: 0; }
                    ul { padding-left: 20px; }
                  </style>
                </head>
                <body>$body</body>
                </html>
            """.trimIndent()
        }

        fun renderSvgToHtml(svg: String, isDark: Boolean): String {
            val bg = if (isDark) "#0F172A" else "#F8FAFC"
            return """
                <!DOCTYPE html>
                <html>
                <head>
                  <meta name="viewport" content="width=device-width, initial-scale=1.0">
                  <meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; img-src data:;">
                  <style>
                    body { margin: 0; min-height: 100vh; display: flex; align-items: center; justify-content: center; background: $bg; padding: 16px; box-sizing: border-box; }
                    svg { max-width: 100%; height: auto; }
                  </style>
                </head>
                <body>$svg</body>
                </html>
            """.trimIndent()
        }

        private fun escapeHtml(text: String): String = text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")

        private fun formatInlineMarkdown(line: String): String {
            var out = escapeHtml(line)
            out = out.replace(INLINE_CODE_REGEX, "<code>$1</code>")
            out = out.replace(BOLD_REGEX, "<strong>$1</strong>")
            return out
        }
    }
}
