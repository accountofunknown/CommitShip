package io.commitship.core.git

/**
 * Lightweight, pure-Kotlin `.gitignore` matcher supporting comments, blank lines,
 * directory-only rules (`dir/`), root-anchored rules (`/foo`, `a/b`), glob wildcards
 * (`*`, `**`, `?`), and negation (`!pattern`).
 */
class GitIgnoreMatcher private constructor(
    private val rules: List<Rule>,
) {
    private data class Rule(
        val negated: Boolean,
        val directoryOnly: Boolean,
        val anchored: Boolean,
        val regex: Regex,
    )

    fun isIgnored(normalizedPath: String): Boolean {
        if (rules.isEmpty()) return false
        val path = normalizedPath.trimStart('/')
        if (path.isEmpty() || path == ".gitignore") return false

        val segments = path.split('/')
        val parentDirs = buildList {
            var prefix = ""
            for (i in 0 until segments.lastIndex) {
                prefix = if (prefix.isEmpty()) segments[i] else "$prefix/${segments[i]}"
                add(prefix)
            }
        }

        var ignored = false
        for (rule in rules) {
            val matched = if (rule.directoryOnly) {
                parentDirs.any { dir -> matchesRule(rule, dir) }
            } else {
                matchesRule(rule, path) || parentDirs.any { dir -> matchesRule(rule, dir) }
            }
            if (matched) {
                ignored = !rule.negated
            }
        }
        return ignored
    }

    private fun matchesRule(rule: Rule, candidatePath: String): Boolean {
        if (rule.anchored) {
            return rule.regex.matches(candidatePath)
        }
        val baseName = candidatePath.substringAfterLast('/')
        return rule.regex.matches(baseName) || rule.regex.matches(candidatePath)
    }

    companion object {
        val EMPTY = GitIgnoreMatcher(emptyList())

        fun parse(vararg contents: String?): GitIgnoreMatcher {
            val parsed = mutableListOf<Rule>()
            for (content in contents) {
                if (content.isNullOrBlank()) continue
                for (rawLine in content.lineSequence()) {
                    val line = rawLine.trimEnd('\r').trim()
                    if (line.isEmpty() || line.startsWith("#")) continue

                    var pattern = line
                    val negated = pattern.startsWith("!")
                    if (negated) pattern = pattern.removePrefix("!")
                    if (pattern.isEmpty()) continue

                    val directoryOnly = pattern.endsWith("/")
                    if (directoryOnly) pattern = pattern.trimEnd('/')
                    if (pattern.isEmpty()) continue

                    val startsWithSlash = pattern.startsWith("/")
                    if (startsWithSlash) pattern = pattern.removePrefix("/")
                    val anchored = startsWithSlash || pattern.contains('/')

                    parsed.add(
                        Rule(
                            negated = negated,
                            directoryOnly = directoryOnly,
                            anchored = anchored,
                            regex = globToRegex(pattern),
                        )
                    )
                }
            }
            return GitIgnoreMatcher(parsed)
        }

        private fun globToRegex(glob: String): Regex {
            val sb = StringBuilder("^")
            var i = 0
            while (i < glob.length) {
                val c = glob[i]
                when {
                    c == '*' && i + 1 < glob.length && glob[i + 1] == '*' -> {
                        if (i + 2 < glob.length && glob[i + 2] == '/') {
                            sb.append("(?:.*/)?")
                            i += 3
                        } else {
                            sb.append(".*")
                            i += 2
                        }
                    }
                    c == '*' -> {
                        sb.append("[^/]*")
                        i++
                    }
                    c == '?' -> {
                        sb.append("[^/]")
                        i++
                    }
                    c in "\\.^$+{}[]()|" -> {
                        sb.append('\\').append(c)
                        i++
                    }
                    else -> {
                        sb.append(c)
                        i++
                    }
                }
            }
            sb.append("$")
            return Regex(sb.toString())
        }
    }
}
