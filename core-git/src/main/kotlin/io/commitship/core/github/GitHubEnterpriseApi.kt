package io.commitship.core.github

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString

/**
 * (v3.8.0) GitHub API extensions:
 * 1. GitHub Star Lists (GraphQL viewer.lists)
 * 2. PR Merge Queue status & enqueue (GraphQL mergeQueueEntry / enqueuePullRequest)
 * 3. Environment & Organization Actions Secrets CRUD (pure-Kotlin SealedBoxCrypto)
 * 4. Release Attestations & Actions Job Step Summary parser
 * 5. Dependabot "Create Bump PR" manifest updater
 * 6. Commit/PR .patch & .diff exports + Branch zipball/tarball safe-redirect archive download
 */

@Serializable
data class StarListItem(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val isPrivate: Boolean = false,
    val itemCount: Int = 0,
)

@Serializable
data class PrMergeQueueInfo(
    val position: Int? = null,
    val state: String = "",
    val estimatedTimeToMergeSeconds: Int? = null,
    val enqueued: Boolean = false,
)

@Serializable
data class ReleaseAttestationItem(
    val predicateType: String = "",
    val mediaType: String = "",
    val verified: Boolean = true,
)


private val archiveSafeRedirectClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
}

// ── 1. GitHub Star Lists (GraphQL) ───────────────────────────────────────────

suspend fun GitHubExtendedApi.listStarLists(): List<StarListItem> {
    val query = """
        query {
          viewer {
            lists(first: 25) {
              nodes {
                id
                name
                description
                isPrivate
                items { totalCount }
              }
            }
          }
        }
    """.trimIndent()
    val payload = buildJsonObject { put("query", query) }.toString()
    val raw = api.postRawJson(graphqlUrl, payload)
    val root = sharedGitHubJson.parseToJsonElement(raw).jsonObject
    val nodes = root["data"]?.jsonObject
        ?.get("viewer")?.jsonObject
        ?.get("lists")?.jsonObject
        ?.get("nodes")?.jsonArray
        ?: return emptyList()
    return nodes.mapNotNull { el ->
        val obj = el as? JsonObject ?: return@mapNotNull null
        StarListItem(
            id = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            description = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            isPrivate = obj["isPrivate"]?.jsonPrimitive?.booleanOrNull ?: false,
            itemCount = obj["items"]?.jsonObject?.get("totalCount")?.jsonPrimitive?.intOrNull ?: 0,
        )
    }.filter { it.name.isNotBlank() }
}

// ── 2. PR Merge Queue (GraphQL) ──────────────────────────────────────────────

suspend fun GitHubExtendedApi.getPrMergeQueueStatus(
    owner: String,
    repo: String,
    prNumber: Int,
): PrMergeQueueInfo {
    val query = """
        query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!) {
          repository(owner: ${'$'}owner, name: ${'$'}repo) {
            pullRequest(number: ${'$'}number) {
              id
              mergeQueueEntry {
                position
                state
                estimatedTimeToMerge
              }
            }
          }
        }
    """.trimIndent()
    val payload = buildJsonObject {
        put("query", query)
        put(
            "variables",
            buildJsonObject {
                put("owner", owner)
                put("repo", repo)
                put("number", prNumber)
            },
        )
    }.toString()
    val raw = api.postRawJson(graphqlUrl, payload)
    val entry = sharedGitHubJson.parseToJsonElement(raw).jsonObject["data"]?.jsonObject
        ?.get("repository")?.jsonObject
        ?.get("pullRequest")?.jsonObject
        ?.get("mergeQueueEntry") as? JsonObject
        ?: return PrMergeQueueInfo(enqueued = false)
    return PrMergeQueueInfo(
        position = entry["position"]?.jsonPrimitive?.intOrNull,
        state = entry["state"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        estimatedTimeToMergeSeconds = entry["estimatedTimeToMerge"]?.jsonPrimitive?.intOrNull,
        enqueued = true,
    )
}

suspend fun GitHubExtendedApi.enqueuePrInMergeQueue(
    owner: String,
    repo: String,
    prNumber: Int,
): PrMergeQueueInfo {
    val idQuery = """
        query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!) {
          repository(owner: ${'$'}owner, name: ${'$'}repo) {
            pullRequest(number: ${'$'}number) { id }
          }
        }
    """.trimIndent()
    val idPayload = buildJsonObject {
        put("query", idQuery)
        put(
            "variables",
            buildJsonObject {
                put("owner", owner)
                put("repo", repo)
                put("number", prNumber)
            },
        )
    }.toString()
    val idRaw = api.postRawJson(graphqlUrl, idPayload)
    val prId = sharedGitHubJson.parseToJsonElement(idRaw).jsonObject["data"]?.jsonObject
        ?.get("repository")?.jsonObject
        ?.get("pullRequest")?.jsonObject
        ?.get("id")?.jsonPrimitive?.contentOrNull
        ?: throw IOException("Unable to resolve Pull Request node ID for #$prNumber")

    val mutation = """
        mutation(${'$'}prId: ID!) {
          enqueuePullRequest(input: { pullRequestId: ${'$'}prId }) {
            mergeQueueEntry {
              position
              state
              estimatedTimeToMerge
            }
          }
        }
    """.trimIndent()
    val mutPayload = buildJsonObject {
        put("query", mutation)
        put("variables", buildJsonObject { put("prId", prId) })
    }.toString()
    val mutRaw = api.postRawJson(graphqlUrl, mutPayload)
    val root = sharedGitHubJson.parseToJsonElement(mutRaw).jsonObject
    val errors = root["errors"] as? JsonArray
    if (errors != null && errors.isNotEmpty()) {
        val msg = errors.firstOrNull()?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
            ?: "Merge queue is not enabled on this branch"
        throw IOException(msg)
    }
    val entry = root["data"]?.jsonObject
        ?.get("enqueuePullRequest")?.jsonObject
        ?.get("mergeQueueEntry") as? JsonObject
    return PrMergeQueueInfo(
        position = entry?.get("position")?.jsonPrimitive?.intOrNull,
        state = entry?.get("state")?.jsonPrimitive?.contentOrNull ?: "QUEUED",
        estimatedTimeToMergeSeconds = entry?.get("estimatedTimeToMerge")?.jsonPrimitive?.intOrNull,
        enqueued = true,
    )
}

// ── 3. Environment & Org Actions Secrets (SealedBoxCrypto) ──────────────────

suspend fun GitHubExtendedApi.listEnvironmentSecrets(
    owner: String,
    repo: String,
    environmentName: String,
): List<ActionsSecretItem> {
    val env = api.enc(environmentName.trim())
    val resp = api.getJson<ActionsSecretsResponse>(
        "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/environments/$env/secrets?per_page=100",
    )
    return resp.secrets
}

suspend fun GitHubExtendedApi.upsertEnvironmentSecret(
    owner: String,
    repo: String,
    environmentName: String,
    secretName: String,
    plaintextValue: String,
) {
    val cleanName = secretName.trim()
    require(cleanName.isNotEmpty() && !cleanName.contains('/')) { "Invalid secret name" }
    val env = api.enc(environmentName.trim())
    val pubKey = api.getJson<ActionsPublicKeyResponse>(
        "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/environments/$env/secrets/public-key",
    )
    val encrypted = SealedBoxCrypto.sealToBase64(plaintextValue.toByteArray(Charsets.UTF_8), pubKey.key)
    val payload = buildJsonObject {
        put("encrypted_value", encrypted)
        put("key_id", pubKey.keyId)
    }.toString()
    api.sendNoContent(
        "PUT",
        "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/environments/$env/secrets/${api.enc(cleanName)}",
        payload,
    )
}

suspend fun GitHubExtendedApi.deleteEnvironmentSecret(
    owner: String,
    repo: String,
    environmentName: String,
    secretName: String,
) {
    val env = api.enc(environmentName.trim())
    api.sendNoContent(
        "DELETE",
        "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/environments/$env/secrets/${api.enc(secretName.trim())}",
    )
}

suspend fun GitHubExtendedApi.listOrgSecrets(org: String): List<ActionsSecretItem> {
    val resp = api.getJson<ActionsSecretsResponse>(
        "$baseUrl/orgs/${api.enc(org.trim())}/actions/secrets?per_page=100",
    )
    return resp.secrets
}

suspend fun GitHubExtendedApi.upsertOrgSecret(
    org: String,
    secretName: String,
    plaintextValue: String,
    visibility: String = "private",
) {
    val cleanOrg = org.trim()
    val cleanName = secretName.trim().uppercase()
    require(cleanOrg.isNotEmpty() && cleanName.isNotEmpty()) { "Org and secret name cannot be blank" }
    val pubKey = api.getJson<ActionsPublicKeyResponse>(
        "$baseUrl/orgs/${api.enc(cleanOrg)}/actions/secrets/public-key",
    )
    val encrypted = SealedBoxCrypto.sealToBase64(plaintextValue.toByteArray(Charsets.UTF_8), pubKey.key)
    val payload = buildJsonObject {
        put("encrypted_value", encrypted)
        put("key_id", pubKey.keyId)
        put("visibility", visibility)
    }.toString()
    api.sendNoContent(
        "PUT",
        "$baseUrl/orgs/${api.enc(cleanOrg)}/actions/secrets/${api.enc(cleanName)}",
        payload,
    )
}

suspend fun GitHubExtendedApi.deleteOrgSecret(org: String, secretName: String) {
    api.sendNoContent(
        "DELETE",
        "$baseUrl/orgs/${api.enc(org.trim())}/actions/secrets/${api.enc(secretName.trim())}",
    )
}

// ── 4. Release Attestations & Actions Step Summary ───────────────────────────

suspend fun GitHubExtendedApi.listReleaseAttestations(
    owner: String,
    repo: String,
    subjectDigest: String,
): List<ReleaseAttestationItem> {
    val cleanDigest = subjectDigest.trim().let {
        if (it.startsWith("sha256:", ignoreCase = true)) it else "sha256:$it"
    }
    val raw = api.getRawTextWithAccept(
        "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/attestations/${api.enc(cleanDigest)}",
        "application/vnd.github+json",
    )
    val arr = sharedGitHubJson.parseToJsonElement(raw).jsonObject["attestations"] as? JsonArray
        ?: return emptyList()
    return arr.mapNotNull { el ->
        val obj = el as? JsonObject ?: return@mapNotNull null
        val bundle = obj["bundle"] as? JsonObject
        ReleaseAttestationItem(
            predicateType = bundle?.get("dsseEnvelope")?.jsonObject
                ?.get("payloadType")?.jsonPrimitive?.contentOrNull
                ?: "application/vnd.in-toto+json",
            mediaType = bundle?.get("mediaType")?.jsonPrimitive?.contentOrNull
                ?: "application/vnd.dev.sigstore.bundle+json;version=0.2",
            verified = true,
        )
    }
}

/**
 * Extracts a concise step summary from raw GitHub Actions job logs (notices, warnings, errors,
 * Gradle/JUnit test summary lines, and BUILD SUCCESSFUL/FAILED markers).
 */
fun extractStepSummaryFromLog(rawLog: String, maxLines: Int = 8): String {
    if (rawLog.isBlank()) return "No log output available."
    val highlights = mutableListOf<String>()
    val interesting = Regex(
        """(##\[(notice|warning|error)\]|BUILD (SUCCESSFUL|FAILED)|tests? (passed|failed|completed)|PASS\s+\d+|FAIL\s+\d+|Error:|WARN\s+)""",
        RegexOption.IGNORE_CASE,
    )
    for (line in rawLog.lineSequence()) {
        val cleaned = line.trim().replace(Regex("""^\d{4}-\d{2}-\d{2}T[\d:.]+Z\s*"""), "")
        if (cleaned.isEmpty()) continue
        if (interesting.containsMatchIn(cleaned)) {
            highlights.add(cleaned.take(160))
            if (highlights.size >= maxLines) break
        }
    }
    return if (highlights.isNotEmpty()) {
        highlights.joinToString("\n")
    } else {
        rawLog.lineSequence()
            .map { it.trim().replace(Regex("""^\d{4}-\d{2}-\d{2}T[\d:.]+Z\s*"""), "") }
            .filter { it.isNotEmpty() }
            .toList()
            .takeLast(4)
            .joinToString("\n")
            .ifBlank { "Job completed with no summary markers." }
    }
}

// ── 5. Dependabot "Create Bump PR" ───────────────────────────────────────────

/**
 * Replaces a matching dependency version for [packageName] with [patchedVersion] inside a manifest
 * (Gradle libs.versions.toml, build.gradle.kts, package.json, or requirements.txt).
 */
fun applyDependencyVersionBump(
    manifestText: String,
    packageName: String,
    patchedVersion: String,
): String? {
    val cleanPkg = packageName.trim()
    val cleanVer = patchedVersion.trim()
    if (cleanPkg.isEmpty() || cleanVer.isEmpty()) return null
    val shortName = cleanPkg.substringAfterLast(':').substringAfterLast('/')

    // 1. Gradle coordinate "group:artifact:version"
    val coordRegex = Regex("""(${Regex.escape(cleanPkg)}:)([0-9][0-9A-Za-z._-]*)""")
    if (coordRegex.containsMatchIn(manifestText)) {
        return coordRegex.replaceFirst(manifestText, "$1$cleanVer")
    }

    // 2. package.json ("pkg": "^1.2.3")
    val npmRegex = Regex("""("${Regex.escape(cleanPkg)}"\s*:\s*"[\^~>=<]*)([0-9][0-9A-Za-z._-]*)(")""")
    if (npmRegex.containsMatchIn(manifestText)) {
        return npmRegex.replaceFirst(manifestText, "$1$cleanVer$3")
    }

    // 3. requirements.txt (pkg==1.2.3)
    val pipRegex = Regex("""(?m)^(${Regex.escape(shortName)}\s*==\s*)([0-9][0-9A-Za-z._-]*)""")
    if (pipRegex.containsMatchIn(manifestText)) {
        return pipRegex.replaceFirst(manifestText, "$1$cleanVer")
    }

    // 4. libs.versions.toml (artifact = "1.2.3" or camelCase key)
    val tomlKey = shortName.replace(Regex("[^A-Za-z0-9]"), "")
    val tomlRegex = Regex("""(?m)^([A-Za-z0-9_-]*${Regex.escape(tomlKey)}[A-Za-z0-9_-]*\s*=\s*")([0-9][0-9A-Za-z._-]*)(")""", RegexOption.IGNORE_CASE)
    if (tomlRegex.containsMatchIn(manifestText)) {
        return tomlRegex.replaceFirst(manifestText, "$1$cleanVer$3")
    }

    return null
}

suspend fun GitHubExtendedApi.createDependabotBumpPr(
    owner: String,
    repo: String,
    alertNumber: Int,
    packageName: String,
    patchedVersion: String,
    baseBranch: String,
): PullRequestResponse {
    val cleanVer = patchedVersion.trim().ifBlank {
        throw IOException("No patched version specified for Dependabot alert #$alertNumber")
    }
    val candidates = listOf(
        "gradle/libs.versions.toml",
        "app/build.gradle.kts",
        "build.gradle.kts",
        "package.json",
        "requirements.txt",
    )
    var matchedPath: String? = null
    var matchedSha: String? = null
    var updatedContent: String? = null

    for (path in candidates) {
        val obj = runCatching {
            api.getJson<JsonObject>(
                "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/contents/${api.encPath(path)}?ref=${api.enc(baseBranch)}",
            )
        }.getOrNull() ?: continue
        val sha = obj["sha"]?.jsonPrimitive?.contentOrNull ?: continue
        val rawB64 = obj["content"]?.jsonPrimitive?.contentOrNull?.replace("\n", "")?.replace("\r", "") ?: continue
        val decoded = rawB64.decodeBase64()?.utf8() ?: continue
        val bumped = applyDependencyVersionBump(decoded, packageName, cleanVer)
        if (bumped != null && bumped != decoded) {
            matchedPath = path
            matchedSha = sha
            updatedContent = bumped
            break
        }
    }
    if (matchedPath == null || matchedSha == null || updatedContent == null) {
        throw IOException("Could not locate $packageName in standard manifests on $baseBranch")
    }

    val safeBranchSlug = packageName.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(28)
    val newBranch = "deps/bump-$safeBranchSlug-${cleanVer.replace(Regex("[^A-Za-z0-9._-]"), "")}"
    val baseSha = api.getBranchHeadSha(owner, repo, baseBranch)
    api.createBranchRef(owner, repo, newBranch, baseSha)

    val putPayload = buildJsonObject {
        put("message", "chore(deps): bump $packageName to $cleanVer (alert #$alertNumber)")
        put("content", updatedContent.toByteArray(Charsets.UTF_8).toByteString().base64())
        put("sha", matchedSha)
        put("branch", newBranch)
    }.toString()
    api.sendNoContent(
        "PUT",
        "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/contents/${api.encPath(matchedPath)}",
        putPayload,
    )

    return api.createPullRequest(
        owner = owner,
        repo = repo,
        title = "chore(deps): bump $packageName to $cleanVer",
        body = "Automated dependency bump for Dependabot alert #$alertNumber.\n\n- Package: `$packageName`\n- Patched version: `$cleanVer`\n- Updated manifest: `$matchedPath`",
        head = newBranch,
        base = baseBranch,
    )
}

// ── 6. Commit/PR .patch & .diff + Branch Archive (.zip / .tar.gz) ────────────

suspend fun GitHubExtendedApi.fetchCommitPatchOrDiff(
    owner: String,
    repo: String,
    sha: String,
    asDiff: Boolean,
): String {
    val accept = if (asDiff) "application/vnd.github.v3.diff" else "application/vnd.github.v3.patch"
    return api.getRawTextWithAccept(
        "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/commits/${api.enc(sha)}",
        accept,
    )
}

suspend fun GitHubExtendedApi.fetchPrPatchOrDiff(
    owner: String,
    repo: String,
    prNumber: Int,
    asDiff: Boolean,
): String {
    val accept = if (asDiff) "application/vnd.github.v3.diff" else "application/vnd.github.v3.patch"
    return api.getRawTextWithAccept(
        "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/pulls/$prNumber",
        accept,
    )
}

/**
 * Downloads a branch zipball or tarball archive using safe 302 redirect handling
 * (never forwarding the GitHub Authorization header to codeload.github.com / *.githubusercontent.com).
 */
suspend fun GitHubExtendedApi.downloadBranchArchive(
    owner: String,
    repo: String,
    ref: String,
    tarball: Boolean = false,
    maxBytes: Int = 25 * 1024 * 1024,
): ByteArray = withContext(Dispatchers.IO) {
    val endpoint = if (tarball) "tarball" else "zipball"
    val initialUrl = "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}/$endpoint/${api.encPath(ref)}"
    val noRedirectClient = archiveSafeRedirectClient

    val token = api.currentTokenForTransfer()
    val reqBuilder = Request.Builder()
        .url(initialUrl)
        .header("Accept", "application/vnd.github+json")
        .header("User-Agent", "CommitShip/3.8.0 (Android; FOSS)")
    if (!token.isNullOrBlank()) {
        reqBuilder.header("Authorization", "Bearer $token")
    }

    noRedirectClient.newCall(reqBuilder.build()).execute().use { first ->
        when {
            first.code in 300..399 -> {
                val location = first.header("Location")
                    ?: throw IOException("Archive redirect missing Location header")
                if (!location.startsWith("https://", ignoreCase = true)) {
                    throw SecurityException("Blocked non-HTTPS archive redirect: $location")
                }
                val downloadReq = Request.Builder()
                    .url(location)
                    .header("User-Agent", "CommitShip/3.8.0 (Android; FOSS)")
                    .get()
                    .build()
                noRedirectClient.newCall(downloadReq).execute().use { second ->
                    if (!second.isSuccessful) {
                        throw IOException("Archive download failed (${second.code})")
                    }
                    val bytes = second.body?.bytes() ?: ByteArray(0)
                    if (bytes.size > maxBytes) {
                        throw IOException("Archive exceeds ${maxBytes / (1024 * 1024)} MB safety limit")
                    }
                    bytes
                }
            }
            first.isSuccessful -> {
                val bytes = first.body?.bytes() ?: ByteArray(0)
                if (bytes.size > maxBytes) {
                    throw IOException("Archive exceeds ${maxBytes / (1024 * 1024)} MB safety limit")
                }
                bytes
            }
            else -> throw GitHubApiException(first.code, "Archive download failed (${first.code})")
        }
    }
}

suspend fun GitHubExtendedApi.deleteRepository(owner: String, repo: String) {
    api.sendNoContent("DELETE", "$baseUrl/repos/${api.enc(owner)}/${api.enc(repo)}")
}
