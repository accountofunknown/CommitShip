package io.commitship.app.ui

import android.net.Uri
import io.commitship.app.data.RepoDefaults
import io.commitship.app.data.SafetyGuardPreferences
import io.commitship.app.data.ThemePreference
import io.commitship.core.git.FileDiffItem
import io.commitship.core.git.RemoteTreeEntry
import io.commitship.core.git.StagedFile
import io.commitship.core.git.TreeDiffResult
import io.commitship.core.git.UnifiedDiffResult
import io.commitship.core.github.AtomicCommitOutcome
import io.commitship.core.github.CommitListItem
import io.commitship.core.github.CommitStage
import io.commitship.core.github.GitHubBranch
import io.commitship.core.github.GitHubRelease
import io.commitship.core.github.GitHubRepo
import io.commitship.core.github.GitHubUser
import io.commitship.core.github.RepoTagItem
import io.commitship.core.github.WorkflowRun

enum class StagingOrigin {
    NONE,
    FULL_ZIP_IMPORT,
    PARTIAL_FILES_OR_EDITOR,
}

enum class AppTab {
    REPOS,
    EDITOR,
    STAGE_DIFF,
    EXPLORE,
    HUB,
    RELEASES_CI,
}

data class PendingSingleFile(
    val uri: Uri,
    val displayName: String,
    val targetRepoPath: String,
)

data class PendingZipUnwrap(
    val uri: Uri,
    val fileName: String,
    val candidateFolder: String,
    val samplePaths: List<String>,
)

data class EditorSessionState(
    val path: String,
    val originalContent: String = "",
    val draftContent: String? = null,
    val openedBaseSha: String? = null,
    val loading: Boolean = false,
    val isBinary: Boolean = false,
    val binaryBytes: ByteArray? = null,
    val error: String? = null,
) {
    val effectiveContent: String get() = draftContent ?: originalContent
    val hasUnsavedChanges: Boolean get() = draftContent != null && draftContent != originalContent
}

data class DiffViewerState(
    val item: FileDiffItem,
    val loading: Boolean = false,
    val result: UnifiedDiffResult? = null,
    val error: String? = null,
)

data class CommitSheetState(
    val visible: Boolean = false,
    val running: Boolean = false,
    val stage: CommitStage? = null,
    val outcome: AtomicCommitOutcome? = null,
    val error: String? = null,
)

data class CommitShipUiState(
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val safetyGuards: SafetyGuardPreferences = SafetyGuardPreferences(),
    val activeTab: AppTab = AppTab.REPOS,
    val showSettingsAuth: Boolean = false,
    val hasToken: Boolean = false,
    val currentUser: GitHubUser? = null,
    val authLoading: Boolean = false,
    val authError: String? = null,
    // Repos tab
    val repos: List<GitHubRepo> = emptyList(),
    val reposLoading: Boolean = false,
    val repoSearchQuery: String = "",
    val latestCiByRepo: Map<String, WorkflowRun?> = emptyMap(),
    // Active workspace
    val selectedRepo: GitHubRepo? = null,
    val branches: List<GitHubBranch> = emptyList(),
    val selectedBranch: String = "main",
    val baseCommitSha: String? = null,
    val baseTreeSha: String? = null,
    val remoteTree: List<RemoteTreeEntry> = emptyList(),
    val remoteTreeTruncated: Boolean = false,
    val workspaceLoading: Boolean = false,
    val repoDefaults: RepoDefaults = RepoDefaults(),
    // Staged files & diff
    val sourceLabel: String? = null,
    val unwrappedFolderNote: String? = null,
    val skippedSensitivePaths: List<String> = emptyList(),
    val secretContentFindings: Map<String, String> = emptyMap(),
    val stagingOrigin: StagingOrigin = StagingOrigin.NONE,
    val pruneArmedForZip: Boolean = false,
    val stagedFiles: Map<String, StagedFile> = emptyMap(),
    val stagedBaseShas: Map<String, String?> = emptyMap(),
    val stalePaths: Set<String> = emptySet(),
    val explicitDeletions: Set<String> = emptySet(),
    val excludedPaths: Set<String> = emptySet(),
    val editorSession: EditorSessionState? = null,
    val openEditorTabs: List<String> = emptyList(),
    val recentFiles: List<String> = emptyList(),
    val zenMode: Boolean = false,
    val diffResult: TreeDiffResult? = null,
    val pendingSingleFiles: List<PendingSingleFile> = emptyList(),
    val pendingZipUnwrap: PendingZipUnwrap? = null,
    val diffViewer: DiffViewerState? = null,
    // Commit sheet
    val commitSheet: CommitSheetState = CommitSheetState(),
    // Releases & CI tab
    val commits: List<CommitListItem> = emptyList(),
    val tags: List<RepoTagItem> = emptyList(),
    val releases: List<GitHubRelease> = emptyList(),
    val workflowRuns: List<WorkflowRun> = emptyList(),
    val releasesLoading: Boolean = false,
    // Global banner
    val snackbarMessage: String? = null,
)
