package io.commitship.core.git

/**
 * Detects staged files whose remote blob SHA has changed on the server since the file was
 * originally opened or imported, preventing silent overwrites of teammates' or CI commits.
 */
object StaleEditDetector {

    /**
     * @param stagedBaseShas Map of `path -> remoteBlobShaAtStageTime` (`null` if file did not exist remotely when staged).
     * @param currentRemoteEntries The freshly fetched remote Git tree entries.
     * @return Set of staged paths whose remote state diverged from the recorded base SHA.
     */
    fun detectStalePaths(
        stagedBaseShas: Map<String, String?>,
        currentRemoteEntries: List<RemoteTreeEntry>,
    ): Set<String> {
        if (stagedBaseShas.isEmpty()) return emptySet()
        val currentByPath = currentRemoteEntries
            .filter { it.type == "blob" }
            .associate { it.path to it.sha }

        val stale = linkedSetOf<String>()
        for ((path, expectedBaseSha) in stagedBaseShas) {
            val currentSha = currentByPath[path]
            if (expectedBaseSha != currentSha) {
                stale.add(path)
            }
        }
        return stale
    }
}
