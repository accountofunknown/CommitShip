package io.commitship.core.github

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString
import java.io.IOException

// ── 1. PR "Commit Suggestion" pure helpers & API ─────────────────────────────

/**
 * Extracts the replacement text inside a GitHub Markdown ```suggestion ... ``` block,
 * or returns null if the comment contains no suggestion block.
 */
fun extractSuggestionBlock(commentBody: String): String? {
    val re = Regex("""```suggestion\r?\n([\s\S]*?)```""")
    val m = re.find(commentBody) ?: return null
    return m.groupValues[1].trimEnd('\r', '\n')
}

/**
 * Replaces 1-indexed inclusive lines [startLine..endLine] in [fileContent] with [replacement].
 */
fun applySuggestedLineChange(
    fileContent: String,
    startLine: Int,
    endLine: Int,
    replacement: String,
): String {
    val lines = fileContent.split("\n").toMutableList()
    val s = (startLine - 1).coerceIn(0, lines.size)
    val e = (endLine - 1).coerceIn(s, maxOf(s, lines.size - 1))
    val repLines = if (replacement.isEmpty()) emptyList() else replacement.split("\n")
    val before = if (s > 0) lines.subList(0, s) else emptyList()
    val after = if (e + 1 < lines.size) lines.subList(e + 1, lines.size) else emptyList()
    return (before + repLines + after).joinToString("\n")
}

/**
 * Commits a PR ```suggestion block directly to [branch] via the GitHub Contents API.
 */
suspend fun GitHubExtendedApi.commitPrSuggestion(
    owner: String,
    repo: String,
    branch: String,
    path: String,
    startLine: Int,
    endLine: Int,
    replacement: String,
    commitMessage: String = "Apply suggestion to $path",
) {
    val url = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/contents/${api.encPath(path)}?ref=${api.enc(branch)}"
    val obj = api.getJson<JsonObject>(url)
    val sha = obj["sha"]?.jsonPrimitive?.content.orEmpty()
    require(sha.isNotBlank()) { "Could not resolve blob SHA for $path on $branch" }
    val b64 = obj["content"]?.jsonPrimitive?.content?.replace("\n", "")?.replace("\r", "").orEmpty()
    val current = b64.decodeBase64()?.utf8() ?: throw IOException("Invalid base64 content for $path")
    val updated = applySuggestedLineChange(current, startLine, endLine, replacement)
    val encodedNew = updated.toByteArray(Charsets.UTF_8).toByteString().base64()
    val payload = buildJsonObject {
        put("message", commitMessage.trim().ifBlank { "Apply suggestion to $path" })
        put("content", encodedNew)
        put("sha", sha)
        put("branch", branch)
    }.toString()
    api.sendNoContent("PUT", "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/contents/${api.encPath(path)}", payload)
}

// ── 2. Commit Cherry-Pick & Revert pure patch engine & Git Data API ─────────

/**
 * Applies a unified diff [patch] to [fileContent] either forward (cherry-pick, [reverse]=false)
 * or in reverse (revert, [reverse]=true).
 */
fun applyUnifiedPatch(
    fileContent: String,
    patch: String,
    reverse: Boolean = false,
): String {
    if (patch.isBlank()) return fileContent
    val lines = fileContent.split("\n").toMutableList()
    val hunkRe = Regex("""^@@ -(\d+)(?:,\d+)? \+(\d+)(?:,\d+)? @@.*""")
    val patchLines = patch.lines()
    var i = 0
    var lineOffset = 0

    while (i < patchLines.size) {
        val m = hunkRe.matchEntire(patchLines[i])
        if (m == null) {
            i++
            continue
        }
        val origStart = (if (reverse) m.groupValues[2] else m.groupValues[1]).toIntOrNull() ?: 1
        var cursor = (origStart - 1 + lineOffset).coerceIn(0, lines.size)
        i++
        while (i < patchLines.size && !patchLines[i].startsWith("@@")) {
            val raw = patchLines[i]
            val expectRemove = if (reverse) '+' else '-'
            val expectAdd = if (reverse) '-' else '+'
            when {
                raw.startsWith(expectRemove) -> {
                    val target = raw.drop(1)
                    if (cursor < lines.size && lines[cursor] == target) {
                        lines.removeAt(cursor)
                        lineOffset--
                    } else {
                        val nearby = lines.indexOf(target)
                        if (nearby >= 0) {
                            lines.removeAt(nearby)
                            cursor = nearby
                            lineOffset--
                        }
                    }
                }
                raw.startsWith(expectAdd) -> {
                    val ins = raw.drop(1)
                    lines.add(cursor.coerceIn(0, lines.size), ins)
                    cursor++
                    lineOffset++
                }
                raw.startsWith(" ") -> {
                    cursor++
                }
            }
            i++
        }
    }
    return lines.joinToString("\n")
}

/**
 * Performs a server-side cherry-pick ([isRevert]=false) or revert ([isRevert]=true) of [commitSha]
 * onto [targetBranch] using GitHub's Git Data API (blobs -> tree -> commit -> ref update).
 */
suspend fun GitHubExtendedApi.cherryPickOrRevertCommit(
    owner: String,
    repo: String,
    targetBranch: String,
    commitSha: String,
    isRevert: Boolean,
): String {
    val detail = api.getJson<CommitDetailResponse>("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/commits/${api.enc(commitSha)}")
    val headSha = api.getBranchHeadSha(owner, repo, targetBranch)
    val baseTreeSha = api.getCommitTreeSha(owner, repo, headSha)
    val treeEntries = mutableListOf<GitTreeEntryRequest>()

    for (file in detail.files) {
        val patch = file.patch ?: continue
        val currentText = runCatching {
            val obj = api.getJson<JsonObject>("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/contents/${api.encPath(file.filename)}?ref=${api.enc(targetBranch)}")
            val b64 = obj["content"]?.jsonPrimitive?.content?.replace("\n", "")?.replace("\r", "").orEmpty()
            if (b64.isBlank()) "" else b64.decodeBase64()?.utf8().orEmpty()
        }.getOrDefault("")

        val updatedText = applyUnifiedPatch(currentText, patch, reverse = isRevert)
        val blobSha = api.createBlob(owner, repo, updatedText.toByteArray(Charsets.UTF_8))
        treeEntries += GitTreeEntryRequest(
            path = file.filename,
            mode = "100644",
            type = "blob",
            sha = blobSha,
        )
    }
    require(treeEntries.isNotEmpty()) { "Commit ${commitSha.take(7)} has no text patches to apply" }

    val newTreeSha = api.createTree(owner, repo, baseTreeSha, treeEntries)
    val shortSha = commitSha.take(7)
    val subject = detail.commit.message.lines().firstOrNull().orEmpty().take(72)
    val msg = if (isRevert) {
        "Revert \"$subject\"\n\nThis reverts commit $commitSha."
    } else {
        "$subject (cherry picked from commit $shortSha)"
    }
    val newCommitSha = api.createCommit(owner, repo, msg, newTreeSha, listOf(headSha))
    api.updateBranchRef(owner, repo, targetBranch, newCommitSha, force = false)
    return newCommitSha
}
