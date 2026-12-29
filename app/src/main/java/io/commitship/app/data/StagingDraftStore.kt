package io.commitship.app.data

import android.content.Context
import io.commitship.app.ui.StagingOrigin
import io.commitship.core.git.StagedFile
import java.io.File
import java.security.MessageDigest
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class PersistedFileEntry(
    val path: String,
    val blobSha: String,
    val executable: Boolean,
    val storageName: String,
)

@Serializable
data class PersistedEditorDraft(
    val path: String,
    val content: String,
    val openedBaseSha: String? = null,
)

@Serializable
data class PersistedStagingManifest(
    val stagingOriginName: String = StagingOrigin.NONE.name,
    val sourceLabel: String? = null,
    val unwrappedFolderNote: String? = null,
    val skippedSensitivePaths: List<String> = emptyList(),
    val stagedBaseShas: Map<String, String?> = emptyMap(),
    val explicitDeletions: List<String> = emptyList(),
    val excludedPaths: List<String> = emptyList(),
    val openEditorTabs: List<String> = emptyList(),
    val files: List<PersistedFileEntry> = emptyList(),
)

data class RestoredStagingDraft(
    val stagingOrigin: StagingOrigin,
    val sourceLabel: String?,
    val unwrappedFolderNote: String?,
    val skippedSensitivePaths: List<String>,
    val stagedFiles: Map<String, StagedFile>,
    val stagedBaseShas: Map<String, String?>,
    val explicitDeletions: Set<String>,
    val excludedPaths: Set<String>,
    val openEditorTabs: List<String>,
)

/**
 * Persists staged files, base SHAs, exclusions, and unsaved editor drafts in app-private storage
 * so work survives Android background process death.
 */
class StagingDraftStore(context: Context) {

    private val rootDir = File(context.applicationContext.filesDir, "commitship_drafts")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun saveStagingDraft(
        repoFullName: String,
        branch: String,
        stagingOrigin: StagingOrigin,
        sourceLabel: String?,
        unwrappedFolderNote: String?,
        skippedSensitivePaths: List<String>,
        stagedFiles: Map<String, StagedFile>,
        stagedBaseShas: Map<String, String?>,
        explicitDeletions: Set<String>,
        excludedPaths: Set<String>,
        openEditorTabs: List<String>,
    ) {
        runCatching {
            val dir = workspaceDir(repoFullName, branch)
            if (stagedFiles.isEmpty() && explicitDeletions.isEmpty()) {
                File(dir, MANIFEST_FILE).delete()
                File(dir, BLOBS_DIR).deleteRecursively()
                return
            }
            val totalBytes = stagedFiles.values.sumOf { it.sizeBytes.toLong() }
            if (totalBytes > MAX_PERSISTED_BYTES) {
                return
            }
            val blobsDir = File(dir, BLOBS_DIR).apply {
                deleteRecursively()
                mkdirs()
            }
            val entries = mutableListOf<PersistedFileEntry>()
            stagedFiles.values.forEachIndexed { idx, file ->
                val storageName = "blob_${idx}.bin"
                File(blobsDir, storageName).writeBytes(file.content)
                entries.add(
                    PersistedFileEntry(
                        path = file.path,
                        blobSha = file.blobSha,
                        executable = file.executable,
                        storageName = storageName,
                    )
                )
            }
            val manifest = PersistedStagingManifest(
                stagingOriginName = stagingOrigin.name,
                sourceLabel = sourceLabel,
                unwrappedFolderNote = unwrappedFolderNote,
                skippedSensitivePaths = skippedSensitivePaths,
                stagedBaseShas = stagedBaseShas,
                explicitDeletions = explicitDeletions.toList(),
                excludedPaths = excludedPaths.toList(),
                openEditorTabs = openEditorTabs,
                files = entries,
            )
            dir.mkdirs()
            File(dir, MANIFEST_FILE).writeText(json.encodeToString(manifest), Charsets.UTF_8)
        }
    }

    fun loadStagingDraft(repoFullName: String, branch: String): RestoredStagingDraft? {
        return runCatching {
            val dir = workspaceDir(repoFullName, branch)
            val manifestFile = File(dir, MANIFEST_FILE)
            if (!manifestFile.exists()) return null
            val manifest = json.decodeFromString<PersistedStagingManifest>(
                manifestFile.readText(Charsets.UTF_8)
            )
            val blobsDir = File(dir, BLOBS_DIR)
            val restoredFiles = linkedMapOf<String, StagedFile>()
            for (entry in manifest.files) {
                val blobFile = File(blobsDir, entry.storageName)
                if (!blobFile.exists()) continue
                restoredFiles[entry.path] = StagedFile(
                    path = entry.path,
                    content = blobFile.readBytes(),
                    blobSha = entry.blobSha,
                    executable = entry.executable,
                )
            }
            if (restoredFiles.isEmpty() && manifest.explicitDeletions.isEmpty()) return null
            val origin = runCatching { StagingOrigin.valueOf(manifest.stagingOriginName) }
                .getOrDefault(StagingOrigin.PARTIAL_FILES_OR_EDITOR)
            RestoredStagingDraft(
                stagingOrigin = origin,
                sourceLabel = manifest.sourceLabel,
                unwrappedFolderNote = manifest.unwrappedFolderNote,
                skippedSensitivePaths = manifest.skippedSensitivePaths,
                stagedFiles = restoredFiles,
                stagedBaseShas = manifest.stagedBaseShas,
                explicitDeletions = manifest.explicitDeletions.toSet(),
                excludedPaths = manifest.excludedPaths.toSet(),
                openEditorTabs = manifest.openEditorTabs,
            )
        }.getOrNull()
    }

    fun saveEditorDraft(repoFullName: String, branch: String, draft: PersistedEditorDraft?) {
        runCatching {
            val dir = workspaceDir(repoFullName, branch)
            val draftFile = File(dir, EDITOR_DRAFT_FILE)
            if (draft == null) {
                draftFile.delete()
                return
            }
            dir.mkdirs()
            draftFile.writeText(json.encodeToString(draft), Charsets.UTF_8)
        }
    }

    fun loadEditorDraft(repoFullName: String, branch: String, path: String): PersistedEditorDraft? {
        return runCatching {
            val draftFile = File(workspaceDir(repoFullName, branch), EDITOR_DRAFT_FILE)
            if (!draftFile.exists()) return null
            val draft = json.decodeFromString<PersistedEditorDraft>(
                draftFile.readText(Charsets.UTF_8)
            )
            draft.takeIf { it.path == path }
        }.getOrNull()
    }

    fun clearWorkspaceDraft(repoFullName: String, branch: String) {
        runCatching {
            workspaceDir(repoFullName, branch).deleteRecursively()
        }
    }

    fun clearAllDrafts() {
        runCatching {
            rootDir.deleteRecursively()
        }
    }

    private fun workspaceDir(repoFullName: String, branch: String): File {
        val key = sha256Hex("$repoFullName::$branch")
        return File(rootDir, key)
    }

    private fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val MANIFEST_FILE = "manifest.json"
        private const val EDITOR_DRAFT_FILE = "editor_draft.json"
        private const val BLOBS_DIR = "blobs"
        private const val MAX_PERSISTED_BYTES = 40L * 1024L * 1024L
    }
}
