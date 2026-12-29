package io.commitship.app.data

import android.content.Context
import io.commitship.core.git.DiffOptions
import io.commitship.core.git.SyncMode
import io.commitship.core.git.ZipArchiveImporter
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class ThemePreference {
    SYSTEM,
    LIGHT,
    DARK,
}

@Serializable
data class RepoDefaults(
    val targetBranch: String = "main",
    val syncModeName: String = SyncMode.UPDATE_ONLY.name,
    val managedFolders: List<String> = listOf("app/src"),
    val protectedPaths: List<String> = DiffOptions.DEFAULT_PROTECTED_PATHS,
    val executableRules: List<String> = ZipArchiveImporter.DEFAULT_EXECUTABLE_RULES,
) {
    val syncMode: SyncMode
        get() = runCatching { SyncMode.valueOf(syncModeName) }.getOrDefault(SyncMode.UPDATE_ONLY)
}

class RepoPreferencesStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun getThemePreference(): ThemePreference {
        val raw = prefs.getString(KEY_THEME, ThemePreference.SYSTEM.name)
        return runCatching { ThemePreference.valueOf(raw ?: ThemePreference.SYSTEM.name) }
            .getOrDefault(ThemePreference.SYSTEM)
    }

    fun setThemePreference(pref: ThemePreference) {
        prefs.edit().putString(KEY_THEME, pref.name).apply()
    }

    fun getRepoDefaults(repoFullName: String, fallbackBranch: String = "main"): RepoDefaults {
        val raw = prefs.getString("$KEY_REPO_PREFIX$repoFullName", null)
        if (raw == null) {
            return RepoDefaults(targetBranch = fallbackBranch)
        }
        return runCatching { json.decodeFromString<RepoDefaults>(raw) }
            .getOrDefault(RepoDefaults(targetBranch = fallbackBranch))
    }

    fun saveRepoDefaults(repoFullName: String, defaults: RepoDefaults) {
        prefs.edit()
            .putString("$KEY_REPO_PREFIX$repoFullName", json.encodeToString(defaults))
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "commitship_repo_prefs"
        private const val KEY_THEME = "theme_pref"
        private const val KEY_REPO_PREFIX = "repo_defaults_"
    }
}
