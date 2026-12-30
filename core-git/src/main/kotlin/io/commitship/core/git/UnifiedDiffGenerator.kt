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
 * Generates color-codable unified line diffs on-device using prefix/suffix trimming + LCS
 * to keep heap usage tiny on mobile devices, with automatic binary-file detection.
 */
object UnifiedDiffGenerator {

    private const val MAX_CORE_DIFF_LINES = 900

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

        val oldLines = splitLines(oldData.toString(Charsets.UTF_8))
        val newLines = splitLines(newData.toString(Charsets.UTF_8))

        // Trim identical prefix & suffix so large files with localized edits use near-zero memory
        var prefix = 0
        val minLen = min(oldLines.size, newLines.size)
        while (prefix < minLen && oldLines[prefix] == newLines[prefix]) {
            prefix++
        }

        var suffix = 0
        val maxSuffix = min(oldLines.size - prefix, newLines.size - prefix)
        while (
            suffix < maxSuffix &&
            oldLines[oldLines.size - 1 - suffix] == newLines[newLines.size - 1 - suffix]
        ) {
            suffix++
        }

        val oldCoreEnd = oldLines.size - suffix
        val newCoreEnd = newLines.size - suffix
        if (prefix == oldCoreEnd && prefix == newCoreEnd) {
            return UnifiedDiffResult.Text(lines = emptyList(), additions = 0, deletions = 0)
        }

        val oldCoreLen = oldCoreEnd - prefix
        val newCoreLen = newCoreEnd - prefix

        val truncated = oldCoreLen > MAX_CORE_DIFF_LINES || newCoreLen > MAX_CORE_DIFF_LINES
        val coreOps = if (truncated) {
            buildTruncatedCoreOps(
                oldCore = oldLines.subList(prefix, min(oldCoreEnd, prefix + 250)),
                newCore = newLines.subList(prefix, min(newCoreEnd, prefix + 250)),
                oldOffset = prefix,
                newOffset = prefix,
            )
        } else {
            computeLcsOps(
                oldLines = oldLines.subList(prefix, oldCoreEnd),
                newLines = newLines.subList(prefix, newCoreEnd),
                oldOffset = prefix,
                newOffset = prefix,
            )
        }

        // Re-attach bounded leading/trailing context lines around the changed core
        val leadContextStart = max(0, prefix - contextLines)
        val trailContextEnd = if (truncated) oldCoreEnd else min(oldLines.size, oldCoreEnd + contextLines)

        val fullOps = ArrayList<DiffLine>(
            (prefix - leadContextStart) + coreOps.size + (trailContextEnd - oldCoreEnd)
        )
        for (idx in leadContextStart until prefix) {
            fullOps.add(DiffLine(DiffLineKind.CONTEXT, oldLines[idx], idx + 1, idx + 1))
        }
        fullOps.addAll(coreOps)
        for (i in 0 until (trailContextEnd - oldCoreEnd)) {
            val oldIdx = oldCoreEnd + i
            val newIdx = newCoreEnd + i
            fullOps.add(DiffLine(DiffLineKind.CONTEXT, oldLines[oldIdx], oldIdx + 1, newIdx + 1))
        }

        return formatHunks(fullOps, contextLines, truncated)
    }

    private fun buildTruncatedCoreOps(
        oldCore: List<String>,
        newCore: List<String>,
        oldOffset: Int,
        newOffset: Int,
    ): List<DiffLine> {
        val ops = ArrayList<DiffLine>(oldCore.size + newCore.size)
        oldCore.forEachIndexed { idx, line ->
            ops.add(DiffLine(DiffLineKind.REMOVED, line, oldOffset + idx + 1, null))
        }
        newCore.forEachIndexed { idx, line ->
            ops.add(DiffLine(DiffLineKind.ADDED, line, null, newOffset + idx + 1))
        }
        return ops
    }

    private fun formatHunks(
        ops: List<DiffLine>,
        contextLines: Int,
        truncated: Boolean,
    ): UnifiedDiffResult.Text {
        val changeIndices = ops.indices.filter { ops[it].kind != DiffLineKind.CONTEXT }
        if (changeIndices.isEmpty()) {
            return UnifiedDiffResult.Text(
                lines = emptyList(),
                additions = 0,
                deletions = 0,
                truncated = truncated,
            )
        }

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
            val oldCount = slice.count { it.oldLineNumber != null }
            val newCount = slice.count { it.newLineNumber != null }
            val firstOld = slice.firstOrNull { it.oldLineNumber != null }?.oldLineNumber ?: if (oldCount == 0) 0 else 1
            val firstNew = slice.firstOrNull { it.newLineNumber != null }?.newLineNumber ?: if (newCount == 0) 0 else 1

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

    private fun computeLcsOps(
        oldLines: List<String>,
        newLines: List<String>,
        oldOffset: Int,
        newOffset: Int,
    ): List<DiffLine> {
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
                ops.add(DiffLine(DiffLineKind.CONTEXT, oldLines[i], oldOffset + i + 1, newOffset + j + 1))
                i++
                j++
            } else if (dp[i + 1][j] >= dp[i][j + 1]) {
                ops.add(DiffLine(DiffLineKind.REMOVED, oldLines[i], oldOffset + i + 1, null))
                i++
            } else {
                ops.add(DiffLine(DiffLineKind.ADDED, newLines[j], null, newOffset + j + 1))
                j++
            }
        }
        while (i < m) {
            ops.add(DiffLine(DiffLineKind.REMOVED, oldLines[i], oldOffset + i + 1, null))
            i++
        }
        while (j < n) {
            ops.add(DiffLine(DiffLineKind.ADDED, newLines[j], null, newOffset + j + 1))
            j++
        }
        return ops
    }

    private fun splitLines(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        return text.replace("\r\n", "\n").trimEnd('\n').split('\n')
    }
}
