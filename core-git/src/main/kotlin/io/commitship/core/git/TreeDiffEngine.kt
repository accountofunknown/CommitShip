package io.commitship.core.git

enum class SyncMode {
    /** Adds new files and updates modified files; never deletes existing remote files. */
    UPDATE_ONLY,

    /** Also deletes stale remote files inside selected managed folders, honoring protected paths. */
    SYNC_AND_PRUNE,
}

enum class ChangeType {
    ADDED,
    MODIFIED,
    DELETED,
    MODE_CHANGED,
    UNCHANGED,
}

data class RemoteTreeEntry(
    val path: String,
    val mode: String,
    val type: String,
    val sha: String,
    val size: Long? = null,
)

data class DiffOptions(
    val syncMode: SyncMode = SyncMode.UPDATE_ONLY,
    val managedFolders: List<String> = emptyList(),
    val protectedPaths: List<String> = DEFAULT_PROTECTED_PATHS,
    val executableRules: List<String> = ZipArchiveImporter.DEFAULT_EXECUTABLE_RULES,
) {
    companion object {
        val DEFAULT_PROTECTED_PATHS = listOf(
            ".github/",
            "fastlane/metadata/",
        )
    }
}

data class FileDiffItem(
    val path: String,
    val changeType: ChangeType,
    val localFile: StagedFile? = null,
    val remoteEntry: RemoteTreeEntry? = null,
    val targetMode: String,
    val sizeDeltaBytes: Long,
    val included: Boolean = changeType != ChangeType.UNCHANGED,
) {
    val isExecutable: Boolean get() = targetMode == MODE_EXECUTABLE

    companion object {
        const val MODE_FILE = "100644"
        const val MODE_EXECUTABLE = "100755"
    }
}

data class DiffSummary(
    val added: Int,
    val modified: Int,
    val deleted: Int,
    val modeChanged: Int,
    val unchanged: Int,
    val totalSizeDeltaBytes: Long,
) {
    val totalActionable: Int get() = added + modified + deleted + modeChanged
}

data class TreeDiffResult(
    val items: List<FileDiffItem>,
    val summary: DiffSummary,
)

/**
 * Compares local staged files against a remote GitHub Git tree using Git blob SHA-1 hashes.
 * Preserves remote 100755 executable bits, enforces gradlew and shell-script executable rules,
 * supports explicit file deletions from the in-app editor, and guards protected paths during Sync + Prune.
 */
object TreeDiffEngine {

    fun computeDiff(
        localFiles: Map<String, StagedFile>,
        remoteEntries: List<RemoteTreeEntry>,
        options: DiffOptions = DiffOptions(),
        explicitDeletions: Set<String> = emptySet(),
    ): TreeDiffResult {
        val remoteBlobs = remoteEntries
            .filter { it.type == "blob" }
            .associateBy { it.path }

        val diffItems = mutableListOf<FileDiffItem>()
        val deletedPathsAdded = mutableSetOf<String>()

        // 1. Evaluate all local files against remote blobs
        for ((path, local) in localFiles) {
            val remote = remoteBlobs[path]
            val ruleExecutable = local.executable ||
                ZipArchiveImporter.matchesExecutableRule(path, options.executableRules)
            val preserveRemoteExecutable = remote?.mode == FileDiffItem.MODE_EXECUTABLE
            val targetMode = when {
                remote?.mode == "120000" && remote.sha == local.blobSha -> "120000"
                ruleExecutable || preserveRemoteExecutable -> FileDiffItem.MODE_EXECUTABLE
                else -> FileDiffItem.MODE_FILE
            }

            if (remote == null) {
                diffItems.add(
                    FileDiffItem(
                        path = path,
                        changeType = ChangeType.ADDED,
                        localFile = local,
                        remoteEntry = null,
                        targetMode = targetMode,
                        sizeDeltaBytes = local.sizeBytes.toLong(),
                        included = true,
                    )
                )
            } else if (remote.sha != local.blobSha) {
                val sizeDelta = remote.size?.let { local.sizeBytes.toLong() - it } ?: 0L
                diffItems.add(
                    FileDiffItem(
                        path = path,
                        changeType = ChangeType.MODIFIED,
                        localFile = local,
                        remoteEntry = remote,
                        targetMode = targetMode,
                        sizeDeltaBytes = sizeDelta,
                        included = true,
                    )
                )
            } else if (remote.mode != targetMode) {
                diffItems.add(
                    FileDiffItem(
                        path = path,
                        changeType = ChangeType.MODE_CHANGED,
                        localFile = local,
                        remoteEntry = remote,
                        targetMode = targetMode,
                        sizeDeltaBytes = 0L,
                        included = true,
                    )
                )
            } else {
                diffItems.add(
                    FileDiffItem(
                        path = path,
                        changeType = ChangeType.UNCHANGED,
                        localFile = local,
                        remoteEntry = remote,
                        targetMode = targetMode,
                        sizeDeltaBytes = 0L,
                        included = false,
                    )
                )
            }
        }

        // 2. Evaluate explicit user-requested file deletions (e.g. from the in-app file explorer)
        for (path in explicitDeletions.sorted()) {
            if (localFiles.containsKey(path)) continue
            val remote = remoteBlobs[path] ?: continue
            diffItems.add(
                FileDiffItem(
                    path = path,
                    changeType = ChangeType.DELETED,
                    localFile = null,
                    remoteEntry = remote,
                    targetMode = remote.mode,
                    sizeDeltaBytes = -(remote.size ?: 0L),
                    included = true,
                )
            )
            deletedPathsAdded.add(path)
        }

        // 3. Evaluate automatic pruning deletions only in SYNC_AND_PRUNE mode
        if (options.syncMode == SyncMode.SYNC_AND_PRUNE) {
            val normalizedManaged = options.managedFolders
                .map { it.trim().trim('/') }
                .filter { it.isNotEmpty() }

            for ((path, remote) in remoteBlobs) {
                if (localFiles.containsKey(path) || path in deletedPathsAdded) continue
                if (isProtected(path, options.protectedPaths)) continue

                val inManagedScope = normalizedManaged.isEmpty() ||
                    normalizedManaged.any { folder ->
                        path == folder || path.startsWith("$folder/")
                    }

                if (inManagedScope) {
                    diffItems.add(
                        FileDiffItem(
                            path = path,
                            changeType = ChangeType.DELETED,
                            localFile = null,
                            remoteEntry = remote,
                            targetMode = remote.mode,
                            sizeDeltaBytes = -(remote.size ?: 0L),
                            included = true,
                        )
                    )
                }
            }
        }

        val sorted = diffItems.sortedWith(
            compareBy<FileDiffItem> { changeSortOrder(it.changeType) }.thenBy { it.path }
        )

        var added = 0
        var modified = 0
        var deleted = 0
        var modeChanged = 0
        var unchanged = 0
        var totalDelta = 0L

        for (item in sorted) {
            when (item.changeType) {
                ChangeType.ADDED -> {
                    added++
                    totalDelta += item.sizeDeltaBytes
                }
                ChangeType.MODIFIED -> {
                    modified++
                    totalDelta += item.sizeDeltaBytes
                }
                ChangeType.DELETED -> {
                    deleted++
                    totalDelta += item.sizeDeltaBytes
                }
                ChangeType.MODE_CHANGED -> modeChanged++
                ChangeType.UNCHANGED -> unchanged++
            }
        }

        return TreeDiffResult(
            items = sorted,
            summary = DiffSummary(
                added = added,
                modified = modified,
                deleted = deleted,
                modeChanged = modeChanged,
                unchanged = unchanged,
                totalSizeDeltaBytes = totalDelta,
            ),
        )
    }

    fun isProtected(path: String, protectedPaths: List<String>): Boolean {
        val cleanPath = path.trimStart('/')
        return protectedPaths.any { rawRule ->
            val rule = rawRule.trim().trimStart('/')
            if (rule.isEmpty()) return@any false
            if (rule.endsWith("/")) {
                cleanPath.startsWith(rule)
            } else {
                cleanPath == rule || cleanPath.startsWith("$rule/")
            }
        }
    }

    private fun changeSortOrder(type: ChangeType): Int = when (type) {
        ChangeType.ADDED -> 0
        ChangeType.MODIFIED -> 1
        ChangeType.MODE_CHANGED -> 2
        ChangeType.DELETED -> 3
        ChangeType.UNCHANGED -> 4
    }
}
