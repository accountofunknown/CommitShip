package io.commitship.core.git

sealed class ConflictCheckResult {
    data object Safe : ConflictCheckResult()

    data class HeadMoved(
        val expectedSha: String,
        val actualSha: String,
    ) : ConflictCheckResult()
}

/**
 * Prevents accidental force-pushes or silent overwrites by checking that the target branch HEAD
 * has not advanced since the remote tree was fetched for diffing.
 */
object ConflictGuard {

    fun verifyHeadUnchanged(expectedHeadSha: String, liveHeadSha: String): ConflictCheckResult {
        val expected = expectedHeadSha.trim().lowercase()
        val live = liveHeadSha.trim().lowercase()
        return if (expected.isNotEmpty() && expected == live) {
            ConflictCheckResult.Safe
        } else {
            ConflictCheckResult.HeadMoved(expectedSha = expected, actualSha = live)
        }
    }
}
