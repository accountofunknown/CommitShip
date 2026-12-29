package io.commitship.core.git

import kotlin.math.max
import kotlin.math.min

enum class DiffLineKind {
    HUNK_HEADER,
    CONTEXT,
    ADDED,
    REMOVED,
}

data class DiffLine(
    val kind: DiffLineKind,
    val text: String,
    val oldLineNumber: Int? = null,
    val newLineNumber: Int? = null,
)

sealed class UnifiedDiffResult {
    data class Text(
        val lines: List<DiffLine>,
        val additions: Int,
        val deletions: Int,
        val truncated: Boolean = false,
    ) : UnifiedDiffResult()

    data class Binary(
        val oldSizeBytes: Int,
        val newSizeBytes: Int,
    ) : UnifiedDiffResult()
}

/**
 * Generates color-codable unified line diffs on-device using LCS with bounded memory
 * and automatic binary-file detection.
 */
object UnifiedDiffGenerator {

    private const val MAX_DIFF_LINES = 2500

    fun isBinary(bytes: ByteArray): Boolean {
        val sampleSize = min(bytes.size, 8192)
        if (sampleSize == 0) return false
        var nonPrintable = 0
        for (i in 0 until sampleSize) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0) return true
            if (b < 0x09 || (b in 0x0E..0x1F && b != 0x1B)) {
                nonPrintable++
            }
        }
        return nonPrintable.toDouble() / sampleSize.toDouble() > 0.15
    }

    fun generate(
        oldBytes: ByteArray?,
        newBytes: ByteArray?,
        contextLines: Int = 3,
    ): UnifiedDiffResult {
        val oldData = oldBytes ?: ByteArray(0)
        val newData = newBytes ?: ByteArray(0)

        if (isBinary(oldData) || isBinary(newData)) {
            return UnifiedDiffResult.Binary(oldData.size, newData.size)
        }

        val oldText = oldData.toString(Charsets.UTF_8)
        val newText = newData.toString(Charsets.UTF_8)

        val oldLines = splitLines(oldText)
        val newLines = splitLines(newText)

        if (oldLines.size > MAX_DIFF_LINES || newLines.size > MAX_DIFF_LINES) {
            val previewOld = oldLines.take(300)
            val previewNew = newLines.take(300)
            return buildDiff(previewOld, previewNew, contextLines, truncated = true)
        }

        return buildDiff(oldLines, newLines, contextLines, truncated = false)
    }

    private fun buildDiff(
        oldLines: List<String>,
        newLines: List<String>,
        contextLines: Int,
        truncated: Boolean,
    ): UnifiedDiffResult.Text {
        val ops = computeLcsOps(oldLines, newLines)

        // Identify indices of changed ops
        val changeIndices = ops.indices.filter { ops[it].kind != DiffLineKind.CONTEXT }
        if (changeIndices.isEmpty()) {
            return UnifiedDiffResult.Text(
                lines = emptyList(),
                additions = 0,
                deletions = 0,
                truncated = truncated,
            )
        }

        // Group into hunks with contextLines padding
        val ranges = mutableListOf<IntRange>()
        for (idx in changeIndices) {
            val start = max(0, idx - contextLines)
            val end = min(ops.lastIndex, idx + contextLines)
            if (ranges.isEmpty() || start > ranges.last().last + 1) {
                ranges.add(start..end)
            } else {
                val prev = ranges.removeAt(ranges.lastIndex)
                ranges.add(prev.first..max(prev.last, end))
            }
        }

        val resultLines = mutableListOf<DiffLine>()
        var additions = 0
        var deletions = 0

        for (range in ranges) {
            val slice = ops.subList(range.first, range.last + 1)
            val firstOld = slice.firstOrNull { it.oldLineNumber != null }?.oldLineNumber ?: 1
            val firstNew = slice.firstOrNull { it.newLineNumber != null }?.newLineNumber ?: 1
            val oldCount = slice.count { it.oldLineNumber != null }
            val newCount = slice.count { it.newLineNumber != null }

            resultLines.add(
                DiffLine(
                    kind = DiffLineKind.HUNK_HEADER,
                    text = "@@ -$firstOld,$oldCount +$firstNew,$newCount @@",
                )
            )
            for (line in slice) {
                if (line.kind == DiffLineKind.ADDED) additions++
                if (line.kind == DiffLineKind.REMOVED) deletions++
                resultLines.add(line)
            }
        }

        return UnifiedDiffResult.Text(
            lines = resultLines,
            additions = additions,
            deletions = deletions,
            truncated = truncated,
        )
    }

    private fun computeLcsOps(oldLines: List<String>, newLines: List<String>): List<DiffLine> {
        val m = oldLines.size
        val n = newLines.size
        val dp = Array(m + 1) { IntArray(n + 1) }

        for (i in m - 1 downTo 0) {
            for (j in n - 1 downTo 0) {
                dp[i][j] = if (oldLines[i] == newLines[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    max(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        val ops = mutableListOf<DiffLine>()
        var i = 0
        var j = 0
        while (i < m && j < n) {
            if (oldLines[i] == newLines[j]) {
                ops.add(DiffLine(DiffLineKind.CONTEXT, oldLines[i], i + 1, j + 1))
                i++
                j++
            } else if (dp[i + 1][j] >= dp[i][j + 1]) {
                ops.add(DiffLine(DiffLineKind.REMOVED, oldLines[i], i + 1, null))
                i++
            } else {
                ops.add(DiffLine(DiffLineKind.ADDED, newLines[j], null, j + 1))
                j++
            }
        }
        while (i < m) {
            ops.add(DiffLine(DiffLineKind.REMOVED, oldLines[i], i + 1, null))
            i++
        }
        while (j < n) {
            ops.add(DiffLine(DiffLineKind.ADDED, newLines[j], null, j + 1))
            j++
        }
        return ops
    }

    private fun splitLines(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        return text.replace("\r\n", "\n").trimEnd('\n').split('\n')
    }
}
