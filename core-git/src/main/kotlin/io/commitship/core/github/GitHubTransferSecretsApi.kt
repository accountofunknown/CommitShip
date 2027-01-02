package io.commitship.core.github

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayInputStream
import java.net.URLEncoder
import java.util.zip.ZipInputStream

@Serializable
data class ActionsSecretItem(
    val name: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
)

@Serializable
data class ActionsSecretsResponse(
    @SerialName("total_count") val totalCount: Int = 0,
    val secrets: List<ActionsSecretItem> = emptyList(),
)

@Serializable
data class ActionsPublicKeyResponse(
    @SerialName("key_id") val keyId: String = "",
    val key: String = "",
)

data class ArtifactZipEntrySummary(
    val name: String,
    val sizeBytes: Long,
)

// ── Actions Secrets (GET / PUT with SealedBoxCrypto / DELETE) ───────────────

suspend fun GitHubExtendedApi.listActionsSecrets(owner: String, repo: String): List<ActionsSecretItem> =
    runCatching {
        api.getJson<ActionsSecretsResponse>("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/actions/secrets?per_page=50").secrets
    }.getOrDefault(emptyList())

suspend fun GitHubExtendedApi.getActionsSecretsPublicKey(owner: String, repo: String): ActionsPublicKeyResponse =
    api.getJson("$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/actions/secrets/public-key")

suspend fun GitHubExtendedApi.putActionsSecret(
    owner: String,
    repo: String,
    secretName: String,
    plainValue: String,
) {
    val cleanName = secretName.trim().uppercase()
    require(cleanName.isNotBlank()) { "Secret name cannot be blank" }
    val pub = getActionsSecretsPublicKey(owner, repo)
    val encrypted = SealedBoxCrypto.sealToBase64(plainValue.toByteArray(Charsets.UTF_8), pub.key)
    val payload = buildJsonObject {
        put("encrypted_value", encrypted)
        put("key_id", pub.keyId)
    }.toString()
    api.sendNoContent("PUT", "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/actions/secrets/${api.enc(cleanName)}", payload)
}

suspend fun GitHubExtendedApi.deleteActionsSecret(owner: String, repo: String, secretName: String) {
    api.sendNoContent("DELETE", "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/actions/secrets/${api.enc(secretName.trim())}")
}

// ── Release Asset Binary Upload (uploads.github.com) & Safe 302 Downloads (*.githubusercontent.com) ──

class GitHubTransferClient(
    private val tokenProvider: () -> String?,
    httpClient: OkHttpClient = GitHubApiClient.defaultClient(),
) {
    private val noRedirectClient = httpClient.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val rawClient = httpClient.newBuilder()
        .addNetworkInterceptor { chain ->
            val u = chain.request().url
            val host = u.host.lowercase()
            val allowed = u.scheme.equals("https", true) && (
                host == "uploads.github.com" ||
                    host == "api.github.com" ||
                    host == "githubusercontent.com" ||
                    host.endsWith(".githubusercontent.com")
                )
            if (!allowed) {
                throw SecurityException("Blocked transfer outside GitHub domains: ${u.scheme}://${u.host}")
            }
            chain.proceed(chain.request())
        }
        .build()

    /**
     * Uploads a binary release asset to `https://uploads.github.com/repos/{owner}/{repo}/releases/{id}/assets`.
     */
    suspend fun uploadReleaseAsset(
        owner: String,
        repo: String,
        releaseId: Long,
        fileName: String,
        contentType: String,
        bytes: ByteArray,
    ) = withContext(Dispatchers.IO) {
        val token = tokenProvider()?.trim().orEmpty()
        val encName = URLEncoder.encode(fileName, "UTF-8").replace("+", "%20")
        val url = "https://uploads.github.com/repos/$owner/$repo/releases/$releaseId/assets?name=$encName"
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("Authorization", "Bearer $token")
            .header("User-Agent", "CommitShip/3.6.0 (Android; FOSS)")
            .post(bytes.toRequestBody(contentType.ifBlank { "application/octet-stream" }.toMediaType()))
            .build()
        rawClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Release asset upload failed (HTTP ${resp.code}): ${resp.body?.string().orEmpty().take(200)}")
            }
        }
    }

    /**
     * Downloads raw job logs (`GET /repos/{owner}/{repo}/actions/jobs/{jobId}/logs`).
     * Follows the 302 redirect to signed `*.githubusercontent.com` WITHOUT sending Authorization.
     */
    suspend fun downloadRawJobLogs(
        owner: String,
        repo: String,
        jobId: Long,
        maxChars: Int = 40_000,
    ): String = withContext(Dispatchers.IO) {
        val bytes = downloadWithSafeRedirect("https://api.github.com/repos/$owner/$repo/actions/jobs/$jobId/logs")
        val text = String(bytes, Charsets.UTF_8)
        if (text.length > maxChars) text.takeLast(maxChars) else text
    }

    /**
     * Downloads an Actions artifact ZIP (`GET /repos/{owner}/{repo}/actions/artifacts/{id}/zip`)
     * without leaking Authorization on cross-origin redirect.
     */
    suspend fun downloadArtifactZip(
        owner: String,
        repo: String,
        artifactId: Long,
    ): ByteArray = withContext(Dispatchers.IO) {
        downloadWithSafeRedirect("https://api.github.com/repos/$owner/$repo/actions/artifacts/$artifactId/zip")
    }

    private fun downloadWithSafeRedirect(apiUrl: String): ByteArray {
        val token = tokenProvider()?.trim().orEmpty()
        val firstReq = Request.Builder()
            .url(apiUrl)
            .header("Accept", "application/vnd.github+json")
            .header("Authorization", "Bearer $token")
            .header("User-Agent", "CommitShip/3.6.0 (Android; FOSS)")
            .get()
            .build()
        val redirectUrl = noRedirectClient.newCall(firstReq).execute().use { resp ->
            if (resp.isRedirect) {
                resp.header("Location") ?: throw IllegalStateException("Missing redirect Location header")
            } else if (resp.isSuccessful) {
                return resp.body?.bytes() ?: ByteArray(0)
            } else {
                throw IllegalStateException("Download failed (HTTP ${resp.code})")
            }
        }
        // Fetch signed redirect URL with ZERO Authorization header
        val signedReq = Request.Builder()
            .url(redirectUrl)
            .header("User-Agent", "CommitShip/3.6.0 (Android; FOSS)")
            .get()
            .build()
        rawClient.newCall(signedReq).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Signed download failed (HTTP ${resp.code})")
            return resp.body?.bytes() ?: ByteArray(0)
        }
    }
}

/**
 * Pure helper to inspect entries inside a downloaded Actions artifact ZIP.
 */
fun summarizeZipEntries(zipBytes: ByteArray): List<ArtifactZipEntrySummary> {
    val entries = mutableListOf<ArtifactZipEntrySummary>()
    ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
        while (true) {
            val e = zis.nextEntry ?: break
            if (!e.isDirectory) {
                val sz = if (e.size >= 0) e.size else zis.readBytes().size.toLong()
                entries += ArtifactZipEntrySummary(name = e.name, sizeBytes = sz)
            }
            zis.closeEntry()
        }
    }
    return entries
}
