package io.commitship.core.github

import io.commitship.core.git.RemoteTreeEntry
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionSpec
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.RequestBody.Companion.toRequestBody
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString

class GitHubApiException(
    val statusCode: Int,
    override val message: String,
) : IOException("GitHub API error ($statusCode): $message")

data class RemoteTreeSnapshot(
    val entries: List<RemoteTreeEntry>,
    val truncated: Boolean,
)

interface GitHubDataGateway {
    suspend fun getBranchHeadSha(owner: String, repo: String, branch: String): String
    suspend fun getCommitTreeSha(owner: String, repo: String, commitSha: String): String
    suspend fun getRecursiveTree(owner: String, repo: String, treeSha: String): RemoteTreeSnapshot
    suspend fun getBlobContent(owner: String, repo: String, blobSha: String): ByteArray
    suspend fun createBlob(owner: String, repo: String, content: ByteArray): String
    suspend fun createTree(
        owner: String,
        repo: String,
        baseTreeSha: String,
        entries: List<CreateTreeEntryDto>,
    ): String
    suspend fun createCommit(
        owner: String,
        repo: String,
        message: String,
        treeSha: String,
        parentSha: String,
    ): CreateCommitResponse
    suspend fun updateBranchRef(
        owner: String,
        repo: String,
        branch: String,
        commitSha: String,
        force: Boolean = false,
    )
    suspend fun createBranchRef(
        owner: String,
        repo: String,
        newBranch: String,
        commitSha: String,
    )
    suspend fun createPullRequest(
        owner: String,
        repo: String,
        title: String,
        body: String,
        head: String,
        base: String,
    ): PullRequestResponse
}

/**
 * Strict TLS-only GitHub API client restricted exclusively to `https://api.github.com`.
 * Zero analytics, zero third-party hosts, zero plaintext token logging.
 */
class GitHubApiClient(
    private val tokenProvider: () -> String?,
    httpClient: OkHttpClient = defaultClient(),
    private val apiBaseUrlProvider: () -> String = { BASE_URL },
) : GitHubDataGateway {

    internal val apiBaseUrl: String
        get() = normalizeApiBaseUrl(apiBaseUrlProvider())

    internal val graphqlUrl: String
        get() = toGraphqlUrl(apiBaseUrl)

    fun activeApiBaseUrl(): String = apiBaseUrl

    fun activeWebHost(): String = webHostFromApiBaseUrl(apiBaseUrl)

    private val client: OkHttpClient = httpClient.newBuilder()
        .addInterceptor { chain ->
            val req = chain.request()
            val expectedHost = extractHost(apiBaseUrl)
            validateAllowedEndpoint(req.url.scheme, req.url.host, expectedHost)
            val token = tokenProvider()?.trim().orEmpty()
            val builder = req.newBuilder()
                .header("X-GitHub-Api-Version", API_VERSION)
                .header("User-Agent", USER_AGENT)
            if (req.header("Accept").isNullOrBlank()) {
                builder.header("Accept", "application/vnd.github+json")
            }
            if (token.isNotEmpty()) {
                builder.header("Authorization", "Bearer $token")
            }
            chain.proceed(builder.build())
        }
        .addNetworkInterceptor { chain ->
            val netReq = chain.request()
            val expectedHost = extractHost(apiBaseUrl)
            validateAllowedEndpoint(netReq.url.scheme, netReq.url.host, expectedHost)
            chain.proceed(netReq)
        }
        .build()

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = true
    }

    suspend fun getAuthenticatedUser(): GitHubUser =
        getJson("$apiBaseUrl/user")

    suspend fun listRepos(page: Int = 1, perPage: Int = 100): List<GitHubRepo> =
        getJson("$apiBaseUrl/user/repos?sort=updated&direction=desc&affiliation=owner,collaborator,organization_member&per_page=$perPage&page=$page")

    suspend fun listAllRepos(maxPages: Int = 5, perPage: Int = 100): List<GitHubRepo> {
        val all = mutableListOf<GitHubRepo>()
        for (page in 1..maxPages) {
            val batch = listRepos(page = page, perPage = perPage)
            all.addAll(batch)
            if (batch.size < perPage) break
        }
        return all
    }

    suspend fun listBranches(owner: String, repo: String, page: Int = 1, perPage: Int = 100): List<GitHubBranch> =
        getJson("$apiBaseUrl/repos/${enc(owner)}/${enc(repo)}/branches?per_page=$perPage&page=$page")

    suspend fun listAllBranches(owner: String, repo: String, maxPages: Int = 5, perPage: Int = 100): List<GitHubBranch> {
        val all = mutableListOf<GitHubBranch>()
        for (page in 1..maxPages) {
            val batch = listBranches(owner = owner, repo = repo, page = page, perPage = perPage)
            all.addAll(batch)
            if (batch.size < perPage) break
        }
        return all
    }

    override suspend fun getBranchHeadSha(owner: String, repo: String, branch: String): String {
        val ref = getJson<GitRefResponse>(
            "$apiBaseUrl/repos/${enc(owner)}/${enc(repo)}/git/ref/heads/${encPath(branch)}"
        )
        return ref.gitObject.sha
    }

    override suspend fun getCommitTreeSha(owner: String, repo: String, commitSha: String): String {
        val commit = getJson<GitCommitDetailResponse>(
            "$apiBaseUrl/repos/${enc(owner)}/${enc(repo)}/git/commits/${enc(commitSha)}"
        )
        return commit.tree.sha
    }

    override suspend fun getRecursiveTree(
        owner: String,
        repo: String,
        treeSha: String,
    ): RemoteTreeSnapshot {
        val response = getJson<GitTreeResponse>(
            "$apiBaseUrl/repos/${enc(owner)}/${enc(repo)}/git/trees/${enc(treeSha)}?recursive=1"
        )
        return RemoteTreeSnapshot(
            entries = response.tree.map {
                RemoteTreeEntry(
                    path = it.path,
                    mode = it.mode,
                    type = it.type,
                    sha = it.sha,
                    size = it.size,
                )
            },
            truncated = response.truncated,
        )
    }

    override suspend fun getBlobContent(owner: String, repo: String, blobSha: String): ByteArray {
        val blob = getJson<GitBlobResponse>(
            "$apiBaseUrl/repos/${enc(owner)}/${enc(repo)}/git/blobs/${enc(blobSha)}"
        )
        return decodeGitBlobContent(blob)
    }

    override suspend fun createBlob(owner: String, repo: String, content: ByteArray): String {
        val encoded = content.toByteString().base64()
        val res = postJson<CreateBlobRequest, CreateBlobResponse>(
            url = "$apiBaseUrl/repos/${enc(owner)}/${enc(repo)}/git/blobs",
            payload = CreateBlobRequest(content = encoded, encoding = "base64"),
        )
        return res.sha
    }

    override suspend fun createTree(
        owner: String,
        repo: String,
        baseTreeSha: String,
        entries: List<CreateTreeEntryDto>,
    ): String {
        val res = postJson<CreateTreeRequest, CreateTreeResponse>(
            url = "$apiBaseUrl/repos/${enc(owner)}/${enc(repo)}/git/trees",
            payload = CreateTreeRequest(baseTree = baseTreeSha, tree = entries),
        )
        return res.sha
    }

    override suspend fun createCommit(
        owner: String,
        repo: String,
        message: String,
        treeSha: String,
        parentSha: String,
    ): CreateCommitResponse = postJson(
        url = "$apiBaseUrl/repos/${enc(owner)}/${enc(repo)}/git/commits",
        payload = CreateCommitRequest(
            message = message,
            tree = treeSha,
            parents = listOf(parentSha),
        ),
    )

    override suspend fun updateBranchRef(
        owner: String,
        repo: String,
        branch: String,
        commitSha: String,
        force: Boolean,
    ) {
        patchJson<UpdateRefRequest, GitRefResponse>(
            url = "$apiBaseUrl/repos/${enc(owner)}/${enc(repo)}/git/refs/heads/${encPath(branch)}",
            payload = UpdateRefRequest(sha = commitSha, force = force),
        )
    }

    override suspend fun createBranchRef(
        owner: String,
        repo: String,
        newBranch: String,
        commitSha: String,
    ) {
        postJson<CreateRefRequest, GitRefResponse>(
            url = "$apiBaseUrl/repos/${enc(owner)}/${enc(repo)}/git/refs",
            payload = CreateRefRequest(ref = "refs/heads/$newBranch", sha = commitSha),
        )
    }

    override suspend fun createPullRequest(
        owner: String,
        repo: String,
        title: String,
        body: String,
        head: String,
        base: String,
    ): PullRequestResponse = postJson(
        url = "$apiBaseUrl/repos/${enc(owner)}/${enc(repo)}/pulls",
        payload = CreatePullRequestRequest(title = title, body = body, head = head, base = base),
    )

    suspend fun listCommits(
        owner: String,
        repo: String,
        branch: String,
        perPage: Int = 20,
    ): List<CommitListItem> = getJson(
        "$apiBaseUrl/repos/${enc(owner)}/${enc(repo)}/commits?sha=${enc(branch)}&per_page=$perPage"
    )

    suspend fun listTags(owner: String, repo: String, perPage: Int = 30): List<RepoTagItem> =
        getJson("$apiBaseUrl/repos/${enc(owner)}/${enc(repo)}/tags?per_page=$perPage")

    /**
     * Creates an annotated Git tag object and refs/tags/<tagName>. If GitHub rejects annotated
     * tagger metadata (e.g. 422 on accounts with private email), falls back cleanly to a
     * lightweight tag ref pointing directly to [targetCommitSha].
     */
    suspend fun createAnnotatedTagAndRef(
        owner: String,
        repo: String,
        tagName: String,
        message: String,
        targetCommitSha: String,
    ): String {
        val tagTargetSha = try {
            postJson<CreateTagObjectRequest, CreateTagObjectResponse>(
                url = "$apiBaseUrl/repos/${enc(owner)}/${enc(repo)}/git/tags",
                payload = CreateTagObjectRequest(
                    tag = tagName,
                    message = message.ifBlank { tagName },
                    objectSha = targetCommitSha,
                ),
            ).sha
        } catch (e: GitHubApiException) {
            if (e.statusCode == 422) targetCommitSha else throw e
        }

        postJson<CreateRefRequest, GitRefResponse>(
            url = "$apiBaseUrl/repos/${enc(owner)}/${enc(repo)}/git/refs",
            payload = CreateRefRequest(ref = "refs/tags/$tagName", sha = tagTargetSha),
        )
        return tagTargetSha
    }

    suspend fun listReleases(owner: String, repo: String, perPage: Int = 20): List<GitHubRelease> =
        getJson("$apiBaseUrl/repos/${enc(owner)}/${enc(repo)}/releases?per_page=$perPage")

    suspend fun createRelease(
        owner: String,
        repo: String,
        request: CreateReleaseRequest,
    ): GitHubRelease = postJson(
        url = "$apiBaseUrl/repos/${enc(owner)}/${enc(repo)}/releases",
        payload = request,
    )

    suspend fun listWorkflowRuns(
        owner: String,
        repo: String,
        perPage: Int = 15,
    ): List<WorkflowRun> = getJson<WorkflowRunsResponse>(
        "$apiBaseUrl/repos/${enc(owner)}/${enc(repo)}/actions/runs?per_page=$perPage"
    ).workflowRuns

    internal suspend inline fun <reified T> getJson(url: String): T = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).get().build()
        executeAndDecode(req)
    }

    internal suspend inline fun <reified Req, reified Res> postJson(url: String, payload: Req): Res =
        withContext(Dispatchers.IO) {
            val body = json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE)
            val req = Request.Builder().url(url).post(body).build()
            executeAndDecode(req)
        }

    internal suspend inline fun <reified Req, reified Res> putJson(url: String, payload: Req): Res =
        withContext(Dispatchers.IO) {
            val body = json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE)
            val req = Request.Builder().url(url).put(body).build()
            executeAndDecode(req)
        }

    internal suspend inline fun <reified Req, reified Res> patchJson(url: String, payload: Req): Res =
        withContext(Dispatchers.IO) {
            val body = json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE)
            val req = Request.Builder().url(url).patch(body).build()
            executeAndDecode(req)
        }

    internal suspend inline fun <reified Req, reified Res> deleteJson(url: String, payload: Req): Res =
        withContext(Dispatchers.IO) {
            val body = json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE)
            val req = Request.Builder().url(url).delete(body).build()
            executeAndDecode(req)
        }

    internal suspend fun executeCancellable(request: Request): Response =
        suspendCancellableCoroutine { cont ->
            val call = client.newCall(request)
            cont.invokeOnCancellation {
                call.cancel()
            }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) {
                        cont.resumeWithException(e)
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    if (cont.isActive) {
                        cont.resume(response)
                    } else {
                        response.close()
                    }
                }
            })
        }

    internal fun formatApiError(response: Response, raw: String): String {
        val parsedError = runCatching {
            json.decodeFromString<GitHubErrorBody>(raw).message
        }.getOrNull()
        val baseMsg = parsedError ?: response.message.ifBlank { "HTTP ${response.code}" }
        val remaining = response.header("X-RateLimit-Remaining")
        return if (response.code == 403 && remaining == "0") {
            "GitHub API rate limit exceeded ($baseMsg)"
        } else {
            baseMsg
        }
    }

    internal suspend fun sendNoContent(method: String, url: String, jsonBody: String? = null) =
        withContext(Dispatchers.IO) {
            val builder = Request.Builder().url(url)
            val body = jsonBody?.toRequestBody(JSON_MEDIA_TYPE)
                ?: if (method == "POST" || method == "PUT" || method == "PATCH") {
                    "".toRequestBody(JSON_MEDIA_TYPE)
                } else {
                    null
                }
            builder.method(method, body)
            executeCancellable(builder.build()).use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw GitHubApiException(response.code, formatApiError(response, raw))
                }
            }
        }

    internal suspend fun checkStatus(url: String): Int = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).get().build()
        executeCancellable(req).use { it.code }
    }

    internal suspend fun postRawJson(url: String, rawJson: String): String = withContext(Dispatchers.IO) {
        val body = rawJson.toRequestBody(JSON_MEDIA_TYPE)
        val req = Request.Builder().url(url).post(body).build()
        executeCancellable(req).use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw GitHubApiException(response.code, formatApiError(response, raw))
            }
            raw
        }
    }

    internal suspend inline fun <reified T> executeAndDecode(request: Request): T {
        executeCancellable(request).use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw GitHubApiException(response.code, formatApiError(response, raw))
            }
            return json.decodeFromString(raw)
        }
    }

    internal suspend fun getRawTextWithAccept(url: String, acceptHeader: String): String =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url(url)
                .header("Accept", acceptHeader)
                .get()
                .build()
            executeCancellable(req).use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw GitHubApiException(response.code, formatApiError(response, raw))
                }
                raw
            }
        }

    internal fun currentTokenForTransfer(): String? = tokenProvider()?.trim()?.takeIf { it.isNotEmpty() }

    internal fun enc(segment: String): String =
        URLEncoder.encode(segment, "UTF-8").replace("+", "%20")

    internal fun encPath(path: String): String =
        path.split('/').joinToString("/") { enc(it) }

    companion object {
        const val ALLOWED_HOST = "api.github.com"
        const val BASE_URL = "https://$ALLOWED_HOST"
        private const val API_VERSION = "2022-11-28"
        private const val USER_AGENT = "CommitShip/3.8.0 (Android; FOSS)"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun validateAllowedEndpoint(scheme: String, host: String, expectedHost: String = ALLOWED_HOST) {
            if (!scheme.equals("https", ignoreCase = true) || !host.equals(expectedHost, ignoreCase = true)) {
                throw SecurityException(
                    "Blocked network request outside $expectedHost over HTTPS: $scheme://$host"
                )
            }
        }

        fun normalizeApiBaseUrl(rawHostOrUrl: String): String {
            val trimmed = rawHostOrUrl.trim().trimEnd('/')
            if (trimmed.isEmpty() ||
                trimmed.equals("github.com", ignoreCase = true) ||
                trimmed.equals("https://github.com", ignoreCase = true) ||
                trimmed.equals("api.github.com", ignoreCase = true) ||
                trimmed.equals(BASE_URL, ignoreCase = true)
            ) {
                return BASE_URL
            }
            if (trimmed.startsWith("http://", ignoreCase = true)) {
                throw SecurityException("Cleartext HTTP GHES hosts are blocked; use HTTPS only.")
            }
            val withScheme = if (trimmed.startsWith("https://", ignoreCase = true)) trimmed else "https://$trimmed"
            val afterScheme = withScheme.removePrefix("https://").removePrefix("HTTPS://")
            if (afterScheme.contains('@') || afterScheme.contains('?') || afterScheme.contains('#') || afterScheme.contains(' ')) {
                throw SecurityException("Invalid GHES host: $rawHostOrUrl")
            }
            val hostPart = afterScheme.substringBefore('/').substringBefore(':').lowercase()
            if (hostPart.isEmpty() || hostPart == "localhost" || hostPart == "127.0.0.1" || hostPart == "::1" || !hostPart.contains('.')) {
                throw SecurityException("Unsupported GHES host: $rawHostOrUrl")
            }
            if (hostPart == "github.com" || hostPart == ALLOWED_HOST) return BASE_URL
            val pathPart = afterScheme.substringAfter('/', missingDelimiterValue = "").trim('/')
            return when {
                pathPart.isEmpty() -> "https://$hostPart/api/v3"
                pathPart.equals("api/v3", ignoreCase = true) -> "https://$hostPart/api/v3"
                else -> "https://$hostPart/$pathPart"
            }
        }

        fun toGraphqlUrl(apiBase: String): String {
            val norm = normalizeApiBaseUrl(apiBase)
            return if (norm == BASE_URL) {
                "$BASE_URL/graphql"
            } else {
                norm.removeSuffix("/api/v3") + "/api/graphql"
            }
        }

        internal fun extractHost(apiBase: String): String {
            val after = apiBase.removePrefix("https://").removePrefix("HTTPS://")
            return after.substringBefore('/').substringBefore(':').lowercase()
        }

        fun webHostFromApiBaseUrl(apiBaseUrl: String): String {
            val host = extractHost(normalizeApiBaseUrl(apiBaseUrl))
            return if (host.equals("api.github.com", ignoreCase = true)) "github.com" else host
        }

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .callTimeout(90, TimeUnit.SECONDS)
            .build()
    }
}

/**
 * Decodes a GitHub Git Blob payload strictly:
 * - Legitimate 0-byte files return an empty ByteArray.
 * - Non-base64 encodings or malformed base64 payloads throw [IOException] instead of silently returning empty bytes.
 */
internal fun decodeGitBlobContent(blob: GitBlobResponse): ByteArray {
    if (blob.encoding.isNotEmpty() && !blob.encoding.equals("base64", ignoreCase = true)) {
        throw IOException("Unsupported GitHub blob encoding '${blob.encoding}' for ${blob.sha}")
    }
    val cleaned = buildString(blob.content.length) { for (ch in blob.content) { if (ch != '\n' && ch != '\r') append(ch) } }
    if (cleaned.isEmpty()) {
        if (blob.size > 0L) {
            throw IOException("GitHub returned empty content for non-empty blob ${blob.sha} (expected ${blob.size} bytes)")
        }
        return ByteArray(0)
    }
    return cleaned.decodeBase64()?.toByteArray()
        ?: throw IOException("Failed to decode base64 content for GitHub blob ${blob.sha}")
}
