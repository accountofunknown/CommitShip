package io.commitship.app.data

import android.content.Context
import io.commitship.app.ui.StagingOrigin
import io.commitship.core.git.GitBlobHasher
import io.commitship.core.git.StagedFile
import java.io.File
import java.security.MessageDigest
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class DraftSaveResult {
    SAVED,
    CLEARED,
    SKIPPED_TOO_LARGE,
    FAILED,
}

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
 *
 * Blobs are content-addressed by Git blob SHA-1 (`<sha>.bin`) and hash-verified on restore so an
 * interrupted write can never mix up one file's content under another file's path.
 */
class StagingDraftStore(context: Context) {

    private val rootDir = File(context.applicationContext.filesDir, "commitship_drafts")
    private val ioLock = Any()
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
    ): DraftSaveResult = synchronized(ioLock) {
        runCatching {
            val dir = workspaceDir(repoFullName, branch)
            if (stagedFiles.isEmpty() && explicitDeletions.isEmpty()) {
                File(dir, MANIFEST_FILE).delete()
                File(dir, BLOBS_DIR).deleteRecursively()
                return@runCatching DraftSaveResult.CLEARED
            }
            val totalBytes = stagedFiles.values.sumOf { it.sizeBytes.toLong() }
            if (totalBytes > MAX_PERSISTED_BYTES) {
                // Remove any older smaller draft so a stale snapshot is never restored later
                File(dir, MANIFEST_FILE).delete()
                File(dir, BLOBS_DIR).deleteRecursively()
                return@runCatching DraftSaveResult.SKIPPED_TOO_LARGE
            }

            dir.mkdirs()
            val liveBlobsDir = File(dir, BLOBS_DIR).apply { mkdirs() }
            val entries = mutableListOf<PersistedFileEntry>()
            val referencedNames = mutableSetOf<String>()

            // 1. Write content-addressed blobs first (existing matching SHA files stay intact)
            stagedFiles.values.forEach { file ->
                val storageName = "${file.blobSha}.bin"
                referencedNames.add(storageName)
                val targetBlob = File(liveBlobsDir, storageName)
                if (!targetBlob.exists() || targetBlob.length() != file.content.size.toLong()) {
                    val tempBlob = File(liveBlobsDir, "$storageName.tmp")
                    tempBlob.writeBytes(file.content)
                    if (!tempBlob.renameTo(targetBlob)) {
                        targetBlob.writeBytes(file.content)
                        tempBlob.delete()
                    }
                }
                entries.add(
                    PersistedFileEntry(
                        path = file.path,
                        blobSha = file.blobSha,
                        executable = file.executable,
                        storageName = storageName,
                    )
                )
            }

            // 2. Atomically publish manifest referencing only the written content-addressed blobs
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
            val encodedManifest = json.encodeToString(manifest)
            val tempManifest = File(dir, "${MANIFEST_FILE}.tmp")
            tempManifest.writeText(encodedManifest, Charsets.UTF_8)
            val liveManifest = File(dir, MANIFEST_FILE)
            if (!tempManifest.renameTo(liveManifest)) {
                liveManifest.writeText(encodedManifest, Charsets.UTF_8)
                tempManifest.delete()
            }

            // 3. Garbage-collect unreferenced blobs only AFTER manifest swap succeeds
            liveBlobsDir.listFiles()?.forEach { candidate ->
                if (candidate.name !in referencedNames) {
                    candidate.delete()
                }
            }
            DraftSaveResult.SAVED
        }.getOrDefault(DraftSaveResult.FAILED)
    }

    fun loadStagingDraft(repoFullName: String, branch: String): RestoredStagingDraft? = synchronized(ioLock) {
        runCatching {
            val dir = workspaceDir(repoFullName, branch)
            val manifestFile = File(dir, MANIFEST_FILE)
            if (!manifestFile.exists()) return@runCatching null
            val manifest = json.decodeFromString<PersistedStagingManifest>(
                manifestFile.readText(Charsets.UTF_8)
            )
            val blobsDir = File(dir, BLOBS_DIR)
            val restoredFiles = linkedMapOf<String, StagedFile>()
            for (entry in manifest.files) {
                if (!SHA1_HEX_REGEX.matches(entry.blobSha) || entry.storageName != "${entry.blobSha}.bin") {
                    continue
                }
                val blobFile = File(blobsDir, entry.storageName)
                if (!blobFile.exists()) continue
                val bytes = blobFile.readBytes()
                // Strict integrity check: reject any blob whose Git SHA-1 does not match the manifest
                if (GitBlobHasher.sha1(bytes) != entry.blobSha) continue
                restoredFiles[entry.path] = StagedFile(
                    path = entry.path,
                    content = bytes,
                    blobSha = entry.blobSha,
                    executable = entry.executable,
                )
            }
            if (restoredFiles.isEmpty() && manifest.explicitDeletions.isEmpty()) return@runCatching null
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

    fun saveEditorDraft(repoFullName: String, branch: String, draft: PersistedEditorDraft?) = synchronized(ioLock) {
        runCatching {
            val dir = workspaceDir(repoFullName, branch)
            val draftFile = File(dir, EDITOR_DRAFT_FILE)
            if (draft == null) {
                draftFile.delete()
                return@runCatching
            }
            dir.mkdirs()
            val encodedDraft = json.encodeToString(draft)
            val tempDraft = File(dir, "${EDITOR_DRAFT_FILE}.tmp")
            tempDraft.writeText(encodedDraft, Charsets.UTF_8)
            if (!tempDraft.renameTo(draftFile)) {
                draftFile.writeText(encodedDraft, Charsets.UTF_8)
                tempDraft.delete()
            }
        }
    }

    fun loadEditorDraft(repoFullName: String, branch: String, path: String): PersistedEditorDraft? = synchronized(ioLock) {
        runCatching {
            val draftFile = File(workspaceDir(repoFullName, branch), EDITOR_DRAFT_FILE)
            if (!draftFile.exists()) return@runCatching null
            val draft = json.decodeFromString<PersistedEditorDraft>(
                draftFile.readText(Charsets.UTF_8)
            )
            draft.takeIf { it.path == path }
        }.getOrNull()
    }

    fun clearWorkspaceDraft(repoFullName: String, branch: String) = synchronized(ioLock) {
        runCatching {
            workspaceDir(repoFullName, branch).deleteRecursively()
        }
    }

    fun clearAllDrafts() = synchronized(ioLock) {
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
        private val SHA1_HEX_REGEX = Regex("^[0-9a-f]{40}$")
    }
}
