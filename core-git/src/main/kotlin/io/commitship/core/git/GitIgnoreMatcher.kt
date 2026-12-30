package io.commitship.core.git

/**
 * Lightweight, pure-Kotlin `.gitignore` matcher supporting root and nested subdirectory
 * `.gitignore` files, comments, blank lines, directory-only rules (`dir/`), root-anchored
 * rules (`/foo`, `a/b`), glob wildcards (`*`, `**`, `?`), and negation (`!pattern`).
 */
class GitIgnoreMatcher private constructor(
    private val rules: List<Rule>,
) {
    private data class Rule(
        val baseDir: String, // "" for root .gitignore, or "app" for app/.gitignore
        val negated: Boolean,
        val directoryOnly: Boolean,
        val anchored: Boolean,
        val regex: Regex,
    )

    fun isIgnored(normalizedPath: String): Boolean {
        if (rules.isEmpty()) return false
        val path = normalizedPath.trimStart('/')
        if (path.isEmpty() || path == ".gitignore" || path.endsWith("/.gitignore")) return false

        val rootSegments = path.split('/')
        val rootParentDirs = buildList(maxOf(0, rootSegments.lastIndex)) {
            var p = ""
            for (i in 0 until rootSegments.lastIndex) {
                p = if (p.isEmpty()) rootSegments[i] else "$p/${rootSegments[i]}"
                add(p)
            }
        }
        var ignored = false
        for (rule in rules) {
            val relPath: String
            val parentDirs: List<String>
            if (rule.baseDir.isEmpty()) {
                relPath = path
                parentDirs = rootParentDirs
            } else {
                val prefix = "${rule.baseDir}/"
                if (!path.startsWith(prefix)) continue
                relPath = path.removePrefix(prefix)
                if (relPath.isEmpty()) continue
                val segments = relPath.split('/')
                parentDirs = buildList(maxOf(0, segments.lastIndex)) {
                    var p = ""
                    for (i in 0 until segments.lastIndex) {
                        p = if (p.isEmpty()) segments[i] else "$p/${segments[i]}"
                        add(p)
                    }
                }
            }
            val matched = if (rule.directoryOnly) {
                parentDirs.any { dir -> matchesRule(rule, dir) }
            } else {
                matchesRule(rule, relPath) || parentDirs.any { dir -> matchesRule(rule, dir) }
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
                parseInto(baseDir = "", content = content, out = parsed)
            }
            return GitIgnoreMatcher(parsed)
        }

        /**
         * Parses multiple `.gitignore` files keyed by their directory prefix (`""` for root,
         * `"app"` for `app/.gitignore`), sorted shallowest-first so nested rules override parent rules.
         */
        fun parseScoped(scopedContents: Map<String, String>): GitIgnoreMatcher {
            if (scopedContents.isEmpty()) return EMPTY
            val parsed = mutableListOf<Rule>()
            val sortedDirs = scopedContents.keys.sortedWith(compareBy<String>({ it.count { ch -> ch == '/' } }, { it.length }, { it }))
            for (dir in sortedDirs) {
                val cleanDir = dir.trim().trim('/')
                parseInto(baseDir = cleanDir, content = scopedContents[dir], out = parsed)
            }
            return GitIgnoreMatcher(parsed)
        }

        private fun parseInto(baseDir: String, content: String?, out: MutableList<Rule>) {
            if (content.isNullOrBlank()) return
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

                out.add(
                    Rule(
                        baseDir = baseDir,
                        negated = negated,
                        directoryOnly = directoryOnly,
                        anchored = anchored,
                        regex = globToRegex(pattern),
                    )
                )
            }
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
