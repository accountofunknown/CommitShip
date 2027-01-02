package io.commitship.app.os

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class QueuedOfflineDraft(
    val id: String,
    val kind: String, // "commit", "issue_comment", "pr_review"
    val targetRepo: String,
    val title: String,
    val body: String,
    val createdAtMs: Long,
)

/**
 * Local offline cache & queued drafts store (Stitch Screen #14).
 */
class OfflineDraftStore(context: Context) {
    private val prefs = context.getSharedPreferences("commitship_offline_drafts", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun listDrafts(): List<QueuedOfflineDraft> {
        val raw = prefs.getString(KEY_DRAFTS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<QueuedOfflineDraft>>(raw) }.getOrDefault(emptyList())
    }

    fun enqueueDraft(draft: QueuedOfflineDraft): List<QueuedOfflineDraft> {
        val updated = listDrafts().filterNot { it.id == draft.id } + draft
        save(updated)
        return updated
    }

    fun removeDraft(id: String): List<QueuedOfflineDraft> {
        val updated = listDrafts().filterNot { it.id == id }
        save(updated)
        return updated
    }

    fun clearAll() {
        prefs.edit().remove(KEY_DRAFTS).apply()
    }

    fun approxCacheSizeKb(): Int {
        val bytes = prefs.getString(KEY_DRAFTS, "").orEmpty().toByteArray().size
        return maxOf(1, (bytes + 1023) / 1024)
    }

    private fun save(drafts: List<QueuedOfflineDraft>) {
        prefs.edit().putString(KEY_DRAFTS, json.encodeToString(drafts)).apply()
    }

    companion object {
        private const val KEY_DRAFTS = "queued_drafts_v1"
    }
}
