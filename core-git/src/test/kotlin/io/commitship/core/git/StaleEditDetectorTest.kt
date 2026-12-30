package io.commitship.core.git

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StaleEditDetectorTest {

    private fun blob(path: String, sha: String) = RemoteTreeEntry(
        path = path,
        mode = FileDiffItem.MODE_FILE,
        type = "blob",
        sha = sha,
        size = 10L,
    )

    @Test
    fun `detectStalePaths returns empty set when stagedBaseShas is empty or all SHAs match`() {
        val remote = listOf(blob("README.md", "aaa111"), blob("app/Main.kt", "bbb222"))
        assertTrue(StaleEditDetector.detectStalePaths(emptyMap(), remote).isEmpty())
        assertTrue(
            StaleEditDetector.detectStalePaths(
                mapOf("README.md" to "aaa111", "app/Main.kt" to "bbb222", "new.txt" to null),
                remote,
            ).isEmpty()
        )
    }

    @Test
    fun `detectStalePaths flags modified deleted and newly created remote files`() {
        val remote = listOf(
            blob("README.md", "aaa999"), // changed remotely
            blob("new_conflict.kt", "ccc333"), // created remotely while staged as new (null)
        )
        val stale = StaleEditDetector.detectStalePaths(
            stagedBaseShas = mapOf(
                "README.md" to "aaa111",
                "deleted_remotely.kt" to "ddd444",
                "new_conflict.kt" to null,
                "truly_new.kt" to null,
            ),
            currentRemoteEntries = remote,
        )
        assertEquals(setOf("README.md", "deleted_remotely.kt", "new_conflict.kt"), stale)
    }
}
