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

// ── Host-Isolated Release Asset Uploads & Safe 302 Log/Artifact Downloads ──

class GitHubTransferClient(
    private val tokenProvider: () -> String?,
    httpClient: OkHttpClient = GitHubApiClient.defaultClient(),
    private val apiBaseUrlProvider: () -> String = { GitHubApiClient.BASE_URL },
) {
    internal val apiBaseUrl: String
        get() = GitHubApiClient.normalizeApiBaseUrl(apiBaseUrlProvider())

    internal fun releaseAssetUploadUrl(
        owner: String,
        repo: String,
        releaseId: Long,
        encodedName: String,
    ): String {
        val base = apiBaseUrl
        return if (base == GitHubApiClient.BASE_URL) {
            "https://uploads.github.com/repos/$owner/$repo/releases/$releaseId/assets?name=$encodedName"
        } else {
            val ghesHost = GitHubApiClient.webHostFromApiBaseUrl(base)
            "https://$ghesHost/api/uploads/repos/$owner/$repo/releases/$releaseId/assets?name=$encodedName"
        }
    }

    internal fun jobLogsUrl(owner: String, repo: String, jobId: Long): String =
        "$apiBaseUrl/repos/$owner/$repo/actions/jobs/$jobId/logs"

    internal fun artifactZipUrl(owner: String, repo: String, artifactId: Long): String =
        "$apiBaseUrl/repos/$owner/$repo/actions/artifacts/$artifactId/zip"

    private fun isAllowedAuthenticatedApiHost(host: String): Boolean {
        val base = apiBaseUrl
        val expectedHost = GitHubApiClient.extractHost(base)
        return host.equals(expectedHost, ignoreCase = true)
    }

    private fun isAllowedUploadHost(host: String): Boolean {
        val base = apiBaseUrl
        return if (base == GitHubApiClient.BASE_URL) {
            host.equals("uploads.github.com", ignoreCase = true)
        } else {
            val ghesHost = GitHubApiClient.webHostFromApiBaseUrl(base)
            host.equals(ghesHost, ignoreCase = true)
        }
    }

    private fun isAllowedSignedDownloadHost(host: String): Boolean {
        val lower = host.lowercase()
        val base = apiBaseUrl
        return if (base == GitHubApiClient.BASE_URL) {
            lower == "api.github.com" ||
                lower == "githubusercontent.com" ||
                lower.endsWith(".githubusercontent.com")
        } else {
            val ghesHost = GitHubApiClient.webHostFromApiBaseUrl(base).lowercase()
            lower == ghesHost || lower.endsWith(".$ghesHost")
        }
    }

    private val authenticatedApiClient = httpClient.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .addNetworkInterceptor { chain ->
            val u = chain.request().url
            if (!u.scheme.equals("https", true) || !isAllowedAuthenticatedApiHost(u.host)) {
                throw SecurityException("Blocked authenticated transfer to disallowed host: ${u.scheme}://${u.host}")
            }
            chain.proceed(chain.request())
        }
        .build()

    private val authenticatedUploadClient = httpClient.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .addNetworkInterceptor { chain ->
            val u = chain.request().url
            if (!u.scheme.equals("https", true) || !isAllowedUploadHost(u.host)) {
                throw SecurityException("Blocked authenticated upload to disallowed host: ${u.scheme}://${u.host}")
            }
            chain.proceed(chain.request())
        }
        .build()

    private val signedDownloadClient = httpClient.newBuilder()
        .addNetworkInterceptor { chain ->
            val u = chain.request().url
            if (!u.scheme.equals("https", true) || !isAllowedSignedDownloadHost(u.host)) {
                throw SecurityException("Blocked signed download outside active GitHub host: ${u.scheme}://${u.host}")
            }
            chain.proceed(chain.request())
        }
        .build()

    /**
     * Uploads a binary release asset to `uploads.github.com` (on github.com) or
     * `https://<ghes-host>/api/uploads/...` (on GHES).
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
        val url = releaseAssetUploadUrl(owner, repo, releaseId, encName)
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("Authorization", "Bearer $token")
            .header("User-Agent", "CommitShip/3.8.0 (Android; FOSS)")
            .post(bytes.toRequestBody(contentType.ifBlank { "application/octet-stream" }.toMediaType()))
            .build()
        authenticatedUploadClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Release asset upload failed (HTTP ${resp.code}): ${resp.body?.string().orEmpty().take(200)}")
            }
        }
    }

    /**
     * Downloads raw job logs (`GET /repos/{owner}/{repo}/actions/jobs/{jobId}/logs`).
     * Follows the 302 redirect WITHOUT sending Authorization, streaming up to [maxBytes].
     */
    suspend fun downloadRawJobLogs(
        owner: String,
        repo: String,
        jobId: Long,
        maxChars: Int = 40_000,
        maxBytes: Int = 10 * 1024 * 1024,
    ): String = withContext(Dispatchers.IO) {
        val bytes = downloadWithSafeRedirect(jobLogsUrl(owner, repo, jobId), maxBytes = maxBytes, label = "Job log")
        val text = String(bytes, Charsets.UTF_8)
        if (text.length > maxChars) text.takeLast(maxChars) else text
    }

    /**
     * Downloads an Actions artifact ZIP (`GET /repos/{owner}/{repo}/actions/artifacts/{id}/zip`)
     * without leaking Authorization on cross-origin redirect, streaming up to [maxBytes].
     */
    suspend fun downloadArtifactZip(
        owner: String,
        repo: String,
        artifactId: Long,
        maxBytes: Int = 25 * 1024 * 1024,
    ): ByteArray = withContext(Dispatchers.IO) {
        downloadWithSafeRedirect(artifactZipUrl(owner, repo, artifactId), maxBytes = maxBytes, label = "Artifact")
    }

    private fun downloadWithSafeRedirect(apiUrl: String, maxBytes: Int, label: String): ByteArray {
        val token = tokenProvider()?.trim().orEmpty()
        val firstReq = Request.Builder()
            .url(apiUrl)
            .header("Accept", "application/vnd.github+json")
            .header("Authorization", "Bearer $token")
            .header("User-Agent", "CommitShip/3.8.0 (Android; FOSS)")
            .get()
            .build()
        val redirectUrl = authenticatedApiClient.newCall(firstReq).execute().use { resp ->
            if (resp.isRedirect) {
                val loc = resp.header("Location") ?: throw IllegalStateException("Missing redirect Location header")
                if (!loc.startsWith("https://", ignoreCase = true)) {
                    throw SecurityException("Blocked non-HTTPS download redirect: $loc")
                }
                loc
            } else if (resp.isSuccessful) {
                return readResponseBodyBounded(resp.body, maxBytes = maxBytes, label = label)
            } else {
                throw IllegalStateException("Download failed (HTTP ${resp.code})")
            }
        }
        // Fetch signed redirect URL with ZERO Authorization header
        val signedReq = Request.Builder()
            .url(redirectUrl)
            .header("User-Agent", "CommitShip/3.8.0 (Android; FOSS)")
            .get()
            .build()
        signedDownloadClient.newCall(signedReq).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Signed download failed (HTTP ${resp.code})")
            return readResponseBodyBounded(resp.body, maxBytes = maxBytes, label = label)
        }
    }
}

/**
 * Streams an OkHttp [okhttp3.ResponseBody] incrementally up to [maxBytes], rejecting oversized
 * payloads upfront via `Content-Length` or mid-stream before heap exhaustion can occur.
 */
internal fun readResponseBodyBounded(
    body: okhttp3.ResponseBody?,
    maxBytes: Int,
    label: String = "Download",
): ByteArray {
    if (body == null) return ByteArray(0)
    return readStreamBounded(
        input = body.byteStream(),
        declaredContentLength = body.contentLength(),
        maxBytes = maxBytes,
        label = label,
    )
}

internal fun readStreamBounded(
    input: java.io.InputStream,
    declaredContentLength: Long = -1L,
    maxBytes: Int,
    label: String = "Download",
): ByteArray {
    require(maxBytes >= 0) { "maxBytes must be non-negative" }
    val limitLabel = if (maxBytes >= 1024 * 1024) {
        "${maxBytes / (1024 * 1024)} MB"
    } else {
        "$maxBytes bytes"
    }
    if (declaredContentLength > maxBytes.toLong()) {
        input.close()
        throw java.io.IOException("$label exceeds $limitLabel safety limit")
    }
    val initialCap = if (declaredContentLength in 1..maxBytes.toLong()) {
        declaredContentLength.toInt().coerceAtMost(64 * 1024)
    } else {
        8 * 1024
    }
    val out = java.io.ByteArrayOutputStream(initialCap)
    val buffer = ByteArray(8 * 1024)
    var total = 0
    input.use { stream ->
        while (true) {
            val read = stream.read(buffer)
            if (read == -1) break
            if (total + read > maxBytes) {
                throw java.io.IOException("$label exceeds $limitLabel safety limit")
            }
            out.write(buffer, 0, read)
            total += read
        }
    }
    return out.toByteArray()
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
